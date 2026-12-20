package com.example.core.dictionary

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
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
import java.io.BufferedReader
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

/** One lemma sense parsed out of a WordNet data file line. */
internal data class WordNetEntry(
    val word: String,
    val partOfSpeech: String,
    val definition: String,
    val example: String?
)

private val WORDNET_WHITESPACE = Regex("\\s+")
private val WORDNET_EXAMPLE = Regex(";\\s*\"([^\"]*)\"")

/**
 * Parses one line of a WordNet data file (data.noun / data.verb / data.adj / data.adv)
 * into one entry per lemma in the synset. Header/license lines yield an empty list.
 */
internal fun parseWordNetLine(line: String): List<WordNetEntry> {
    if (line.isEmpty() || line.startsWith("  ")) return emptyList()
    val glossIndex = line.indexOf('|')
    if (glossIndex < 0) return emptyList()
    val tokens = line.substring(0, glossIndex).trim().split(WORDNET_WHITESPACE)
    if (tokens.size < 5) return emptyList()
    val partOfSpeech = when (tokens[2]) {
        "n" -> "noun"
        "v" -> "verb"
        "a", "s" -> "adjective"
        "r" -> "adverb"
        else -> return emptyList()
    }
    val wordCount = tokens[3].toIntOrNull(16) ?: return emptyList()
    val maxPossibleWords = ((tokens.size - 4) / 2).coerceAtLeast(0)
    if (wordCount !in 1..512 || maxPossibleWords == 0) return emptyList()
    val boundedCount = minOf(wordCount, maxPossibleWords)
    val words = ArrayList<String>(boundedCount)
    for (i in 0 until boundedCount) {
        val lemma = tokens.getOrNull(4 + i * 2)
            ?.replace('_', ' ')
            ?.trim()
            ?.lowercase(Locale.US)
            ?: break
        if (lemma.isNotEmpty()) words.add(lemma)
    }
    if (words.isEmpty()) return emptyList()

    val gloss = line.substring(glossIndex + 1).trim()
    val exampleMatch = WORDNET_EXAMPLE.find(gloss)
    val definition = gloss
        .substring(0, exampleMatch?.range?.first ?: gloss.length)
        .trim()
        .trimEnd(';')
        .trim()
    if (definition.isEmpty()) return emptyList()
    val example = exampleMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    return words.map { WordNetEntry(it, partOfSpeech, definition, example) }
}

/**
 * Real offline + online English dictionary engine.
 * - Offline: downloads the Princeton WordNet 3.1 database files over HTTPS and indexes
 *   ~150,000 lemmas with part of speech, definitions and usage examples into a local
 *   SQLite database (`english_dict.db`). Falls back to Webster's Unabridged JSON mirrors
 *   when WordNet cannot be fetched.
 * - Online: queries `api.dictionaryapi.dev` for phonetics, part of speech, definitions, and examples.
 * - Web: builds a direct browser definition URL for any word or phrase.
 */
