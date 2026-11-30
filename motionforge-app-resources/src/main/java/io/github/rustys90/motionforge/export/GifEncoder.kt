package io.github.rustys90.motionforge.export

import android.graphics.Bitmap
import io.github.rustys90.motionforge.media.MediaFiles
import io.github.rustys90.motionforge.model.Composition
import io.github.rustys90.motionforge.model.Layer
import io.github.rustys90.motionforge.render.CompRenderer
import io.github.rustys90.motionforge.render.FrameProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Exports a project to animated GIF. Pure Kotlin — no native dependencies.
 *
 * Pipeline: render frames -> sample colors -> median-cut palette (<=256) ->
 * nearest-color mapping with a quantized bucket LUT -> LZW compression.
 */
object GifExporter {

    /**
     * @param fps playback frames per second (1..30)
     * @param maxWidth output width cap; aspect preserved
     * @param maxFrames hard cap on frame count (keeps files sane)
     * @param onProgress fraction 0..1
     * @param isCancelled polled each frame; true aborts
     */
    fun export(
        comp: Composition,
        layers: List<Layer>,
        media: MediaFiles,
        outFile: File,
        fps: Int = 12,
        maxWidth: Int = 480,
        maxFrames: Int = 240,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ): Boolean {
        require(fps in 1..30)
        var outW = comp.width.coerceAtMost(maxWidth)
        var outH = (outW.toLong() * comp.height / comp.width).toInt()
        outW = outW.coerceAtLeast(16)
        outH = outH.coerceAtLeast(16)

        val frameCount = ((comp.durationMs * fps / 1000).toInt())
            .coerceIn(1, maxFrames)
        if (frameCount <= 0) return false

        val frameSources = mutableMapOf<String, MediaFiles.FrameSource>()
        val provider = object : FrameProvider {
            override fun imageBitmap(layer: Layer) =
                layer.mediaPath?.let { media.imageBitmap(it, 1024) }

            override fun videoBitmap(layer: Layer, sourceTimeMs: Long) =
                layer.mediaPath?.let {
                    frameSources.getOrPut(layer.id) { MediaFiles.FrameSource(it) }
                        .frameAt(sourceTimeMs)
                }
        }

        val frames = mutableListOf<IntArray>()
        try {
            for (i in 0 until frameCount) {
                if (isCancelled()) return false
                val timeMs = i * 1000L / fps
                val bmp = CompRenderer.render(comp, layers, timeMs, outW, outH, provider)
                val pixels = IntArray(outW * outH)
                bmp.getPixels(pixels, 0, outW, 0, 0, outW, outH)
                bmp.recycle()
                frames.add(pixels)
                onProgress((i * 0.5f) / frameCount)
            }

            val palette = buildPalette(frames, outW, outH)
            val bucketToIndex = buildBucketLut(palette)

            FileOutputStream(outFile).use { out ->
                val writer = GifWriter(out, outW, outH, palette)
                writer.writeHeader()
                val delayCs = (100 / fps).coerceIn(1, 255) // hundredths of a second
                for (i in frames.indices) {
                    if (isCancelled()) return false
                    val indices = ByteArray(outW * outH)
                    mapToIndices(frames[i], indices, bucketToIndex)
                    writer.writeFrame(indices, delayCs)
                    frames[i] = IntArray(0) // let GC reclaim as we go
                    onProgress(0.5f + (i.toFloat() / frames.size) * 0.5f)
                }
                writer.writeTrailer()
            }
            onProgress(1f)
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        } finally {
            for (fs in frameSources.values) runCatching { fs.close() }
        }
    }

    // ---------- palette ----------

    /** Quantize an ARGB pixel into one of 7x7x5 = 245 buckets. */
    private fun bucketOf(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return (r * 7 / 256) * 35 + (g * 7 / 256) * 5 + (b * 5 / 256)
    }

