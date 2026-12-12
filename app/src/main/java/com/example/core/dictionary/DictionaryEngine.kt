package com.example.core.dictionary

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.JsonReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class DictionaryStatus(
    val isDownloaded: Boolean = false,
    val wordCount: Int = 0,
    val sizeBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val progressFraction: Float = 0f,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class DictionarySense(
    val partOfSpeech: String,
    val definitions: List<String>,
    val examples: List<String> = emptyList()
)

data class DictionaryDefinitionResult(
    val queriedWord: String,
    val matchedWord: String,
    val phonetic: String? = null,
    val senses: List<DictionarySense> = emptyList(),
    val sourceLabel: String = "Offline Dictionary",
    val isOffline: Boolean = true
)

/**
 * Real offline + online English dictionary engine.
 * - Offline: downloads public-domain Webster's Unabridged English Dictionary JSON over HTTPS
 *   and indexes ~100,000+ entries into a fast local SQLite database (`english_dict.db`).
 * - Online: queries `api.dictionaryapi.dev` for phonetics, part of speech, definitions, and examples.
 * - Web: builds a direct browser definition URL for any word or phrase.
 */
class DictionaryEngine(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    companion object {
        private val DICTIONARY_SOURCE_URLS = listOf(
            "https://raw.githubusercontent.com/matthewreagan/WebstersEnglishDictionary/master/dictionary_compact.json",
            "https://raw.githubusercontent.com/adambom/dictionary/master/dictionary.json"
        )
        private const val ONLINE_DICTIONARY_API_BASE = "https://api.dictionaryapi.dev/api/v2/entries/en/"
        private const val MAX_DICTIONARY_DOWNLOAD_BYTES = 64L * 1024L * 1024L

        fun normalizeWord(raw: String): String {
            return raw.trim()
                .trim { ch -> !ch.isLetterOrDigit() && ch != '\'' && ch != '-' }
                .lowercase(Locale.US)
        }

        fun buildWebSearchUrl(query: String): String {
            val cleaned = query.trim().ifBlank { "dictionary" }
            val encoded = URLEncoder.encode("define $cleaned", "UTF-8")
            return "https://www.google.com/search?q=$encoded"
        }

        fun candidateStems(word: String): List<String> {
            val w = normalizeWord(word)
            if (w.isEmpty()) return emptyList()
            val out = LinkedHashSet<String>()
            out.add(w)
            if (w.endsWith("'s") && w.length > 3) out.add(w.dropLast(2))
            if (w.endsWith("ies") && w.length > 4) out.add(w.dropLast(3) + "y")
            if (w.endsWith("es") && w.length > 3) out.add(w.dropLast(2))
            if (w.endsWith("s") && w.length > 2 && !w.endsWith("ss")) out.add(w.dropLast(1))
            if (w.endsWith("ied") && w.length > 4) out.add(w.dropLast(3) + "y")
            if (w.endsWith("ed") && w.length > 3) {
                val base = w.dropLast(2)
                out.add(base)
                out.add(base + "e")
                if (base.length >= 2 && base.last() == base[base.length - 2]) {
                    out.add(base.dropLast(1))
                }
            }
            if (w.endsWith("ing") && w.length > 5) {
                val base = w.dropLast(3)
                out.add(base)
                out.add(base + "e")
                if (base.length >= 2 && base.last() == base[base.length - 2]) {
                    out.add(base.dropLast(1))
                }
            }
            if (w.endsWith("ly") && w.length > 4) out.add(w.dropLast(2))
            if (w.endsWith("er") && w.length > 4) {
                out.add(w.dropLast(2))
                out.add(w.dropLast(1))
            }
            if (w.endsWith("est") && w.length > 5) {
                out.add(w.dropLast(3))
                out.add(w.dropLast(2))
            }
            return out.toList()
        }
    }

    private val dictDir: File
        get() = File(context.filesDir, "dictionary").apply { if (!exists()) mkdirs() }

    private val dbFile: File
        get() = File(dictDir, "english_dict.db")

    private val downloadMutex = Mutex()
    private val _status = MutableStateFlow(DictionaryStatus())
    val status: StateFlow<DictionaryStatus> = _status.asStateFlow()

    suspend fun refreshStatusAsync() = withContext(Dispatchers.IO) {
        refreshStatus()
    }

    fun refreshStatus() {
        val current = _status.value
        if (!current.isDownloading) {
            _status.value = readCurrentStatus()
        }
    }

    private fun readCurrentStatus(): DictionaryStatus {
        val file = dbFile
        if (!file.exists() || file.length() <= 0L) {
            return DictionaryStatus(isDownloaded = false)
        }
        val count = runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT COUNT(*) FROM entries", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
            }
        }.getOrDefault(0)
        return if (count > 0) {
            DictionaryStatus(
                isDownloaded = true,
                wordCount = count,
                sizeBytes = file.length(),
                statusMessage = "Offline English Dictionary ready"
            )
        } else {
            DictionaryStatus(isDownloaded = false)
        }
    }

    /**
     * Downloads the public-domain Webster's English Dictionary and indexes it locally into SQLite.
     */
    suspend fun downloadOfflineDictionary(): Result<DictionaryStatus> = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            runCatching {
                _status.value = _status.value.copy(
                    isDownloading = true,
                    progressFraction = 0.02f,
                    statusMessage = "Connecting to English dictionary mirror...",
                    errorMessage = null
                )

                var lastError: Throwable? = null
                for (url in DICTIONARY_SOURCE_URLS) {
                    coroutineContext.ensureActive()
                    try {
                        val request = Request.Builder()
                            .url(url)
                            .header("User-Agent", "OpenFile-Android")
                            .build()
                        httpClient.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                throw IllegalStateException("HTTP ${response.code} downloading dictionary")
                            }
                            val body = response.body ?: throw IllegalStateException("Empty dictionary response")
                            val contentLength = body.contentLength()
                            _status.value = _status.value.copy(
                                progressFraction = 0.08f,
                                statusMessage = "Downloading & indexing English dictionary..."
                            )
                            val countingInput = CountingInputStream(body.byteStream()) { bytesRead ->
                                val frac = if (contentLength > 0L) {
                                    0.08f + (bytesRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f) * 0.88f
                                } else {
                                    // Typical compact JSON is ~10 MB
                                    0.08f + (bytesRead.toFloat() / 10_500_000f).coerceIn(0f, 0.88f)
                                }
                                _status.value = _status.value.copy(
                                    progressFraction = frac.coerceIn(0.08f, 0.96f),
                                    statusMessage = "Indexing offline dictionary (${bytesRead / 1024} KB)..."
                                )
                            }
                            val indexedCount = indexFromJsonStream(countingInput)
                            require(indexedCount > 0) { "Dictionary contained 0 valid entries" }
                        }
                        val finalStatus = readCurrentStatus().copy(
                            isDownloading = false,
                            progressFraction = 1f,
                            statusMessage = "Offline English Dictionary installed",
                            errorMessage = null
                        )
                        _status.value = finalStatus
                        return@runCatching finalStatus
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        lastError = t
                    }
                }
                throw lastError ?: IllegalStateException("Failed to download English dictionary")
            }.onFailure { err ->
                if (err is CancellationException) {
                    _status.value = readCurrentStatus()
                } else {
                    _status.value = readCurrentStatus().copy(
                        isDownloading = false,
                        progressFraction = 0f,
                        errorMessage = err.message ?: "Dictionary download failed"
                    )
                }
            }
        }
    }

    /**
     * Streams a JSON object (`{ "word": "definition", ... }`) into a fresh SQLite database
     * and atomically swaps it into place. Exposed as internal/public so unit tests can verify
     * offline indexing without requiring network access.
     */
    suspend fun indexFromJsonStream(inputStream: InputStream): Int = withContext(Dispatchers.IO) {
        val tempDb = File(dictDir, "english_dict.tmp.db")
        if (tempDb.exists()) tempDb.delete()
        File(dictDir, "english_dict.tmp.db-journal").delete()
        File(dictDir, "english_dict.tmp.db-wal").delete()
        File(dictDir, "english_dict.tmp.db-shm").delete()

        var inserted = 0
        try {
            val db = SQLiteDatabase.openOrCreateDatabase(tempDb, null)
            db.use { sqlite ->
                // PRAGMA statements that return a result row (e.g. journal_mode) must use rawQuery
                // on Android's SQLiteDatabase; execSQL throws SQLiteException on result-returning PRAGMAs.
                runCatching {
                    sqlite.rawQuery("PRAGMA synchronous = OFF", null).use { it.moveToFirst() }
                }
                runCatching {
                    sqlite.rawQuery("PRAGMA journal_mode = MEMORY", null).use { it.moveToFirst() }
                }
                sqlite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS entries (
                        word TEXT PRIMARY KEY NOT NULL,
                        definition TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                val stmt = sqlite.compileStatement(
                    "INSERT OR REPLACE INTO entries (word, definition) VALUES (?, ?)"
                )
                sqlite.beginTransaction()
                try {
                    JsonReader(InputStreamReader(BufferedInputStream(inputStream, 64 * 1024), Charsets.UTF_8)).use { reader ->
                        reader.isLenient = true
                        reader.beginObject()
                        while (reader.hasNext()) {
                            coroutineContext.ensureActive()
                            val rawKey = reader.nextName()
                            val rawDef = try {
                                reader.nextString()
                            } catch (_: Throwable) {
                                reader.skipValue()
                                ""
                            }
                            val key = rawKey.trim().lowercase(Locale.US)
                            val definition = rawDef.trim()
                            if (key.isNotEmpty() && definition.isNotEmpty()) {
                                stmt.bindString(1, key)
                                stmt.bindString(2, definition)
                                stmt.executeInsert()
                                inserted++
                            }
                        }
                        reader.endObject()
                    }
                    sqlite.setTransactionSuccessful()
                } finally {
                    sqlite.endTransaction()
                    stmt.close()
                }
            }

            if (inserted <= 0) {
                tempDb.delete()
                return@withContext 0
            }

            val dest = dbFile
            val backup = File(dictDir, "english_dict.db.bak")
            if (backup.exists()) backup.delete()
            val backedUp = dest.exists() && dest.renameTo(backup)
            File(dictDir, "english_dict.db-journal").delete()
            File(dictDir, "english_dict.db-wal").delete()
            File(dictDir, "english_dict.db-shm").delete()
            try {
                if (!tempDb.renameTo(dest)) {
                    tempDb.copyTo(dest, overwrite = true)
                    tempDb.delete()
                }
                if (backedUp) runCatching { backup.delete() }
            } catch (swapErr: Throwable) {
                if (backedUp && backup.exists() && !dest.exists()) {
                    runCatching { backup.renameTo(dest) }
                }
                throw swapErr
            }
            refreshStatus()
            inserted
        } catch (t: Throwable) {
            runCatching { tempDb.delete() }
            throw t
        }
    }

    /**
     * Deletes the offline English dictionary database to reclaim local storage.
     */
    suspend fun deleteOfflineDictionary(): Boolean = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            val deleted = runCatching {
                dbFile.delete()
                File(dictDir, "english_dict.db-journal").delete()
                File(dictDir, "english_dict.db-wal").delete()
                File(dictDir, "english_dict.db-shm").delete()
                true
            }.getOrDefault(false)
            _status.value = DictionaryStatus(isDownloaded = false)
            deleted
        }
    }

    /**
     * Looks up [rawWord] in the local offline SQLite dictionary (with basic English stemming fallback).
     */
    suspend fun lookupOffline(rawWord: String): DictionaryDefinitionResult? = withContext(Dispatchers.IO) {
        val file = dbFile
        if (!file.exists() || file.length() <= 0L) return@withContext null
        val candidates = candidateStems(rawWord)
        if (candidates.isEmpty()) return@withContext null

        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                for (candidate in candidates) {
                    db.rawQuery(
                        "SELECT word, definition FROM entries WHERE word = ? LIMIT 1",
                        arrayOf(candidate)
                    ).use { cursor ->
                        if (cursor.moveToFirst()) {
                            val matched = cursor.getString(0)
                            val rawDef = cursor.getString(1)
                            val splitDefs = formatOfflineDefinition(rawDef)
                            return@use DictionaryDefinitionResult(
                                queriedWord = rawWord.trim(),
                                matchedWord = matched,
                                senses = listOf(
                                    DictionarySense(
                                        partOfSpeech = "Definition",
                                        definitions = splitDefs
                                    )
                                ),
                                sourceLabel = "Offline Webster's Dictionary",
                                isOffline = true
                            )
                        }
                    }
                }
                null
            }
        }.getOrNull()
    }

    /**
     * Looks up [rawWord] online via the Free Dictionary API (`api.dictionaryapi.dev`).
     */
    suspend fun lookupOnline(rawWord: String): Result<DictionaryDefinitionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = normalizeWord(rawWord)
            require(cleaned.isNotEmpty()) { "Select a valid word to define" }
            val encodedPath = URLEncoder.encode(cleaned, "UTF-8").replace("+", "%20")
            val url = ONLINE_DICTIONARY_API_BASE + encodedPath
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "OpenFile-Android")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    throw NoSuchElementException("No online definition found for \"$cleaned\"")
                }
                if (!response.isSuccessful) {
                    throw IllegalStateException("Online dictionary returned HTTP ${response.code}")
                }
                val jsonText = response.body?.string().orEmpty()
                parseFreeDictionaryApiJson(rawWord.trim(), jsonText)
            }
        }
    }

    private fun parseFreeDictionaryApiJson(queried: String, jsonText: String): DictionaryDefinitionResult {
        val arr = JSONArray(jsonText)
        if (arr.length() == 0) {
            throw NoSuchElementException("No definition found for \"$queried\"")
        }
        val first = arr.getJSONObject(0)
        val matchedWord = first.optString("word", queried)
        var phonetic = first.optString("phonetic", "").ifBlank { null }
        if (phonetic == null) {
            val phonetics = first.optJSONArray("phonetics")
            if (phonetics != null) {
                for (i in 0 until phonetics.length()) {
                    val pText = phonetics.optJSONObject(i)?.optString("text", "").orEmpty()
                    if (pText.isNotBlank()) {
                        phonetic = pText
                        break
                    }
                }
            }
        }
        val senses = mutableListOf<DictionarySense>()
        val meanings = first.optJSONArray("meanings")
        if (meanings != null) {
            for (i in 0 until meanings.length()) {
                val meaningObj = meanings.optJSONObject(i) ?: continue
                val pos = meaningObj.optString("partOfSpeech", "Definition")
                val defsArr = meaningObj.optJSONArray("definitions") ?: continue
                val defs = mutableListOf<String>()
                val examples = mutableListOf<String>()
                for (j in 0 until minOf(defsArr.length(), 4)) {
                    val defObj = defsArr.optJSONObject(j) ?: continue
                    val defText = defObj.optString("definition", "").trim()
                    if (defText.isNotEmpty()) defs.add(defText)
                    val ex = defObj.optString("example", "").trim()
                    if (ex.isNotEmpty()) examples.add(ex)
                }
                if (defs.isNotEmpty()) {
                    senses.add(DictionarySense(partOfSpeech = pos, definitions = defs, examples = examples))
                }
            }
        }
        return DictionaryDefinitionResult(
            queriedWord = queried,
            matchedWord = matchedWord,
            phonetic = phonetic,
            senses = senses,
            sourceLabel = "Online Dictionary",
            isOffline = false
        )
    }

    private fun formatOfflineDefinition(raw: String): List<String> {
        val normalized = raw.replace(Regex("\\s+"), " ").trim()
        // Split numbered Webster senses (e.g., "1. ... 2. ...") cleanly when present
        val parts = normalized.split(Regex("(?=\\b[1-9]\\.\\s)"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return if (parts.isEmpty()) listOf(normalized) else parts.take(6)
    }

    private class CountingInputStream(
        private val delegate: InputStream,
        private val onProgressBytes: (Long) -> Unit
    ) : InputStream() {
        private var totalRead = 0L
        private var lastReported = 0L

        override fun read(): Int {
            val b = delegate.read()
            if (b >= 0) {
                totalRead++
                maybeReport()
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) {
                totalRead += n
                maybeReport()
            }
            return n
        }

        private fun maybeReport() {
            if (totalRead > MAX_DICTIONARY_DOWNLOAD_BYTES) {
                throw IllegalStateException("Dictionary download exceeded 64 MB safety limit")
            }
            if (totalRead - lastReported >= 128 * 1024L) {
                lastReported = totalRead
                onProgressBytes(totalRead)
            }
        }

        override fun close() {
            delegate.close()
        }
    }
}
