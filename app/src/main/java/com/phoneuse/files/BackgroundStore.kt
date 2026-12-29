package com.phoneuse.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.phoneuse.app.BackgroundKind
import com.phoneuse.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * The user's chosen app background, copied into app-private storage (`files/background/`) like the
 * attachments, so it survives a restart (picker URI grants do not). A photo is re-encoded as JPEG
 * (EXIF/GPS gone, long edge at most [MAX_PHOTO_EDGE] for a tablet screen); a video is copied as-is,
 * bounded to [MAX_VIDEO_BYTES] and probed so an undecodable file is refused before it is kept.
 * Only one background is kept: a new one replaces the old atomically (temporary file, then rename).
 */
class BackgroundStore(context: Context) {
    private val context = context.applicationContext

    private val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    sealed interface Result {
        /** Kept as [fileName] in `files/background/`; record it with [com.phoneuse.app.SettingsStore.setBackground]. */
        data class Stored(val kind: BackgroundKind, val fileName: String) : Result
        data class Refused(val message: String) : Result
    }

    /** Copies the picked photo or video in, replacing any previous background. */
    suspend fun import(uri: Uri): Result = withContext(Dispatchers.IO) {
        val mime = try {
            context.contentResolver.getType(uri)
        } catch (e: Exception) {
            null
        }.orEmpty()
        try {
            when {
                mime.startsWith("image/") -> photo(uri)
                mime.startsWith("video/") -> video(uri)
                else -> Result.Refused(tr("Choose a photo or a video", "사진이나 동영상을 골라 주세요"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "import background failed", e)
            Result.Refused(tr("Couldn't read that file", "그 파일을 읽지 못했어요"))
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "import background ran out of memory", e)
            Result.Refused(tr("That photo is too large", "그 사진은 너무 커요"))
        }
    }

    /** Deletes every kept file except [fileName]; call only after the setting records it. */
    suspend fun pruneExcept(fileName: String) = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { if (it.name != fileName) it.delete() }
        Unit
    }

    /** Removes the background file(s); the caller resets the setting to the plain background. */
    suspend fun clear() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
        Unit
    }

    /** The kept file for [fileName] (a plain name, never a path), or null when it is gone. */
    fun file(fileName: String): File? {
        if (fileName.isBlank() || fileName != File(fileName).name) return null
        return File(dir, fileName).takeIf { it.isFile }
    }

    private fun photo(uri: Uri): Result {
        // ImageDecoder applies the EXIF rotation; re-encoding as JPEG drops the EXIF itself.
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val (w, h) = ImageDownscaler.targetSize(info.size.width, info.size.height, maxEdge = MAX_PHOTO_EDGE)
            decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val name = "background-${UUID.randomUUID()}.jpg"
        writeAtomically(name) { tmp ->
            val opaque = flatten(bitmap)
            try {
                tmp.outputStream().use { out ->
                    if (!opaque.compress(Bitmap.CompressFormat.JPEG, ImageDownscaler.JPEG_QUALITY, out)) {
                        throw IOException("jpeg encode failed")
                    }
                }
            } finally {
                opaque.recycle()
            }
        }
        return Result.Stored(BackgroundKind.PHOTO, name)
    }

    private fun video(uri: Uri): Result {
        val name = "background-${UUID.randomUUID()}.video"
        var tooBig = false
        try {
            writeAtomically(name) { tmp ->
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("no stream")
                input.use { stream ->
                    tmp.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = stream.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > MAX_VIDEO_BYTES) {
                                tooBig = true
                                throw IOException("video too big")
                            }
                            out.write(buffer, 0, n)
                        }
                    }
                }
                if (!decodable(tmp)) throw IOException("video not decodable")
            }
        } catch (e: IOException) {
            if (tooBig) return Result.Refused(tr("That video is over 100 MB", "그 동영상은 100MB가 넘어요"))
            if (e.message == "video not decodable") {
                return Result.Refused(tr("That video can't be played here", "그 동영상은 여기서 재생할 수 없어요"))
            }
            throw e
        }
        return Result.Stored(BackgroundKind.VIDEO, name)
    }

    /** Duration and picture size present: the file is a video this device can read. */
    private fun decodable(file: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            duration > 0 && width > 0 && height > 0
        } catch (e: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Writes through a temporary file in the same folder and renames it over [name]. The previous
     * background stays until the caller records the new one and calls [pruneExcept].
     */
    private fun writeAtomically(name: String, write: (File) -> Unit) {
        val folder = dir
        val tmp = File(folder, "tmp-${UUID.randomUUID()}")
        try {
            write(tmp)
            if (!tmp.renameTo(File(folder, name))) throw IOException("rename failed")
        } finally {
            tmp.delete()
        }
    }

    /** Transparency on white, as [AttachmentStore] saves its JPEGs. */
    private fun flatten(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        return Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { out ->
            Canvas(out).apply {
                drawColor(Color.WHITE)
                drawBitmap(bitmap, 0f, 0f, null)
            }
            bitmap.recycle()
        }
    }

    companion object {
        private const val TAG = "BackgroundStore"
        const val DIR = "background"
        const val MAX_PHOTO_EDGE = 2560
        const val MAX_VIDEO_BYTES = 100L * 1024 * 1024
    }
}