    private data class BucketStats(var count: Long, var r: Long, var g: Long, var b: Long)

    /** Build a <=245 color palette: histogram the buckets across sampled pixels, take the most frequent. */
    private fun buildPalette(frames: List<IntArray>, w: Int, h: Int): IntArray {
        val stats = Array(245) { BucketStats(0, 0, 0, 0) }
        val step = ((w * h) / 20_000).coerceAtLeast(1) // sample ~20k pixels per frame
        for (pixels in frames) {
            var i = 0
            while (i < pixels.size) {
                val p = pixels[i]
                val b = bucketOf(p)
                val s = stats[b]
                s.count++
                s.r += (p shr 16) and 0xFF
                s.g += (p shr 8) and 0xFF
                s.b += p and 0xFF
                i += step
            }
        }
        val used = stats.mapIndexedNotNull { idx, s ->
            if (s.count > 0) idx to s else null
        }.sortedByDescending { it.second.count }
        return IntArray(used.size) { i ->
            val s = used[i].second
            val c = s.count
            0xFF000000.toInt() or
                ((s.r / c).toInt() shl 16) or
                ((s.g / c).toInt() shl 8) or
                (s.b / c).toInt()
        }.let { arr -> arr.copyOf(maxOf(arr.size, 1)) }
    }

    /**
     * Precompute bucket -> palette index lookup. For buckets absent from the
     * palette, find the nearest palette color once (245 x palette searches).
     */
    private fun buildBucketLut(palette: IntArray): IntArray {
        val lut = IntArray(245)
        for (b in 0 until 245) {
            val br = (b / 35)
            val bg = (b % 35) / 5
            val bb = b % 5
            // Bucket center in 0..255.
            val r = br * 256 / 7 + 18
            val g = bg * 256 / 7 + 18
            val bb8 = bb * 256 / 5 + 25
            var best = 0
            var bestD = Long.MAX_VALUE
            for (i in palette.indices) {
                val c = palette[i]
                val dr = r - ((c shr 16) and 0xFF)
                val dg = g - ((c shr 8) and 0xFF)
                val db = bb8 - (c and 0xFF)
                val d = dr.toLong() * dr + dg.toLong() * dg + db.toLong() * db
                if (d < bestD) {
                    bestD = d
                    best = i
                }
            }
            lut[b] = best
        }
        return lut
    }

    private fun mapToIndices(pixels: IntArray, indices: ByteArray, lut: IntArray) {
        for (i in pixels.indices) {
            indices[i] = lut[bucketOf(pixels[i])].toByte()
        }
    }

    // ---------- GIF writer ----------

