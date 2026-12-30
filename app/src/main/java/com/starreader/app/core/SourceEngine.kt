package com.starreader.app.core

import com.starreader.app.data.Store
import com.starreader.app.model.BookSource
import com.starreader.app.model.Chapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URL
import java.util.concurrent.TimeUnit

data class SearchResult(
    val title: String,
    val author: String = "",
    val url: String,
    val coverUrl: String = "",
    val sourceName: String = "",
)

private val client = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

private val parser = Json { ignoreUnknownKeys = true }

object SourceEngine {

    suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android) StarReader/2.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body ?: throw IllegalStateException("Empty body")
            val bytes = body.bytes()
            val charset = body.contentType()?.charset() ?: Charsets.UTF_8
            String(bytes, charset)
        }
    }

    suspend fun importText(text: String): List<BookSource> = withContext(Dispatchers.Default) {
        val trimmed = text.trim()
        if (trimmed.startsWith("[")) {
            val array = runCatching { parser.parseToJsonElement(trimmed) as? JsonArray }.getOrNull()
            if (array != null) return@withContext array.mapNotNull { parseLegacySource(it) }
        }
        trimmed.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("{") }
            .mapNotNull { runCatching { parseLegacySource(parser.parseToJsonElement(it)) }.getOrNull() }
            .toList()
    }

    suspend fun fetchSubscription(url: String): List<BookSource> =
        withContext(Dispatchers.IO) {
            val text = fetch(url)
            val fromJson = importText(text)
            if (fromJson.isNotEmpty()) {
                fromJson.map { it.copy(url = if (it.url.isBlank()) url else it.url) }
            } else {
                val collected = mutableListOf<BookSource>()
                text.lineSequence()
                    .map { it.trim() }
                    .filter { it.startsWith("http://") || it.startsWith("https://") }
                    .distinct()
                    .take(20)
                    .forEach { link ->
                        collected.addAll(runCatching { fetchSubscription(link) }.getOrDefault(emptyList()))
                    }
                collected
            }
        }

    suspend fun search(source: BookSource, keyword: String): List<SearchResult> =
        withContext(Dispatchers.IO) {
            val template = source.searchUrl.ifBlank { source.discoverUrl }
            if (template.isBlank()) return@withContext emptyList()
            val url = template.replace("{{key}}", keyword).replace("{{keyword}}", keyword)
            val doc = Jsoup.parse(fetch(url), url)
            val rows = selectElements(doc, source.bookListSelector)
            rows.mapNotNull { row ->
                val title = selectText(row, source.nameSelector)
                val link = selectAttr(row, source.urlSelector)
                if (title.isBlank() || link.isBlank()) return@mapNotNull null
                SearchResult(
                    title = title,
                    author = selectText(row, source.authorSelector),
                    url = resolve(url, link),
                    coverUrl = selectAttr(row, "img[src]", "src"),
                    sourceName = source.name,
                )
            }
        }

    suspend fun discover(source: BookSource): List<SearchResult> =
        search(source, "")

    suspend fun chapters(source: BookSource, bookUrl: String): List<Chapter> =
        withContext(Dispatchers.IO) {
            if (source.chapterListSelector.isBlank()) return@withContext emptyList()
            val doc = Jsoup.parse(fetch(bookUrl), bookUrl)
            selectElements(doc, source.chapterListSelector).mapIndexedNotNull { index, row ->
                val title = selectText(row, source.chapterNameSelector).ifBlank { "Chapter ${index + 1}" }
                val link = selectAttr(row, source.chapterUrlSelector)
                if (link.isBlank()) null else Chapter(title, resolve(bookUrl, link), index)
            }
        }

    suspend fun chapterContent(source: BookSource, chapterUrl: String): String =
        withContext(Dispatchers.IO) {
            val doc = Jsoup.parse(fetch(chapterUrl), chapterUrl)
            val selector = source.contentSelector.ifBlank { "body" }
            val raw = selectText(doc, selector)
            TextCleaner.clean(raw, Store.state.rules)
        }

    private fun parseLegacySource(element: JsonElement): BookSource? {
        val obj = element as? JsonObject ?: return null
        fun str(key: String): String = (obj[key] as? JsonPrimitive)?.content?.trim().orEmpty()
        fun nested(parent: String, key: String): String =
            (obj[parent] as? JsonObject)?.get(key)?.let { (it as? JsonPrimitive)?.content }?.trim().orEmpty()

        val url = str("bookSourceUrl").ifBlank { str("url") }
        if (url.isBlank()) return null
        return BookSource(
            url = url,
            name = str("bookSourceName").ifBlank { str("name") }.ifBlank { url },
            enabled = (obj["enabled"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true,
            searchUrl = str("searchUrl"),
            discoverUrl = str("discoverUrl"),
            bookListSelector = nested("ruleSearch", "bookList").ifBlank { str("bookListSelector") },
            nameSelector = nested("ruleSearch", "name").ifBlank { str("nameSelector") },
            authorSelector = nested("ruleSearch", "author").ifBlank { str("authorSelector") },
            urlSelector = nested("ruleSearch", "bookUrl").ifBlank { str("urlSelector") },
            chapterListSelector = nested("ruleToc", "chapterList").ifBlank { str("chapterListSelector") },
            chapterNameSelector = nested("ruleToc", "chapterName").ifBlank { str("chapterNameSelector") },
            chapterUrlSelector = nested("ruleToc", "chapterUrl").ifBlank { str("chapterUrlSelector") },
            contentSelector = nested("ruleContent", "content").ifBlank { str("contentSelector") },
        )
    }

    private fun firstRule(selector: String): String =
        selector.split("||").map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()

    private fun cleanSelector(raw: String): Pair<String, String> {
        val rule = firstRule(raw)
        if (rule.startsWith("$") || rule.startsWith("/")) return "" to ""
        val parts = rule.split("@", limit = 2)
        return parts[0].trim() to parts.getOrNull(1)?.trim().orEmpty()
    }

    private fun selectElements(doc: Document, selector: String): List<Element> {
        val (css, _) = cleanSelector(selector)
        return if (css.isBlank()) emptyList() else runCatching { doc.select(css) }.getOrDefault(emptyList())
    }

    private fun selectText(scope: Element, selector: String): String {
        val (css, attr) = cleanSelector(selector)
        if (css.isBlank()) return ""
        return runCatching {
            scope.select(css).first()?.let { el -> if (attr.isBlank()) el.text() else el.attr(attr) }.orEmpty()
        }.getOrDefault("")
    }

    private fun selectAttr(scope: Element, selector: String, defaultAttr: String = "href"): String {
        val (css, attr) = cleanSelector(selector)
        if (css.isBlank()) return ""
        return runCatching {
            scope.select(css).first()?.attr(attr.ifBlank { defaultAttr }).orEmpty()
        }.getOrDefault("")
    }

    private fun resolve(base: String, link: String): String =
        runCatching { URL(base).toURI().resolve(link).toString() }.getOrDefault(link)
}
