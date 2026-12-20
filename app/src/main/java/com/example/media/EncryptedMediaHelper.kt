package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.ChatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

data class PreparedAttachment(
    val bytes: ByteArray,
    val mimeType: String,
    val fileName: String
)

object EncryptedMediaHelper {

    suspend fun readCompressedImage(context: Context, uri: Uri): Result<PreparedAttachment> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
                val rawMax = max(boundsOpts.outWidth, boundsOpts.outHeight)
                var sampleSize = 1
                while (rawMax / sampleSize > 1280) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                    ?: return@withContext Result.failure(IllegalArgumentException("Could not decode image."))

                var quality = 82
                var currentBitmap = bitmap
                var encoded: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    currentBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    encoded = out.toByteArray()
                    if (encoded.size <= ChatRepository.MAX_RAW_ATTACHMENT_BYTES) break
                    quality -= 12
                    if (quality < 34) {
                        val nextW = (currentBitmap.width * 0.72f).toInt().coerceAtLeast(320)
                        val nextH = (currentBitmap.height * 0.72f).toInt().coerceAtLeast(320)
                        val scaled = Bitmap.createScaledBitmap(currentBitmap, nextW, nextH, true)
                        if (currentBitmap !== bitmap) currentBitmap.recycle()
                        currentBitmap = scaled
                        quality = 70
                    }
                } while (encoded.size > ChatRepository.MAX_RAW_ATTACHMENT_BYTES && currentBitmap.width > 320)

                if (currentBitmap !== bitmap) currentBitmap.recycle()
                bitmap.recycle()

                if (encoded.size > ChatRepository.MAX_RAW_ATTACHMENT_BYTES) {
                    return@withContext Result.failure(IllegalArgumentException("Image is too large to encrypt inline."))
                }

                val name = queryDisplayName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
                Result.success(
                    PreparedAttachment(
                        bytes = encoded,
                        mimeType = "image/jpeg",
                        fileName = name
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun readFileForEncryption(context: Context, uri: Uri): Result<PreparedAttachment> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                val name = queryDisplayName(context, uri) ?: "encrypted_file"
                val bytes = resolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = stream.read(chunk)
                        if (read == -1) break
                        total += read
                        if (total > ChatRepository.MAX_RAW_ATTACHMENT_BYTES) {
                            return@withContext Result.failure(
                                IllegalArgumentException("Inline encrypted sharing supports files up to 450 KB.")
                            )
                        }
                        buffer.write(chunk, 0, read)
                    }
                    buffer.toByteArray()
                } ?: return@withContext Result.failure(IllegalArgumentException("Could not read selected file."))

                Result.success(PreparedAttachment(bytes = bytes, mimeType = mime, fileName = name))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun writeBytesToUri(context: Context, uri: Uri, bytes: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Unable to open destination file.")
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
            else -> "%.2f MB".format(bytes / (1024.0 * 1024.0))
        }
    }
}
