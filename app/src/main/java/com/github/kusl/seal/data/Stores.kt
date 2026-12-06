package com.github.kusl.seal.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Lenient on read so files from older and newer versions of the app keep loading. */
internal val StoreJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
    explicitNulls = false
}

/** DataStore serializer for any @Serializable class, written as JSON. */
internal class JsonSerializer<T>(
    private val serializer: KSerializer<T>,
    override val defaultValue: T,
) : Serializer<T> {
    override suspend fun readFrom(input: InputStream): T = try {
        StoreJson.decodeFromString(serializer, input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Unreadable ${serializer.descriptor.serialName}", e)
    } catch (e: IllegalArgumentException) {
        throw CorruptionException("Unreadable ${serializer.descriptor.serialName}", e)
    }

    override suspend fun writeTo(t: T, output: OutputStream) {
        output.write(StoreJson.encodeToString(serializer, t).encodeToByteArray())
    }
}

private fun <T> jsonStore(context: Context, scope: CoroutineScope, name: String, serializer: KSerializer<T>, default: T): DataStore<T> =
    DataStoreFactory.create(
        serializer = JsonSerializer(serializer, default),
        // A damaged file would otherwise make every read throw; start fresh instead.
        corruptionHandler = ReplaceFileCorruptionHandler { default },
        scope = CoroutineScope(scope.coroutineContext + Dispatchers.IO),
        produceFile = { context.dataStoreFile(name) },
    )

class SettingsRepository(context: Context, private val scope: CoroutineScope) {
    private val store = jsonStore(context, scope, "settings.json", Settings.serializer(), Settings())

    /** The current settings. Starts with defaults for the moment before the file has been read. */
    val state: StateFlow<Settings> = store.data.stateIn(scope, SharingStarted.Eagerly, Settings())

    /** The settings as stored, waiting for the file to be read if necessary. */
    suspend fun current(): Settings = store.data.first()

    suspend fun update(transform: (Settings) -> Settings) {
        store.updateData(transform)
    }

    /** Fire-and-forget version for UI callbacks. */
    fun edit(transform: (Settings) -> Settings) {
        scope.launch { update(transform) }
    }
}

class HistoryRepository(context: Context, private val scope: CoroutineScope) {
    private val store = jsonStore(context, scope, "history.json", HistoryData.serializer(), HistoryData())

    val items: StateFlow<List<HistoryItem>> = store.data
        .map { it.items }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    suspend fun add(item: HistoryItem) {
        store.updateData { data -> data.copy(items = (listOf(item) + data.items.filter { it.id != item.id }).take(MAX_ITEMS)) }
    }

    fun remove(ids: Set<String>) {
        scope.launch { store.updateData { data -> data.copy(items = data.items.filterNot { it.id in ids }) } }
    }

    fun clear() {
        scope.launch { store.updateData { HistoryData() } }
    }

    private companion object {
        const val MAX_ITEMS = 2000
    }
}

/** The imported Netscape cookies file that yt-dlp reads with `--cookies`. */
class CookieStore(private val context: Context, scope: CoroutineScope) {
    val file: File get() = File(context.filesDir, "cookies.txt")

    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { _available.value = file.isFile && file.length() > 0 }
    }

    /** Copies the picked file in. Returns false if it doesn't look like a Netscape cookies file. */
    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read the selected file")
        val tmp = File(context.filesDir, "cookies.txt.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        _available.value = true
        val head = bytes.decodeToString().lineSequence().firstOrNull().orEmpty()
        head.contains("Netscape HTTP Cookie File") || head.contains("# HTTP Cookie File")
    }

    suspend fun delete() = withContext(Dispatchers.IO) {
        file.delete()
        _available.value = false
    }
}
