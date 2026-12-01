package app.absentmotion.export

import app.absentmotion.R
import app.absentmotion.i18n.txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder

import kotlin.math.roundToInt

internal fun wavHeader(rate: Int, channels: Int, bits: Int, dataBytes: Long): ByteArray {
    require(rate > 0 && channels in 1..2 && bits in setOf(16, 24))
    require(dataBytes in 0..(0xFFFFFFFFL - 36))
    val bytesPerSample = bits / 8
    val blockAlign = channels * bytesPerSample
    require(dataBytes % blockAlign == 0L)
    val byteRate = rate.toLong() * blockAlign
    require(byteRate <= Int.MAX_VALUE)
    return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + dataBytes.toInt()).put("WAVE".toByteArray())
        .put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(channels.toShort()).putInt(rate)
        .putInt(byteRate.toInt()).putShort(blockAlign.toShort()).putShort(bits.toShort())
        .put("data".toByteArray()).putInt(dataBytes.toInt()).array()
}

internal fun pcm16(samples: ShortArray): ByteArray =
    ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { asShortBuffer().put(samples) }.array()

internal fun pcm24(samples: FloatArray): ByteArray {
    val out = ByteArray(samples.size * 3)
    for (i in samples.indices) {
        val sample = samples[i].takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f
        val scale = if (sample < 0f) 8388608f else 8388607f
        val value = (sample * scale).roundToInt().coerceIn(-8388608, 8388607)
        out[3 * i] = value.toByte()
        out[3 * i + 1] = (value shr 8).toByte()
        out[3 * i + 2] = (value shr 16).toByte()
    }
    return out
}

internal fun monoFloats(stereo: FloatArray, channels: Int): FloatArray =
    if (channels != 1) stereo else FloatArray(stereo.size / 2) { (stereo[2 * it] + stereo[2 * it + 1]) / 2 }


internal fun wavFits(frames: Long, channels: Int, bits: Int): Boolean = frames * channels * (bits / 8) <= 0xFFFFFFFFL - 36

internal suspend fun exportAudio(s: ExportSettings, totalUs: Long, mix: AudioMix, out: FileDescriptor, checkStorage: () -> Unit = {}, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
    val rate = audioRate(s)
    val channels = s.audio.channels
    val totalFrames = totalUs * rate / 1_000_000
    val deep = s.audioFormat == AudioFormat.Wav24
    if (s.audioFormat == AudioFormat.Wav16 || deep) exportCheck(wavFits(totalFrames, channels, if (deep) 24 else 16)) { txt(R.string.export_error_wav_too_long) }
    val floats = deep && mix is FloatMix
    val result = exportTemp(s.audioFormat.ext)
    checkStorage()
    val log = exportTemp("log")
    val ffmpeg = app.absentmotion.media.MediaEngine.current.audioExport(s, rate, floats, result, log)
    val watcher = launch { try { awaitCancellation() } finally { ffmpeg.close() } }
    try {
        val stdin = ffmpeg.output.buffered(1 shl 16)
        var frame = 0L
        try {
            while (frame < totalFrames) {
                currentCoroutineContext().ensureActive()
                val next = minOf(totalFrames, frame + rate / 2)
                val from = frame * 1_000_000 / rate
                val to = next * 1_000_000 / rate
                val wanted = ((next - frame) * 2).toInt()
                val bytes = if (floats) ByteBuffer.allocate(wanted * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.asFloatBuffer().put((mix as FloatMix).floats(from, to).let { f -> f.copyOf(wanted) }) }
                    else ByteBuffer.allocate(wanted * 2).order(ByteOrder.LITTLE_ENDIAN).also { it.asShortBuffer().put(mix(from, to).copyOf(wanted)) }
                stdin.write(bytes.array())
                frame = next
                tempExportSpace(result).requireStorage()
                progress(frame.toFloat() / totalFrames * 0.99f)
            }
            stdin.flush()
        } catch (e: java.io.IOException) {
            val problem = ExportError(txt(R.string.library_text_value, ffmpeg.problem()), e)
            throw storageFailure(problem) { tempExportSpace(result) } ?: problem
        }
        if (!runInterruptible { ffmpeg.finish() }) {
            val problem = ExportError(txt(R.string.library_text_value, ffmpeg.problem()))
            throw storageFailure(problem) { tempExportSpace(result) } ?: problem
        }
        copyInto(result, out)
    } finally {
        watcher.cancel()
        withContext(NonCancellable) { ffmpeg.close(); result.delete(); log.delete() }
    }
    progress(1f)
}