class DictionaryEngine(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()
) {

    companion object {
        private const val WORDNET_BASE_URL = "https://raw.githubusercontent.com/moos/wordnet-db/master/dict/"
        private val WORDNET_DATA_FILES = listOf("data.adj", "data.adv", "data.noun", "data.verb")
        private val DICTIONARY_SOURCE_URLS = listOf(
            "https://raw.githubusercontent.com/matthewreagan/WebstersEnglishDictionary/master/dictionary_compact.json",
            "https://raw.githubusercontent.com/adambom/dictionary/master/dictionary.json"
        )
        private const val ONLINE_DICTIONARY_API_BASE = "https://api.dictionaryapi.dev/api/v2/entries/en/"
        private const val MAX_DICTIONARY_DOWNLOAD_BYTES = 64L * 1024L * 1024L

        private const val ENTRY_INSERT =
            "INSERT OR IGNORE INTO entries (word, pos, definition, example) VALUES (?, ?, ?, ?)"
        private const val CREATE_ENTRIES_TABLE = """
            CREATE TABLE IF NOT EXISTS entries (
                word TEXT NOT NULL,
                pos TEXT,
                definition TEXT NOT NULL,
                example TEXT
            )
        """
        private const val CREATE_ENTRIES_INDEX =
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_entries_word_def ON entries(word, pos, definition)"
        private const val MAX_DEFINITIONS_PER_SENSE = 8
        private const val MAX_ROWS_PER_LOOKUP = 60

        /** Common irregular inflections mapped to their dictionary headword. */
        private val IRREGULAR_FORMS = mapOf(
            "went" to "go", "gone" to "go", "children" to "child", "men" to "man",
            "women" to "woman", "teeth" to "tooth", "feet" to "foot", "mice" to "mouse",
            "geese" to "goose", "people" to "person", "better" to "good", "best" to "good",
            "worse" to "bad", "worst" to "bad", "was" to "be", "were" to "be", "been" to "be",
            "is" to "be", "are" to "be", "am" to "be", "has" to "have", "had" to "have",
            "did" to "do", "done" to "do", "does" to "do", "ate" to "eat", "eaten" to "eat",
            "gave" to "give", "given" to "give", "took" to "take", "taken" to "take",
            "came" to "come", "saw" to "see", "seen" to "see", "made" to "make",
            "said" to "say", "told" to "tell", "thought" to "think", "bought" to "buy",
            "brought" to "bring", "caught" to "catch", "taught" to "teach", "ran" to "run",
            "sat" to "sit", "stood" to "stand", "understood" to "understand",
            "wrote" to "write", "written" to "write", "spoke" to "speak", "spoken" to "speak",
            "broke" to "break", "broken" to "break", "fell" to "fall", "fallen" to "fall",
            "felt" to "feel", "left" to "leave", "lost" to "lose", "met" to "meet",
            "paid" to "pay", "sold" to "sell", "sent" to "send", "spent" to "spend",
            "won" to "win", "knew" to "know", "known" to "know", "grew" to "grow",
            "grown" to "grow", "drew" to "draw", "drawn" to "draw", "flew" to "fly",
            "flown" to "fly", "drove" to "drive", "driven" to "drive", "rose" to "rise",
            "risen" to "rise", "led" to "lead", "held" to "hold", "kept" to "keep",
            "slept" to "sleep", "wore" to "wear", "worn" to "wear", "chose" to "choose",
            "chosen" to "choose", "became" to "become", "began" to "begin", "begun" to "begin",
            "drank" to "drink", "drunk" to "drink", "swam" to "swim", "swum" to "swim",
            "threw" to "throw", "thrown" to "throw", "woke" to "wake", "woken" to "wake",
            "hid" to "hide", "hidden" to "hide", "bit" to "bite", "bitten" to "bite",
            "beat" to "beat", "beaten" to "beat", "bore" to "bear", "borne" to "bear",
            "found" to "find", "hung" to "hang", "stuck" to "stick", "struck" to "strike",
            "sought" to "seek", "fought" to "fight", "shot" to "shoot", "got" to "get",
            "gotten" to "get", "forgot" to "forget", "forgotten" to "forget"
        )

        fun normalizeWord(raw: String): String {
            return raw.trim()
                .replace('\u2019', '\'')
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
            if (w.endsWith("ves") && w.length > 4) {
                out.add(w.dropLast(3) + "f")
                out.add(w.dropLast(3) + "fe")
            }
            if (w.endsWith("es") && w.length > 3) out.add(w.dropLast(2))
            if (w.endsWith("s") && w.length > 2 && !w.endsWith("ss")) out.add(w.dropLast(1))
            if (w.endsWith("ied") && w.length > 4) out.add(w.dropLast(3) + "y")
            if (w.endsWith("ier") && w.length > 4) out.add(w.dropLast(3) + "y")
            if (w.endsWith("iest") && w.length > 5) out.add(w.dropLast(4) + "y")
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
            if (w.endsWith("men") && w.length > 4) out.add(w.dropLast(3) + "man")
            // Resolve irregular inflections of the word itself or of a derived stem.
            out.toList().forEach { form -> IRREGULAR_FORMS[form]?.let { out.add(it) } }
            return out.toList()
        }
    }

    private class SenseBucket {
        val definitions = mutableListOf<String>()
        val examples = mutableListOf<String>()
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
        var count = 0
        var hasPosColumn = false
        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                hasPosColumn = runCatching {
                    db.rawQuery("PRAGMA table_info(entries)", null).use { cursor ->
                        val nameIndex = cursor.getColumnIndex("name")
                        var found = false
                        while (cursor.moveToNext()) {
                            if (nameIndex >= 0 && cursor.getString(nameIndex) == "pos") {
                                found = true
                                break
                            }
                        }
                        found
                    }
                }.getOrDefault(false)
                db.rawQuery("SELECT COUNT(*) FROM entries", null).use { cursor ->
                    if (cursor.moveToFirst()) count = cursor.getInt(0)
                }
            }
        }
        if (count <= 0) return DictionaryStatus(isDownloaded = false)
        if (!hasPosColumn) {
            // Legacy Webster's database from an older app version - the modern
            // WordNet database has to be downloaded once to replace it.
            return DictionaryStatus(
                isDownloaded = false,
                wordCount = count,
                sizeBytes = file.length(),
                statusMessage = "Dictionary update available - download the improved offline dictionary"
            )
        }
        return DictionaryStatus(
            isDownloaded = true,
            wordCount = count,
            sizeBytes = file.length(),
            statusMessage = "Offline English Dictionary ready"
        )
    }

    /**
     * Downloads WordNet (with Webster's JSON mirrors as fallback) and indexes it locally.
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
                try {
                    return@runCatching downloadAndIndexWordNet()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastError = t
                }

                // Fallback: Webster's Unabridged JSON mirrors.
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

    private suspend fun downloadAndIndexWordNet(): DictionaryStatus {
        val tempDb = prepareTempDatabaseFile()
        try {
            var inserted = 0
            SQLiteDatabase.openOrCreateDatabase(tempDb, null).use { db ->
                configureBulkImport(db)
                createEntriesSchema(db)
                val stmt = db.compileStatement(ENTRY_INSERT)
                db.beginTransaction()
                try {
                    WORDNET_DATA_FILES.forEachIndexed { index, fileName ->
                        coroutineContext.ensureActive()
                        _status.value = _status.value.copy(
                            progressFraction = 0.05f + 0.9f * (index.toFloat() / WORDNET_DATA_FILES.size),
                            statusMessage = "Downloading WordNet dictionary (${index + 1}/${WORDNET_DATA_FILES.size})..."
                        )
                        val request = Request.Builder()
                            .url(WORDNET_BASE_URL + fileName)
                            .header("User-Agent", "OpenFile-Android")
                            .build()
                        httpClient.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                throw IllegalStateException("HTTP ${response.code} downloading $fileName")
                            }
                            val body = response.body ?: throw IllegalStateException("Empty response for $fileName")
                            val contentLength = body.contentLength()
                            val counting = CountingInputStream(body.byteStream()) { bytesRead ->
                                val fileFraction = if (contentLength > 0L) {
                                    (bytesRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                val overall = (index + fileFraction) / WORDNET_DATA_FILES.size
                                _status.value = _status.value.copy(
                                    progressFraction = (0.05f + overall * 0.9f).coerceIn(0.05f, 0.95f)
                                )
                            }
                            inserted += indexWordNetStream(db, stmt, counting)
                        }
                    }
                    require(inserted > 0) { "Dictionary contained 0 valid entries" }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                    stmt.close()
                }
            }
            swapInDatabase(tempDb)
            val finalStatus = readCurrentStatus().copy(
                isDownloading = false,
                progressFraction = 1f,
                statusMessage = "Offline English Dictionary installed",
                errorMessage = null
            )
            _status.value = finalStatus
            return finalStatus
        } catch (t: Throwable) {
            runCatching { tempDb.delete() }
            throw t
        }
    }

    private suspend fun indexWordNetStream(
        db: SQLiteDatabase,
        stmt: SQLiteStatement,
        input: InputStream
    ): Int {
        var inserted = 0
        var lineCount = 0
        BufferedReader(InputStreamReader(input, Charsets.UTF_8), 64 * 1024).use { reader ->
            while (true) {
                if (lineCount++ % 512 == 0) coroutineContext.ensureActive()
                val line = reader.readLine() ?: break
                for (entry in parseWordNetLine(line)) {
                    stmt.bindString(1, entry.word)
                    stmt.bindString(2, entry.partOfSpeech)
                    stmt.bindString(3, entry.definition)
                    if (entry.example != null) stmt.bindString(4, entry.example) else stmt.bindNull(4)
                    if (stmt.executeInsert() != -1L) inserted++
                }
            }
        }
        return inserted
    }

    /**
     * Indexes WordNet data file streams (used by unit tests to verify offline indexing
     * without network access) and atomically swaps the result into place.
     */
    suspend fun indexFromWordNetStreams(streams: List<InputStream>): Int = withContext(Dispatchers.IO) {
        val tempDb = prepareTempDatabaseFile()
        try {
            var inserted = 0
            SQLiteDatabase.openOrCreateDatabase(tempDb, null).use { db ->
                configureBulkImport(db)
                createEntriesSchema(db)
                val stmt = db.compileStatement(ENTRY_INSERT)
                db.beginTransaction()
                try {
                    streams.forEach { stream -> inserted += indexWordNetStream(db, stmt, stream) }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                    stmt.close()
                }
            }
            if (inserted <= 0) {
                tempDb.delete()
                return@withContext 0
            }
            swapInDatabase(tempDb)
            refreshStatus()
            inserted
        } catch (t: Throwable) {
            runCatching { tempDb.delete() }
            throw t
        }
    }

    /**
     * Streams a JSON object (`{ "word": "definition", ... }`) into a fresh SQLite database
     * and atomically swaps it into place. Exposed as internal/public so unit tests can verify
     * offline indexing without requiring network access.
     */
    suspend fun indexFromJsonStream(inputStream: InputStream): Int = withContext(Dispatchers.IO) {
        val tempDb = prepareTempDatabaseFile()
        try {
            var inserted = 0
            SQLiteDatabase.openOrCreateDatabase(tempDb, null).use { db ->
                configureBulkImport(db)
                createEntriesSchema(db)
                val stmt = db.compileStatement(ENTRY_INSERT)
                db.beginTransaction()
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
                                stmt.bindString(2, "Definition")
                                stmt.bindString(3, definition)
                                stmt.bindNull(4)
                                if (stmt.executeInsert() != -1L) inserted++
                            }
                        }
                        reader.endObject()
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                    stmt.close()
                }
            }
            if (inserted <= 0) {
                tempDb.delete()
                return@withContext 0
            }
            swapInDatabase(tempDb)
            refreshStatus()
            inserted
        } catch (t: Throwable) {
            runCatching { tempDb.delete() }
            throw t
        }
    }

    private fun prepareTempDatabaseFile(): File {
        val tempDb = File(dictDir, "english_dict.tmp.db")
        if (tempDb.exists()) tempDb.delete()
        File(dictDir, "english_dict.tmp.db-journal").delete()
        File(dictDir, "english_dict.tmp.db-wal").delete()
        File(dictDir, "english_dict.tmp.db-shm").delete()
        return tempDb
    }

    private fun configureBulkImport(db: SQLiteDatabase) {
        // PRAGMA statements that return a result row must use rawQuery on Android's SQLiteDatabase.
        runCatching { db.rawQuery("PRAGMA synchronous = OFF", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA journal_mode = MEMORY", null).use { it.moveToFirst() } }
    }

    private fun createEntriesSchema(db: SQLiteDatabase) {
        db.execSQL(CREATE_ENTRIES_TABLE)
        db.execSQL(CREATE_ENTRIES_INDEX)
    }

    private fun swapInDatabase(tempDb: File) {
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
     * Looks up [rawWord] in the local offline SQLite dictionary (exact match first, then
     * morphological stemming and irregular inflections).
     */
    suspend fun lookupOffline(rawWord: String): DictionaryDefinitionResult? = withContext(Dispatchers.IO) {
        val file = dbFile
        if (!file.exists() || file.length() <= 0L) return@withContext null
        val candidates = candidateStems(rawWord)
        if (candidates.isEmpty()) return@withContext null

        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                for (candidate in candidates) {
                    val result = queryDefinitions(db, candidate)
                    if (result != null) {
                        return@use result.copy(queriedWord = rawWord.trim())
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun queryDefinitions(db: SQLiteDatabase, word: String): DictionaryDefinitionResult? {
        db.rawQuery(
            "SELECT * FROM entries WHERE word = ? LIMIT $MAX_ROWS_PER_LOOKUP",
            arrayOf(word)
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            val wordIndex = cursor.getColumnIndex("word")
            val definitionIndex = cursor.getColumnIndex("definition")
            if (definitionIndex < 0) return null
            val posIndex = cursor.getColumnIndex("pos")
            val exampleIndex = cursor.getColumnIndex("example")
            val matched = if (wordIndex >= 0) cursor.getString(wordIndex) ?: word else word
            val senses = LinkedHashMap<String, SenseBucket>()
            var hasStructuredPartOfSpeech = false
            do {
                val definition = cursor.getString(definitionIndex)?.trim().orEmpty()
                if (definition.isEmpty()) continue
                val partOfSpeech = if (posIndex >= 0) {
                    cursor.getString(posIndex)?.trim()?.takeIf { it.isNotEmpty() } ?: "Definition"
                } else {
                    "Definition"
                }
                if (partOfSpeech != "Definition") hasStructuredPartOfSpeech = true
                val example = if (exampleIndex >= 0) {
                    cursor.getString(exampleIndex)?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                val bucket = senses.getOrPut(partOfSpeech) { SenseBucket() }
                if (bucket.definitions.size < MAX_DEFINITIONS_PER_SENSE && definition !in bucket.definitions) {
                    bucket.definitions.add(definition)
                }
                if (example != null && bucket.examples.size < 2 && example !in bucket.examples) {
                    bucket.examples.add(example)
                }
            } while (cursor.moveToNext())
            if (senses.isEmpty()) return null
            return DictionaryDefinitionResult(
                queriedWord = word,
                matchedWord = matched,
                senses = senses.map { (pos, bucket) ->
                    DictionarySense(partOfSpeech = pos, definitions = bucket.definitions, examples = bucket.examples)
                },
                sourceLabel = if (hasStructuredPartOfSpeech) "Offline WordNet Dictionary" else "Offline Webster's Dictionary",
                isOffline = true
            )
        }
    }

    /**
     * Returns up to six nearby headwords for a word that was not found, used to show
     * "Did you mean" chips in the lookup sheet.
     */
    suspend fun suggestOffline(rawWord: String): List<String> = withContext(Dispatchers.IO) {
        val word = normalizeWord(rawWord)
        if (word.length < 2) return@withContext emptyList()
        val file = dbFile
        if (!file.exists() || file.length() <= 0L) return@withContext emptyList()
        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                fun prefixMatches(prefix: String): List<String> {
                    if (prefix.isEmpty()) return emptyList()
                    val out = mutableListOf<String>()
                    db.rawQuery(
                        "SELECT DISTINCT word FROM entries WHERE word >= ? AND word < ? " +
                            "ORDER BY length(word), word LIMIT 6",
                        arrayOf(prefix, "$prefix\uFFFF")
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val suggestion = cursor.getString(0)
                            if (suggestion != word) out.add(suggestion)
                        }
                    }
                    return out
                }
                prefixMatches(word)
                    .ifEmpty { prefixMatches(word.take(3)) }
                    .ifEmpty { prefixMatches(word.take(2)) }
            }
        }.getOrDefault(emptyList())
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
                val jsonText = response.body?.byteStream()?.use { stream ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = stream.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > 1024 * 1024) {
                            throw IllegalStateException("Online dictionary response exceeded maximum safe size.")
                        }
                        out.write(buf, 0, n)
                    }
                    out.toString("UTF-8")
                }.orEmpty()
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
