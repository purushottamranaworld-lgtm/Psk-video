package com.psk.videoplayer.core.storage

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface FileOperationResult {
    data object Success : FileOperationResult
    data class RequiresUserConsent(val intentSender: android.content.IntentSender) : FileOperationResult
    data class Error(val message: String) : FileOperationResult
}

@Singleton
class SafStorageManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun persistTreePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }.onFailure {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    fun releaseTreePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.releasePersistableUriPermission(treeUri, flags)
        }
    }

    fun isTreeAccessible(treeUri: Uri): Boolean {
        val doc = DocumentFile.fromTreeUri(context, treeUri) ?: return false
        return doc.exists() && doc.canRead()
    }

    suspend fun deleteUri(uri: Uri): FileOperationResult = withContext(Dispatchers.IO) {
        try {
            if (uri.scheme == ContentResolver.SCHEME_CONTENT && isDocumentUri(uri)) {
                val doc = DocumentFile.fromSingleUri(context, uri)
                if (doc != null && doc.delete()) return@withContext FileOperationResult.Success
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri.authority == MediaStore.AUTHORITY) {
                val pendingIntent: PendingIntent = MediaStore.createDeleteRequest(
                    context.contentResolver,
                    listOf(uri)
                )
                return@withContext FileOperationResult.RequiresUserConsent(pendingIntent.intentSender)
            }
            val deletedRows = context.contentResolver.delete(uri, null, null)
            if (deletedRows > 0) FileOperationResult.Success
            else FileOperationResult.Error("Android denied deletion without user confirmation.")
        } catch (se: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri.authority == MediaStore.AUTHORITY) {
                val pi = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                FileOperationResult.RequiresUserConsent(pi.intentSender)
            } else {
                FileOperationResult.Error(se.localizedMessage ?: "Permission denied")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FileOperationResult.Error(e.localizedMessage ?: "Failed to delete file")
        }
    }

    suspend fun renameUri(uri: Uri, newDisplayName: String): FileOperationResult = withContext(Dispatchers.IO) {
        try {
            if (isDocumentUri(uri)) {
                val doc = DocumentFile.fromSingleUri(context, uri)
                if (doc != null && doc.renameTo(newDisplayName)) {
                    return@withContext FileOperationResult.Success
                }
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
            }
            val updated = context.contentResolver.update(uri, values, null, null)
            if (updated > 0) FileOperationResult.Success
            else FileOperationResult.Error("Could not rename this media file under scoped storage.")
        } catch (se: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri.authority == MediaStore.AUTHORITY) {
                val pi = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                FileOperationResult.RequiresUserConsent(pi.intentSender)
            } else {
                FileOperationResult.Error(se.localizedMessage ?: "Permission denied for rename")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FileOperationResult.Error(e.localizedMessage ?: "Failed to rename file")
        }
    }

    fun buildShareIntent(uri: Uri, mimeType: String, title: String): Intent {
        val shareUri = if (uri.scheme == "file" && uri.path != null) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(uri.path!!)
            )
        } else {
            uri
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "video/*" }
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun isDocumentUri(uri: Uri): Boolean {
        return android.provider.DocumentsContract.isDocumentUri(context, uri)
    }
}
