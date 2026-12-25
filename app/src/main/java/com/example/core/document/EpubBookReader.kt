package com.example.core.document

import android.content.Context
import android.net.Uri
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

enum class EpubReaderTheme(
    val label: String,
    val bgHex: String,
    val fgHex: String,
    val mutedHex: String,
    val linkHex: String
) {
    DAY("Day", "#FFFFFF", "#1E222A", "#616A7A", "#1565C0"),
    WARM("Warm", "#F4EAD5", "#3E2F1C", "#7A654A", "#8D4B14"),
    NIGHT("Night", "#12141A", "#E6E9F0", "#9EA6B8", "#8AB4F8")
}

data class EpubChapter(
    val index: Int,
    val id: String,
    val title: String,
    val zipPath: String,
    val mediaType: String
)

data class EpubBookMetadata(
    val title: String,
    val author: String,
    val language: String,
    val chapters: List<EpubChapter>
) {
    val isBookRtl: Boolean
        get() = EpubBookReader.isRtlLanguage(language)
}

/**
 * Lightweight, read-only, streaming EPUB book parser for OpenFile's built-in reader MVP (#40 Phase 3).
 * Reuses [EpubCoverExtractor]'s zip-slip path validation and never extracts the full archive to disk.
 */
object EpubBookReader {

    const val VIRTUAL_HOST = "epub.openfile.local"
    private const val MAX_ENTRIES = 5_000
    private const val MAX_XML_BYTES = 2 * 1024 * 1024 // 2 MB
    private const val MAX_ASSET_BYTES = 8 * 1024 * 1024 // 8 MB

    private val RTL_LANG_PREFIXES = setOf("ar", "fa", "ur", "he", "iw", "ps", "yi", "sd", "ckb", "dv")

    /** Pure JVM: detects RTL language codes such as `ar`, `ar-SA`, `he`, `fa`, `ur`. */
    fun isRtlLanguage(language: String?): Boolean {
        if (language.isNullOrBlank()) return false
        val primary = language.trim().lowercase().substringBefore('-').substringBefore('_')
        return primary in RTL_LANG_PREFIXES
    }

