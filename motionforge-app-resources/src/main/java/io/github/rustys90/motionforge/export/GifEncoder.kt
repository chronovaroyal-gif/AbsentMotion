package io.github.rustys90.motionforge.export

import android.graphics.Bitmap
import io.github.rustys90.motionforge.media.MediaFiles
import io.github.rustys90.motionforge.model.Composition
import io.github.rustys90.motionforge.model.Layer
import io.github.rustys90.motionforge.render.CompRenderer
import io.github.rustys90.motionforge.render.FrameProvider
import java.io.File
import java.io.FileOutputStream







object GifExporter {

    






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
                val delayCs = (100 / fps).coerceIn(1, 255) 
                for (i in frames.indices) {
                    if (isCancelled()) return false
                    val indices = ByteArray(outW * outH)
                    mapToIndices(frames[i], indices, bucketToIndex)
                    writer.writeFrame(indices, delayCs)
                    frames[i] = IntArray(0) 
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

    

    
    private fun bucketOf(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return (r * 7 / 256) * 35 + (g * 7 / 256) * 5 + (b * 5 / 256)
    }

    private data class BucketStats(var count: Long, var r: Long, var g: Long, var b: Long)

    
    private fun buildPalette(frames: List<IntArray>, w: Int, h: Int): IntArray {
        val stats = Array(245) { BucketStats(0, 0, 0, 0) }
        val step = ((w * h) / 20_000).coerceAtLeast(1) 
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

    



    private fun buildBucketLut(palette: IntArray): IntArray {
        val lut = IntArray(245)
        for (b in 0 until 245) {
            val br = (b / 35)
            val bg = (b % 35) / 5
            val bb = b % 5
            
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

    

    private class GifWriter(
        private val out: FileOutputStream,
        private val width: Int,
        private val height: Int,
        palette: IntArray
    ) {
        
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
            
            out.write(width and 0xFF)
            out.write((width shr 8) and 0xFF)
            out.write(height and 0xFF)
            out.write((height shr 8) and 0xFF)
            
            var sizeBits = 0
            var s = 2
            while (s < tableSize) {
                s *= 2
                sizeBits++
            }
            out.write(0x80 or 0x70 or sizeBits)
            out.write(0) 
            out.write(0) 
            out.write(table)
            
            out.write(0x21) 
            out.write(0xFF) 
            out.write(11)   
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(3)    
            out.write(1)
            out.write(0)    
            out.write(0)    
            out.write(0)    
        }

        fun writeFrame(indices: ByteArray, delayCs: Int) {
            
            out.write(0x21)
            out.write(0xF9)
            out.write(4)
            out.write(0x04) 
            out.write(delayCs and 0xFF)
            out.write((delayCs shr 8) and 0xFF)
            out.write(0) 
            out.write(0) 
            
            out.write(0x2C)
            out.write(0); out.write(0) 
            out.write(0); out.write(0) 
            out.write(width and 0xFF); out.write((width shr 8) and 0xFF)
            out.write(height and 0xFF); out.write((height shr 8) and 0xFF)
            out.write(0) 
            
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
            out.write(0) 
        }

        fun writeTrailer() {
            out.write(0x3B)
            out.flush()
        }
    }

    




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
