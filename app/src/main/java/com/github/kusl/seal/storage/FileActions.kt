package com.github.kusl.seal.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.github.kusl.seal.data.SavedFile
import java.io.File

/** Opening, sharing and deleting files Seal has saved. */
object FileActions {

    fun viewIntent(context: Context, file: SavedFile): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(readableUri(context, file), file.mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    fun shareIntent(context: Context, files: List<SavedFile>): Intent {
        val uris = ArrayList(files.map { readableUri(context, it) })
        val type = files.map { it.mimeType }.distinct().singleOrNull() ?: "*/*"
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        send.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Deletes the file. Returns false if Android refused, which happens to MediaStore files after a reinstall. */
    fun delete(context: Context, file: SavedFile): Boolean = try {
        val uri = Uri.parse(file.uri)
        when {
            uri.scheme == "file" -> uri.path?.let { File(it).delete() } ?: false
            DocumentsContract.isDocumentUri(context, uri) -> DocumentFile.fromSingleUri(context, uri)?.delete() == true
            else -> context.contentResolver.delete(uri, null, null) > 0
        }
    } catch (e: SecurityException) {
        Log.w(TAG, "Not allowed to delete ${file.uri}", e)
        false
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Cannot delete ${file.uri}", e)
        false
    }

    private fun readableUri(context: Context, file: SavedFile): Uri {
        val uri = Uri.parse(file.uri)
        val path = uri.path
        if (uri.scheme != "file" || path == null) return uri
        return FileProvider.getUriForFile(context, "${context.packageName}.files", File(path))
    }

    private const val TAG = "FileActions"
}