    /** Pure JVM: detects Arabic/Hebrew RTL script predominance inside chapter HTML/XHTML text. */
    fun isRtlLanguageOrContent(language: String?, html: String): Boolean {
        if (isRtlLanguage(language)) return true
        val plain = html
            .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""<[^>]+>"""), " ")
        var rtlCount = 0
        var ltrCount = 0
        for (ch in plain) {
            val code = ch.code
            when {
                code in 0x0590..0x08FF || code in 0xFB1D..0xFDFF || code in 0xFE70..0xFEFF -> rtlCount++
                ch in 'A'..'Z' || ch in 'a'..'z' -> ltrCount++
            }
            if (rtlCount + ltrCount >= 200) break
        }
        return rtlCount >= 6 && rtlCount * 3 >= ltrCount
    }

    /** Pure JVM: parses OPF XML into ordered spine chapters and metadata. */
    fun parseOpfBook(
        opfXml: String,
        opfZipPath: String,
        fallbackTitle: String,
        tocTitlesByPath: Map<String, String> = emptyMap()
    ): EpubBookMetadata {
        val opfDir = opfZipPath.substringBeforeLast('/', "")
        val title = extractTagText(opfXml, "dc:title")
            ?: extractTagText(opfXml, "title")
            ?: fallbackTitle.substringBeforeLast('.')
        val author = extractTagText(opfXml, "dc:creator")
            ?: extractTagText(opfXml, "creator")
            ?: ""
        val language = extractTagText(opfXml, "dc:language")
            ?: extractTagText(opfXml, "language")
            ?: ""

        data class ManifestEntry(val id: String, val href: String, val mediaType: String)
        val manifest = LinkedHashMap<String, ManifestEntry>()
        val itemRegex = Regex("""<[^>]*\bitem\b[^>]*>""", RegexOption.IGNORE_CASE)
        for (match in itemRegex.findAll(opfXml)) {
            val tag = match.value
            val id = extractXmlAttr(tag, "id") ?: continue
            val href = extractXmlAttr(tag, "href") ?: continue
            val mediaType = extractXmlAttr(tag, "media-type").orEmpty().lowercase()
            manifest[id] = ManifestEntry(id = id, href = href, mediaType = mediaType)
        }

        val chapters = mutableListOf<EpubChapter>()
        val itemRefRegex = Regex("""<[^>]*\bitemref\b[^>]*>""", RegexOption.IGNORE_CASE)
        for (match in itemRefRegex.findAll(opfXml)) {
            val idref = extractXmlAttr(match.value, "idref") ?: continue
            val linear = extractXmlAttr(match.value, "linear")
            if (linear.equals("no", ignoreCase = true)) continue
            val entry = manifest[idref] ?: continue
            val zipPath = EpubCoverExtractor.resolveRelativeZipPath(opfDir, entry.href) ?: continue
            val chapTitle = tocTitlesByPath[zipPath]
                ?: tocTitlesByPath[zipPath.substringAfterLast('/')]
                ?: "Chapter ${chapters.size + 1}"
            chapters += EpubChapter(
                index = chapters.size,
                id = idref,
                title = chapTitle,
                zipPath = zipPath,
                mediaType = entry.mediaType.ifBlank { "application/xhtml+xml" }
            )
        }

        return EpubBookMetadata(
            title = title.trim().ifBlank { fallbackTitle.substringBeforeLast('.') },
            author = author.trim(),
            language = language.trim(),
            chapters = chapters
        )
    }

    /** Pure JVM: finds TOC nav/ncx path declared in OPF manifest. */
    fun findTocZipPath(opfXml: String, opfZipPath: String): Pair<String, Boolean>? {
        val opfDir = opfZipPath.substringBeforeLast('/', "")
        val itemRegex = Regex("""<[^>]*\bitem\b[^>]*>""", RegexOption.IGNORE_CASE)
        var ncxPath: String? = null
        for (match in itemRegex.findAll(opfXml)) {
            val tag = match.value
            val href = extractXmlAttr(tag, "href") ?: continue
            val props = extractXmlAttr(tag, "properties").orEmpty().lowercase()
            val mediaType = extractXmlAttr(tag, "media-type").orEmpty().lowercase()
            if (props.split(Regex("\\s+")).contains("nav")) {
                EpubCoverExtractor.resolveRelativeZipPath(opfDir, href)?.let { return it to true }
            }
            if (ncxPath == null && (mediaType == "application/x-dtbncx+xml" || href.endsWith(".ncx", ignoreCase = true))) {
                ncxPath = EpubCoverExtractor.resolveRelativeZipPath(opfDir, href)
            }
        }
        return ncxPath?.let { it to false }
    }

    /** Pure JVM: parses EPUB 3 nav XHTML or EPUB 2 NCX into `zipPath -> label`. */
    fun parseTocTitles(tocXml: String, tocZipPath: String, isNavXhtml: Boolean): Map<String, String> {
        val tocDir = tocZipPath.substringBeforeLast('/', "")
        val out = LinkedHashMap<String, String>()
        if (isNavXhtml) {
            val linkRegex = Regex("""<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
            for (m in linkRegex.findAll(tocXml)) {
                val zipPath = EpubCoverExtractor.resolveRelativeZipPath(tocDir, m.groupValues[1]) ?: continue
                val label = m.groupValues[2].replace(Regex("""<[^>]+>"""), " ").replace(Regex("""\s+"""), " ").trim()
                if (label.isNotEmpty() && zipPath !in out) {
                    out[zipPath] = decodeBasicEntities(label)
                }
            }
        } else {
            val navPointRegex = Regex("""<navPoint\b[\s\S]*?</navPoint>""", RegexOption.IGNORE_CASE)
            val labelRegex = Regex("""<text[^>]*>([\s\S]*?)</text>""", RegexOption.IGNORE_CASE)
            val contentRegex = Regex("""<content\b[^>]*\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            for (m in navPointRegex.findAll(tocXml)) {
                val block = m.value
                val rawSrc = contentRegex.find(block)?.groupValues?.getOrNull(1) ?: continue
                val zipPath = EpubCoverExtractor.resolveRelativeZipPath(tocDir, rawSrc) ?: continue
                val label = labelRegex.find(block)?.groupValues?.getOrNull(1)
                    ?.replace(Regex("""\s+"""), " ")
                    ?.trim()
                    .orEmpty()
                if (label.isNotEmpty() && zipPath !in out) {
                    out[zipPath] = decodeBasicEntities(label)
                }
            }
        }
        return out
    }

    /**
     * Pure JVM: wraps/styles raw chapter XHTML for sandboxed WebView rendering with
     * OpenFile theme colors, font scaling, responsive images, and automatic RTL direction.
     */
    fun prepareChapterHtml(
        rawHtml: String,
        chapterZipPath: String,
        theme: EpubReaderTheme,
        fontSizeSp: Int,
        bookLanguage: String
    ): String {
        val safeFont = fontSizeSp.coerceIn(13, 28)
        val isRtl = isRtlLanguageOrContent(bookLanguage, rawHtml)
        val dirAttr = if (isRtl) "rtl" else "ltr"
        val chapterDir = chapterZipPath.substringBeforeLast('/', "")
        val baseHref = if (chapterDir.isBlank()) {
            "https://$VIRTUAL_HOST/"
        } else {
            "https://$VIRTUAL_HOST/$chapterDir/"
        }
        val bodyContent = Regex("""<body\b[^>]*>([\s\S]*?)</body>""", RegexOption.IGNORE_CASE)
            .find(rawHtml)?.groupValues?.getOrNull(1) ?: rawHtml
        // Strip embedded scripts defensively even though JS is disabled in WebView.
        val cleanBody = bodyContent
            .replace(Regex("""<script\b[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")

        return """
            <!DOCTYPE html>
            <html dir="$dirAttr">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <base href="$baseHref" />
              <style>
                html, body {
                  background-color: ${theme.bgHex};
                  color: ${theme.fgHex};
                  font-size: ${safeFont}px;
                  line-height: 1.65;
                  font-family: Georgia, "Noto Serif", serif;
                  margin: 0;
                  padding: 18px 20px 88px 20px;
                  word-wrap: break-word;
                  overflow-wrap: break-word;
                  direction: $dirAttr;
                }
                h1, h2, h3, h4, h5, h6 {
                  line-height: 1.3;
                  margin-top: 1.1em;
                  margin-bottom: 0.5em;
                  color: ${theme.fgHex};
                }
                p { margin: 0.7em 0; text-align: ${if (isRtl) "right" else "start"}; }
                a { color: ${theme.linkHex}; text-decoration: none; }
                img, svg { max-width: 100% !important; height: auto !important; display: block; margin: 12px auto; }
                blockquote {
                  margin: 1em 0;
                  padding: 0 14px;
                  border-${if (isRtl) "right" else "left"}: 3px solid ${theme.mutedHex};
                  color: ${theme.mutedHex};
                }
                pre, code {
                  font-family: monospace;
                  font-size: 0.9em;
                  white-space: pre-wrap;
                }
              </style>
            </head>
            <body>
              $cleanBody
            </body>
            </html>
        """.trimIndent()
    }

    /** Parses the full EPUB metadata + spine from a local file (pure JVM). */
    fun loadBookFromFile(epubFile: File, fallbackTitle: String = epubFile.name): EpubBookMetadata? {
        if (!epubFile.exists() || !epubFile.isFile) return null
        return runCatching {
            ZipFile(epubFile).use { zip ->
                val containerXml = zip.getEntry("META-INF/container.xml")?.let { entry ->
                    zip.getInputStream(entry).use { readBounded(it, MAX_XML_BYTES)?.toString(Charsets.UTF_8) }
                } ?: return@use null
                val opfPath = EpubCoverExtractor.parseContainerOpfPath(containerXml) ?: return@use null
                val opfXml = zip.getEntry(opfPath)?.let { entry ->
                    zip.getInputStream(entry).use { readBounded(it, MAX_XML_BYTES)?.toString(Charsets.UTF_8) }
                } ?: return@use null

                val tocPair = findTocZipPath(opfXml, opfPath)
                val tocTitles = if (tocPair != null) {
                    val (tocPath, isNav) = tocPair
                    zip.getEntry(tocPath)?.let { entry ->
                        zip.getInputStream(entry).use { readBounded(it, MAX_XML_BYTES)?.toString(Charsets.UTF_8) }
                    }?.let { parseTocTitles(it, tocPath, isNav) }.orEmpty()
                } else emptyMap()

                parseOpfBook(opfXml, opfPath, fallbackTitle, tocTitles)
            }
        }.getOrNull()
    }

    fun loadBook(context: Context, file: FileReference): EpubBookMetadata? {
        val localPath = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: if (file.providerType == ProviderType.LOCAL && !file.uriOrPath.startsWith("content://")) {
                file.uriOrPath
            } else null
        if (!localPath.isNullOrBlank()) {
            return loadBookFromFile(File(localPath), file.displayName)
        }
        if (file.uriOrPath.startsWith("content://")) {
            val uri = Uri.parse(file.uriOrPath)
            val containerXml = readZipEntryFromUri(context, uri, "META-INF/container.xml", MAX_XML_BYTES)
                ?.toString(Charsets.UTF_8) ?: return null
            val opfPath = EpubCoverExtractor.parseContainerOpfPath(containerXml) ?: return null
            val opfXml = readZipEntryFromUri(context, uri, opfPath, MAX_XML_BYTES)
                ?.toString(Charsets.UTF_8) ?: return null
            val tocPair = findTocZipPath(opfXml, opfPath)
            val tocTitles = if (tocPair != null) {
                val (tocPath, isNav) = tocPair
                readZipEntryFromUri(context, uri, tocPath, MAX_XML_BYTES)
                    ?.toString(Charsets.UTF_8)
                    ?.let { parseTocTitles(it, tocPath, isNav) }
                    .orEmpty()
            } else emptyMap()
            return parseOpfBook(opfXml, opfPath, file.displayName, tocTitles)
        }
        return null
    }

    fun readEntryBytes(context: Context, file: FileReference, rawZipPath: String): ByteArray? {
        val safePath = EpubCoverExtractor.sanitizeZipEntryPath(rawZipPath) ?: return null
        val localPath = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: if (file.providerType == ProviderType.LOCAL && !file.uriOrPath.startsWith("content://")) {
                file.uriOrPath
            } else null
        if (!localPath.isNullOrBlank()) {
            return runCatching {
                ZipFile(File(localPath)).use { zip ->
                    val entry = zip.getEntry(safePath) ?: return@use null
                    zip.getInputStream(entry).use { readBounded(it, MAX_ASSET_BYTES) }
                }
            }.getOrNull()
        }
        if (file.uriOrPath.startsWith("content://")) {
            return readZipEntryFromUri(context, Uri.parse(file.uriOrPath), safePath, MAX_ASSET_BYTES)
        }
        return null
    }

    fun guessAssetMimeType(zipPath: String): String = when (zipPath.substringAfterLast('.', "").lowercase()) {
        "xhtml", "html", "htm" -> "application/xhtml+xml"
        "css" -> "text/css"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "woff2" -> "font/woff2"
        "woff" -> "font/woff"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        else -> "application/octet-stream"
    }

    private fun readZipEntryFromUri(context: Context, uri: Uri, targetPath: String, maxBytes: Int): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var count = 0
                    while (count < MAX_ENTRIES) {
                        val entry = zis.nextEntry ?: break
                        count++
                        if (!entry.isDirectory && EpubCoverExtractor.sanitizeZipEntryPath(entry.name) == targetPath) {
                            return@use readBounded(zis, maxBytes)
                        }
                        zis.closeEntry()
                    }
                    null
                }
            }
        }.getOrNull()
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun extractTagText(xml: String, tagName: String): String? {
        val regex = Regex("""<$tagName\b[^>]*>([\s\S]*?)</$tagName>""", RegexOption.IGNORE_CASE)
        val raw = regex.find(xml)?.groupValues?.getOrNull(1) ?: return null
        val cleaned = raw.replace(Regex("""<[^>]+>"""), " ").replace(Regex("""\s+"""), " ").trim()
        return cleaned.takeIf { it.isNotEmpty() }?.let { decodeBasicEntities(it) }
    }

    private fun extractXmlAttr(tag: String, attrName: String): String? {
        val regex = Regex("""\b$attrName\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
        val match = regex.find(tag) ?: return null
        return match.groupValues[1].ifEmpty { match.groupValues[2] }.trim()
    }

    private fun decodeBasicEntities(text: String): String = text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
}
