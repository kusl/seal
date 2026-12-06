package com.github.kusl.seal.storage

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.documentfile.provider.DocumentFile
import com.github.kusl.seal.data.SavedFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies finished files from a task's private output folder to where the user keeps them.
 *
 * yt-dlp always works inside app-private storage, so it never needs storage permissions and never
 * fights scoped storage. Only finished files are copied out:
 * - by default to Download/Seal through MediaStore (Android 10+, no permission needed),
 * - on Android 8 and 9 to the same folder as plain files (needs WRITE_EXTERNAL_STORAGE),
 * - or to a folder the user picked with the system folder picker.
 */
class OutputStore(private val context: Context) {

    data class Target(
        val customFolderUri: String?,
        /** Folders below the save location, e.g. ["Audio", "My playlist"]. */
        val subfolders: List<String>,
    )

    /** The folders shown in Settings when no custom folder is picked. */
    val defaultLocationLabel: String = "${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER"

    suspend fun publish(outputs: List<OutputFile>, target: Target, log: (String) -> Unit): List<SavedFile> =
        withContext(Dispatchers.IO) {
            val tree = target.customFolderUri?.let { uri -> openTree(uri, log) }
            outputs.map { output ->
                val folders = target.subfolders + output.relativeDir.split('/').filter { it.isNotBlank() }
                val mime = WorkFiles.mimeTypeFor(output.name)
                when {
                    tree != null -> saveToTree(tree, folders, output, mime)
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> saveToMediaStore(folders, output, mime)
                    else -> saveToLegacyDownloads(folders, output, mime)
                }.also { log("Saved ${it.name}") }
            }
        }

    /** True when the picked folder can still be written to (the user may have revoked access). */
    fun canWrite(treeUri: String): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.uri.toString() == treeUri && it.isWritePermission }

    private fun openTree(uri: String, log: (String) -> Unit): DocumentFile? {
        if (!canWrite(uri)) {
            log("Seal no longer has access to the chosen folder; saving to $defaultLocationLabel instead.")
            return null
        }
        return DocumentFile.fromTreeUri(context, Uri.parse(uri))?.takeIf { it.canWrite() }
            ?: run {
                log("The chosen folder is unavailable; saving to $defaultLocationLabel instead.")
                null
            }
    }

    private fun saveToTree(root: DocumentFile, folders: List<String>, output: OutputFile, mime: String): SavedFile {
        var dir = root
        for (name in folders) {
            dir = dir.findFile(name)?.takeIf { it.isDirectory }
                ?: dir.createDirectory(name)
                ?: throw IOException("Could not create folder $name")
        }
        // octet-stream keeps the provider from appending a second extension (e.g. ".opus.ogg").
        val document = dir.createFile("application/octet-stream", output.name)
            ?: throw IOException("Could not create ${output.name}")
        try {
            copy(output.file, document.uri)
        } catch (e: Exception) {
            document.delete()
            throw e
        }
        return SavedFile(document.uri.toString(), document.name ?: output.name, mime, output.file.length())
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToMediaStore(folders: List<String>, output: OutputFile, mime: String): SavedFile {
        val resolver = context.contentResolver
        val relativePath = (listOf(Environment.DIRECTORY_DOWNLOADS, ROOT_FOLDER) + folders).joinToString("/") + "/"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, output.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore refused ${output.name}")
        try {
            copy(output.file, uri)
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        // MediaStore renames on clashes ("name (1).mp4"), so read back the name it chose.
        val savedName = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        return SavedFile(uri.toString(), savedName ?: output.name, mime, output.file.length())
    }

    @Suppress("DEPRECATION") // The public Downloads folder is the documented way on Android 8 and 9.
    private fun saveToLegacyDownloads(folders: List<String>, output: OutputFile, mime: String): SavedFile {
        val base = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), ROOT_FOLDER)
        val dir = folders.fold(base) { parent, name -> File(parent, name) }
        if (!dir.isDirectory && !dir.mkdirs()) {
            throw IOException("Could not create ${dir.path}. Allow storage access for Seal and try again.")
        }
        val target = File(dir, WorkFiles.uniqueName(output.name) { File(dir, it).exists() })
        output.file.copyTo(target)
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime), null)
        return SavedFile(Uri.fromFile(target).toString(), target.name, mime, target.length())
    }

    private fun copy(source: File, destination: Uri) {
        val out = context.contentResolver.openOutputStream(destination, "w")
            ?: throw IOException("Could not open $destination")
        out.use { stream -> source.inputStream().use { it.copyTo(stream, COPY_BUFFER) } }
    }

    private companion object {
        const val ROOT_FOLDER = "Seal"
        const val COPY_BUFFER = 1 shl 20
    }
}
