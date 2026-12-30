package com.starreader.app.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.starreader.app.data.Store
import com.starreader.app.model.Book
import com.starreader.app.model.BookType
import com.starreader.app.model.Chapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.util.UUID
import java.util.zip.ZipInputStream

private val chapterHeading = Regex(
    """^\s*(?:第\s*[0-9〇零一二三四五六七八九十百千万]+\s*[章节回卷集部篇話话장](?:.*)|Chapter\s+\d+.*|CHAPTER\s+\d+.*|\d+\.\s+\S+|卷\s*[0-9〇零一二三四五六七八九十]+.*)$""",
    RegexOption.MULTILINE,
)

object BookParser {

    fun displayName(context: Context, uri: Uri): String {
        var name = uri.lastPathSegment ?: "Book"
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) name = cursor.getString(idx)
            }
        }
        return name
    }

    suspend fun importUri(context: Context, uri: Uri, displayName: String): Book? =
        withContext(Dispatchers.IO) {
            val lower = displayName.lowercase()
            val bytes = readBytes(context, uri) ?: return@withContext null
            val id = UUID.randomUUID().toString()
            val bookDir = File(Store.filesDir(), "books/$id")
            bookDir.mkdirs()

            when {
                lower.endsWith(".epub") -> parseEpub(bytes, id, displayName, bookDir)
                isImageName(lower) -> Book(
                    id = id,
                    title = displayName.substringBeforeLast('.'),
                    type = BookType.MANGA,
                    chapters = listOf(Chapter("Manga", uri.toString(), 0)),
                    addedAt = System.currentTimeMillis(),
                )
                else -> parseTxt(bytes, id, displayName, bookDir)
            }.takeIf { it.chapters.isNotEmpty() }
        }

    suspend fun importMangaPages(
        context: Context,
        uris: List<Uri>,
        title: String,
    ): Book = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        Book(
            id = id,
            title = title,
            type = BookType.MANGA,
            chapters = uris.mapIndexed { index, uri ->
                Chapter("Page ${index + 1}", uri.toString(), index)
            },
            addedAt = System.currentTimeMillis(),
        )
    }

    fun chapterText(book: Book, index: Int): String {
        val chapter = book.chapters.getOrNull(index) ?: return ""
        val path = chapter.url.removePrefix("file://")
        val file = File(path)
        if (!file.exists()) return ""
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        return TextCleaner.clean(raw, Store.state.rules)
    }

    private fun isImageName(name: String): Boolean =
        listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp").any { name.endsWith(it) }

    private fun readBytes(context: Context, uri: Uri): ByteArray? =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        }.getOrNull()

    private fun decodeTxt(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        val bad = utf8.count { it == '\uFFFD' }
        if (bad > utf8.length / 200) {
            return runCatching { String(bytes, Charset.forName("GB18030")) }.getOrDefault(utf8)
        }
        return utf8
    }

    private fun parseTxt(
        bytes: ByteArray,
        id: String,
        displayName: String,
        bookDir: File,
    ): Book {
        val text = decodeTxt(bytes)
        val matches = chapterHeading.findAll(text).toList()
        val chapters = mutableListOf<Chapter>()
        if (matches.isEmpty()) {
            val file = File(bookDir, "0.txt")
            file.writeText(text, Charsets.UTF_8)
            chapters.add(Chapter(displayName.substringBeforeLast('.'), file.absolutePath, 0))
        } else {
            val startOffsets = matches.map { it.range.first }
            for (i in startOffsets.indices) {
                val from = startOffsets[i]
                val to = startOffsets.getOrNull(i + 1) ?: text.length
                val title = matches[i].value.trim().ifEmpty { "Chapter ${i + 1}" }
                val file = File(bookDir, "$i.txt")
                file.writeText(text.substring(from, to), Charsets.UTF_8)
                chapters.add(Chapter(title, file.absolutePath, i))
            }
        }
        return Book(
            id = id,
            title = displayName.substringBeforeLast('.'),
            type = BookType.TEXT,
            chapters = chapters,
            addedAt = System.currentTimeMillis(),
        )
    }

    private fun parseEpub(
        bytes: ByteArray,
        id: String,
        displayName: String,
        bookDir: File,
    ): Book {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes()
                }
                entry = zip.nextEntry
            }
        }
        val container = entries["META-INF/container.xml"]?.toString(Charsets.UTF_8).orEmpty()
        val opfPath = Regex("full-path=\"([^\"]+)\"").find(container)?.groupValues?.get(1)
            ?: entries.keys.firstOrNull { it.endsWith(".opf") }
        val baseDir = opfPath?.substringBeforeLast('/')?.let { if (it == opfPath) "" else "$it/" }.orEmpty()

        val orderedHrefs = mutableListOf<String>()
        if (opfPath != null) {
            val opf = entries[opfPath]?.toString(Charsets.UTF_8).orEmpty()
            val manifest = Regex("<item\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(opf)
                .associate { tag ->
                    val idAttr = Regex("\\bid=\"([^\"]+)\"").find(tag.value)?.groupValues?.get(1).orEmpty()
                    val hrefAttr = Regex("\\bhref=\"([^\"]+)\"").find(tag.value)?.groupValues?.get(1).orEmpty()
                    idAttr to hrefAttr
                }
            val spine = Regex("<itemref\\b[^>]*\\bidref=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                .findAll(opf).map { it.groupValues[1] }
            orderedHrefs.addAll(spine.mapNotNull { manifest[it] })
        }
        if (orderedHrefs.isEmpty()) {
            orderedHrefs.addAll(entries.keys.filter {
                it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true)
            }.sorted())
        }

        val chapters = mutableListOf<Chapter>()
        orderedHrefs.forEachIndexed { index, href ->
            val path = normalizePath(baseDir + href)
            val html = entries[path]?.toString(Charsets.UTF_8) ?: return@forEachIndexed
            val doc = Jsoup.parse(html)
            val blocks = doc.select("h1, h2, h3, p, li")
            val body = if (blocks.isNotEmpty()) {
                blocks.joinToString("\n") { it.text() }
            } else {
                doc.body().text()
            }
            if (body.isBlank()) return@forEachIndexed
            val title = doc.selectFirst("h1, h2, h3, title")?.text()?.takeIf { it.isNotBlank() }
                ?: "Chapter ${index + 1}"
            val file = File(bookDir, "$index.txt")
            file.writeText("$title\n\n$body", Charsets.UTF_8)
            chapters.add(Chapter(title, file.absolutePath, index))
        }
        return Book(
            id = id,
            title = displayName.substringBeforeLast('.'),
            type = BookType.EPUB,
            chapters = chapters,
            addedAt = System.currentTimeMillis(),
        )
    }

    private fun normalizePath(path: String): String {
        val parts = ArrayDeque<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> parts.removeLastOrNull()
                else -> parts.addLast(segment)
            }
        }
        return parts.joinToString("/")
    }
}