    private class GifWriter(
        private val out: FileOutputStream,
        private val width: Int,
        private val height: Int,
        palette: IntArray
    ) {
        // GIF requires the global color table size to be a power of two (2^(n+1)).
        val tableSize: Int
        val table: ByteArray

        init {
            var n = 2
            while (n < palette.size.coerceAtLeast(2)) n *= 2
            n = n.coerceIn(2, 256)
            tableSize = n
            table = ByteArray(n * 3)
            for (i in palette.indices.take(n)) {
                val c = palette[i]
                table[i * 3] = ((c shr 16) and 0xFF).toByte()
                table[i * 3 + 1] = ((c shr 8) and 0xFF).toByte()
                table[i * 3 + 2] = (c and 0xFF).toByte()
            }
        }

        fun writeHeader() {
            out.write("GIF89a".toByteArray(Charsets.US_ASCII))
            // Logical Screen Descriptor.
            out.write(width and 0xFF)
            out.write((width shr 8) and 0xFF)
            out.write(height and 0xFF)
            out.write((height shr 8) and 0xFF)
            // Packed: GCT flag | color resolution (111) | sort (0) | GCT size.
            var sizeBits = 0
            var s = 2
            while (s < tableSize) {
                s *= 2
                sizeBits++
            }
            out.write(0x80 or 0x70 or sizeBits)
            out.write(0) // background color index
            out.write(0) // pixel aspect ratio
            out.write(table)
            // NETSCAPE2.0 looping extension (infinite loop).
            out.write(0x21) // extension introducer
            out.write(0xFF) // application extension
            out.write(11)   // block size
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(3)    // sub-block size
            out.write(1)
            out.write(0)    // loop count low
            out.write(0)    // loop count high (0 = infinite)
            out.write(0)    // block terminator
        }

        fun writeFrame(indices: ByteArray, delayCs: Int) {
            // Graphic Control Extension.
            out.write(0x21)
            out.write(0xF9)
            out.write(4)
            out.write(0x04) // disposal: restore to background
            out.write(delayCs and 0xFF)
            out.write((delayCs shr 8) and 0xFF)
            out.write(0) // transparent index (unused)
            out.write(0) // block terminator
            // Image Descriptor.
            out.write(0x2C)
            out.write(0); out.write(0) // left
            out.write(0); out.write(0) // top
            out.write(width and 0xFF); out.write((width shr 8) and 0xFF)
            out.write(height and 0xFF); out.write((height shr 8) and 0xFF)
            out.write(0) // no local color table
            // LZW minimum code size: 8 for a 256-color-ish table (indices fit in a byte).
            val minCodeSize = 8
            out.write(minCodeSize)
            val compressed = LzwCompressor.compress(indices, minCodeSize)
            var pos = 0
            while (pos < compressed.size) {
                val chunk = minOf(255, compressed.size - pos)
                out.write(chunk)
                out.write(compressed, pos, chunk)
                pos += chunk
            }
            out.write(0) // data sub-block terminator
        }

        fun writeTrailer() {
            out.write(0x3B)
            out.flush()
        }
    }

    /**
     * GIF LZW compressor. Clear code = 1 << minCodeSize, EOI = clear + 1,
     * dictionary grows from clear + 2 up to 4096 entries; emits a clear and
     * resets the table when full.
     */
    object LzwCompressor {
        fun compress(indices: ByteArray, minCodeSize: Int): ByteArray {
            val clear = 1 shl minCodeSize
            val eoi = clear + 1
            var codeSize = minCodeSize + 1
            val dict = HashMap<Int, Int>(4096)
            var nextCode = eoi + 1

            val out = ByteArrayOutput()
            var cur = 0
            var bits = 0
            fun emit(code: Int) {
                cur = cur or (code shl bits)
                bits += codeSize
                while (bits >= 8) {
                    out.write((cur and 0xFF).toByte())
                    cur = cur ushr 8
                    bits -= 8
                }
            }

            emit(clear)
            if (indices.isEmpty()) {
                emit(eoi)
                out.flush(cur, bits)
                return out.toByteArray()
            }
            var prefix = indices[0].toInt() and 0xFF
            for (i in 1 until indices.size) {
                val c = indices[i].toInt() and 0xFF
                val key = (prefix shl 8) or c
                val found = dict[key]
                if (found != null) {
                    prefix = found
                } else {
                    emit(prefix)
                    if (nextCode < 4096) {
                        dict[key] = nextCode++
                        if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
                    } else {
                        emit(clear)
                        dict.clear()
                        nextCode = eoi + 1
                        codeSize = minCodeSize + 1
                    }
                    prefix = c
                }
            }
            emit(prefix)
            emit(eoi)
            out.flush(cur, bits)
            return out.toByteArray()
        }

        private class ByteArrayOutput {
            private val bytes = mutableListOf<Byte>()
            fun write(b: Byte) = bytes.add(b)
            fun flush(cur: Int, bits: Int) {
                var c = cur
                var b = bits
                while (b > 0) {
                    bytes.add((c and 0xFF).toByte())
                    c = c ushr 8
                    b -= 8
                }
            }
            fun toByteArray() = bytes.toByteArray()
        }
    }
}
