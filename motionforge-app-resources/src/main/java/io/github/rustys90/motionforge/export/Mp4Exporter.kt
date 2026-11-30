package io.github.rustys90.motionforge.export

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import io.github.rustys90.motionforge.media.MediaFiles
import io.github.rustys90.motionforge.model.Composition
import io.github.rustys90.motionforge.model.Layer
import io.github.rustys90.motionforge.render.CompRenderer
import io.github.rustys90.motionforge.render.FrameProvider
import java.io.File

/**
 * Exports a project to MP4 by rendering each frame with [CompRenderer] and
 * feeding it to MediaCodec through an EGL input surface, then muxing.
 *
 * No audio in v1 (video layers are rendered mute) — documented in the README.
 */
object Mp4Exporter {

    private const val MIME = "video/avc"
    private const val TIMEOUT_US = 10_000L

    class ExportCancelled : Exception("Export cancelled")

    /**
     * @param fps frames per second (1..60)
     * @param maxWidth cap on output width; aspect preserved
     * @param onProgress fraction 0..1, current comp time in ms
     * @param isCancelled polled each frame; returning true aborts cleanly
     * @return true on success
     */
    fun export(
        comp: Composition,
        layers: List<Layer>,
        media: MediaFiles,
        outFile: File,
        fps: Int,
        maxWidth: Int = 1920,
        onProgress: (fraction: Float, timeMs: Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Boolean {
        require(fps in 1..60)
        var outW = comp.width.coerceAtMost(maxWidth)
        var outH = (outW.toLong() * comp.height / comp.width).toInt()
        outW -= outW % 2
        outH -= outH % 2
        require(outW >= 64 && outH >= 64) { "Composition too small" }

        val totalFrames = (comp.durationMs * fps / 1000).toInt().coerceAtLeast(1)
        val frameIntervalUs = 1_000_000L / fps

        val format = MediaFormat.createVideoFormat(MIME, outW, outH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (outW * outH * fps / 6).coerceIn(800_000, 16_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val state = MuxState()
        var encoder: MediaCodec? = null
        var egl: EglSurfaceEncoder? = null
        var muxer: MediaMuxer? = null
        val frameSources = mutableMapOf<String, MediaFiles.FrameSource>()
        try {
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            state.muxer = muxer

            encoder = MediaCodec.createEncoderByType(MIME)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            egl = EglSurfaceEncoder(encoder.createInputSurface(), outW, outH)
            encoder.start()

            val provider = ExportFrameProvider(media, frameSources)
            for (i in 0 until totalFrames) {
                if (isCancelled()) throw ExportCancelled()
                val timeMs = i * 1000L / fps
                val bmp = CompRenderer.render(comp, layers, timeMs, outW, outH, provider)
                try {
                    egl.drawFrame(bmp, i * frameIntervalUs * 1000L)
                } finally {
                    bmp.recycle()
                }
                drain(encoder, state, endOfStream = false)
                onProgress(i.toFloat() / totalFrames.toFloat(), timeMs)
            }
            encoder.signalEndOfInputStream()
            drain(encoder, state, endOfStream = true)
            onProgress(1f, comp.durationMs)
            return true
        } catch (e: ExportCancelled) {
            return false
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        } finally {
            runCatching { egl?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (state.started) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            for (fs in frameSources.values) runCatching { fs.close() }
        }
    }

    private class MuxState {
        var muxer: MediaMuxer? = null
        var trackIndex: Int = -1
        var started: Boolean = false
    }

    /** Drain encoder output into the muxer until it needs more input. */
    private fun drain(encoder: MediaCodec, state: MuxState, endOfStream: Boolean) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val status = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) return
                }
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(!state.started) { "Muxer already started" }
                    val mx = state.muxer ?: return
                    state.trackIndex = mx.addTrack(encoder.outputFormat)
                    mx.start()
                    state.started = true
                }
                status >= 0 -> {
                    val encoded = encoder.getOutputBuffer(status)
                    if (info.size > 0 && state.started && encoded != null) {
                        encoded.position(info.offset)
                        encoded.limit(info.offset + info.size)
                        state.muxer?.writeSampleData(state.trackIndex, encoded, info)
                    }
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    encoder.releaseOutputBuffer(status, false)
                    if (eos) return
                }
                else -> return
            }
        }
    }

    /** FrameProvider for export: real video frames sampled per comp time. */
    private class ExportFrameProvider(
        private val media: MediaFiles,
        private val sources: MutableMap<String, MediaFiles.FrameSource>
    ) : FrameProvider {
        override fun imageBitmap(layer: Layer): android.graphics.Bitmap? =
            layer.mediaPath?.let { media.imageBitmap(it, 2048) }

        override fun videoBitmap(layer: Layer, sourceTimeMs: Long): android.graphics.Bitmap? {
            val path = layer.mediaPath ?: return null
            val src = sources.getOrPut(layer.id) { MediaFiles.FrameSource(path) }
            return src.frameAt(sourceTimeMs)
        }
    }
}
