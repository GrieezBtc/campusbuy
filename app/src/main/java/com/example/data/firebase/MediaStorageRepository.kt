package com.example.data.firebase

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

class MediaStorageRepository(private val context: Context) {
    private val storage = Firebase.storage
    private val auth = Firebase.auth

    companion object {
        private const val MAX_IMAGE_BYTES = 15L * 1024L * 1024L
        private const val MAX_VIDEO_BYTES = 50L * 1024L * 1024L
    }

    suspend fun uploadProductImage(
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = uploadMedia(
        uri = uri,
        folder = "images",
        defaultExt = "jpg",
        fallbackMime = "image/jpeg",
        maxBytes = MAX_IMAGE_BYTES,
        onProgress = onProgress
    )

    suspend fun uploadProductVideo(
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = uploadMedia(
        uri = uri,
        folder = "videos",
        defaultExt = "mp4",
        fallbackMime = "video/mp4",
        maxBytes = MAX_VIDEO_BYTES,
        onProgress = onProgress
    )

    private suspend fun uploadMedia(
        uri: Uri,
        folder: String,
        defaultExt: String,
        fallbackMime: String,
        maxBytes: Long,
        onProgress: (Float) -> Unit
    ): Result<String> {
        return try {
            val uid = auth.currentUser?.uid
                ?: return Result.failure(IllegalStateException("Sign in with Google before uploading media."))

            val fileSize = queryFileSize(uri)
            if (fileSize != null && fileSize > maxBytes) {
                val limitMb = maxBytes / (1024L * 1024L)
                return Result.failure(IllegalArgumentException("File exceeds ${limitMb}MB upload limit."))
            }

            val mimeType = context.contentResolver.getType(uri) ?: fallbackMime
            val ext = when {
                mimeType.contains("png") -> "png"
                mimeType.contains("webp") -> "webp"
                mimeType.contains("mp4") -> "mp4"
                mimeType.contains("quicktime") || mimeType.contains("mov") -> "mov"
                mimeType.contains("webm") -> "webm"
                else -> defaultExt
            }

            val objectPath = "products/$uid/$folder/${UUID.randomUUID()}.$ext"
            val ref = storage.reference.child(objectPath)
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .build()

            val uploadTask = ref.putFile(uri, metadata)
            uploadTask.addOnProgressListener { snapshot ->
                val total = snapshot.totalByteCount
                if (total > 0) {
                    onProgress((snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
            }
            uploadTask.await()
            val downloadUrl = ref.downloadUrl.await().toString()
            onProgress(1f)
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val hint = if (e.message?.contains("Object does not exist", ignoreCase = true) == true ||
                e.message?.contains("bucket", ignoreCase = true) == true ||
                e.message?.contains("404", ignoreCase = true) == true
            ) {
                "Firebase Storage is not enabled on this Firebase project yet. Enable Storage in the Firebase Console and deploy storage.rules."
            } else {
                e.localizedMessage ?: "Media upload failed"
            }
            Result.failure(IllegalStateException(hint, e))
        }
    }

    private fun queryFileSize(uri: Uri): Long? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
