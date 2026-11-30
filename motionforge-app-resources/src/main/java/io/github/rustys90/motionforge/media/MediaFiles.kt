package io.github.rustys90.motionforge.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream

/** Info about an imported media file. */
data class MediaInfo(
    val path: String,
    val isVideo: Boolean,
    val width: Int,
    val height: Int,
    val durationMs: Long
)

/**
 * Imports picked media into app-internal storage (so project files keep working
 * after the original is moved or permission is lost) and provides cached bitmap
 * access for the renderer.
 */
class MediaFiles(private val context: Context) {

    private val mediaDir: File = File(context.filesDir, "media").apply { mkdirs() }

    /** Decoded image cache keyed by file path. */
    private val imageCache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /** Video poster-frame cache keyed by file path. */
    private val posterCache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /** Copy the content behind [uri] into internal storage and probe it. */
    fun importUri(uri: Uri): MediaInfo? {
        val mime = context.contentResolver.getType(uri) ?: ""
        val isVideo = mime.startsWith("video")
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.contains("gif") -> "gif"
            isVideo && mime.contains("webm") -> "webm"
            isVideo -> "mp4"
            else -> "jpg"
        }
        val dest = File(mediaDir, "media_${System.currentTimeMillis()}_${(0..9999).random()}.$ext")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            } ?: return null
        } catch (e: Exception) {
            return null
        }
        return if (isVideo) probeVideo(dest) else probeImage(dest)
    }

    private fun probeImage(file: File): MediaInfo? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        return MediaInfo(file.absolutePath, false, opts.outWidth, opts.outHeight, 0L)
    }

    private fun probeVideo(file: File): MediaInfo? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val swap = rot == 90 || rot == 270
            MediaInfo(file.absolutePath, true, if (swap) h else w, if (swap) w else h, d)
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    /** Full-resolution decoded image (cached), optionally downscaled to [maxDim]. */
    fun imageBitmap(path: String, maxDim: Int = 2048): Bitmap? {
        val key = "$path@$maxDim"
        imageCache.get(key)?.let { return it }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth <= 0) return null
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / sample > maxDim) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
        imageCache.put(key, bmp)
        return bmp
    }

    /** Poster (first frame) of a video file, cached. */
    fun videoPoster(path: String): Bitmap? {
        posterCache.get(path)?.let { return it }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            val bmp = r.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (bmp != null) posterCache.put(path, bmp)
            bmp
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    /**
     * A retriever kept open for export-time frame sampling of one video file.
     * Caller must [close].
     */
    class FrameSource(path: String) : AutoCloseable {
        private val retriever = MediaMetadataRetriever()
        private var lastFrame: Bitmap? = null

        init {
            retriever.setDataSource(path)
        }

        fun frameAt(timeMs: Long): Bitmap? {
            return try {
                val f = retriever.getFrameAtTime(
                    timeMs.coerceAtLeast(0L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST
                )
                if (f != null) lastFrame = f
                f ?: lastFrame
            } catch (e: Exception) {
                lastFrame
            }
        }

        override fun close() {
            runCatching { retriever.release() }
        }
    }
}
