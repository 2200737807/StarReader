package com.starreader.app.core

import com.starreader.app.data.Store
import com.starreader.app.model.BookSource
import com.starreader.app.model.Chapter
import com.starreader.app.model.ExploreCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

data class SearchResult(
    val title: String,
    val author: String = "",
    val url: String,
    val coverUrl: String = "",
    val sourceName: String = "",
    val sourceUrl: String = "",
)

private data class RequestSpec(
    val url: String,
    val method: String = "GET",
    val body: String = "",
    val charset: String = "",
)

private val client = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

private val parser = Json { ignoreUnknownKeys = true }

object SourceEngine {

    suspend fun fetch(url: String): String = fetch(RequestSpec(url))

    private suspend fun fetch(spec: RequestSpec): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(spec.url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36",
            )
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        if (spec.method == "POST") {
            val contentType = "application/x-www-form-urlencoded; charset=${spec.charset.ifBlank { "utf-8" }}".toMediaType()
            builder.post(spec.body.toRequestBody(contentType))
        } else {
            builder.get()
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body ?: throw IllegalStateException("Empty body")
            val bytes = body.bytes()
            val declared = body.contentType()?.charset()
            val fallback = spec.charset.takeIf { it.isNotBlank() }
                ?.let { runCatching { Charset.forName(it) }.getOrNull() }
            String(bytes, declared ?: fallback ?: detectCharset(bytes))
        }
    }

    private fun detectCharset(bytes: ByteArray): Charset {
        val head = String(bytes, 0, minOf(bytes.size, 2048), Charsets.ISO_8859_1)
        val match = Regex("charset\\s*=\\s*[\"']?([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE).find(head)
        val name = match?.groupValues?.get(1)?.lowercase()
        val charset = when (name) {
            "gbk", "gb2312", "gb18030" -> "GB18030"
            "big5" -> "Big5"
            else -> "UTF-8"
        }
        return runCatching { Charset.forName(charset) }.getOrDefault(Charsets.UTF_8)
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

    /** 解析书源 exploreUrl，得到发现页分类列表。支持 分类名::地址 每行一条、&& 分隔多地址与 JSON 数组。 */
    fun exploreCategories(source: BookSource): List<ExploreCategory> {
        val raw = source.exploreUrl.trim()
        if (raw.isBlank()) return emptyList()
        val result = mutableListOf<ExploreCategory>()

        if (raw.startsWith("[")) {
            val array = runCatching { parser.parseToJsonElement(raw) as? JsonArray }.getOrNull()
            if (array != null) {
                for (item in array) {
                    val obj = item as? JsonObject ?: continue
                    val name = ((obj["title"] ?: obj["name"]) as? JsonPrimitive)?.content?.trim().orEmpty()
                    val link = ((obj["url"] ?: obj["link"]) as? JsonPrimitive)?.content?.trim().orEmpty()
                    if (link.isNotBlank()) {
                        result.add(ExploreCategory(name.ifBlank { "分类" }, resolve(source.url, link)))
                    }
                }
                if (result.isNotEmpty()) return result.distinctBy { it.name to it.url }
            }
        }

        for (line in raw.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotBlank() }) {
            val sep = line.indexOf("::")
            if (sep > 0) {
                val name = line.substring(0, sep).trim()
                val chunks = line.substring(sep + 2).split("&&").map { it.trim() }.filter { it.isNotBlank() }
                // 同一分类多个地址时逐条加入；若 && 后仍是 "名称::地址" 则视为独立分类
                if (chunks.any { it.contains("::") }) {
                    for (chunk in chunks) {
                        val inner = chunk.indexOf("::")
                        if (inner > 0) {
                            val n = chunk.substring(0, inner).trim()
                            val link = chunk.substring(inner + 2).trim()
                            if (link.isNotBlank()) result.add(ExploreCategory(n, resolve(source.url, link)))
                        }
                    }
                } else {
                    chunks.forEachIndexed { index, link ->
                        result.add(
                            ExploreCategory(
                                if (index == 0) name else "$name·${index + 1}",
                                resolve(source.url, link),
                            ),
                        )
                    }
                }
            } else if (line.startsWith("http://") || line.startsWith("https://")) {
                result.add(ExploreCategory(line, resolve(source.url, line)))
            }
        }
        return result.distinctBy { it.name to it.url }
    }

    suspend fun search(source: BookSource, keyword: String): List<SearchResult> =
        withContext(Dispatchers.IO) {
            val template = source.searchUrl.ifBlank { source.discoverUrl }
            if (template.isBlank()) return@withContext emptyList()
            val spec = splitSpec(template)
            val encoded = runCatching { URLEncoder.encode(keyword, "UTF-8") }.getOrDefault(keyword)
            fun fill(value: String): String = value
                .replace("{{key}}", encoded)
                .replace("{{keyword}}", encoded)
                .replace("{{searchKey}}", encoded)
                .replace("{{page}}", "1")
            val url = fill(spec.url)
            val body = fill(spec.body)
            val html = fetch(RequestSpec(url, spec.method, body, spec.charset))
            parseList(html, url, source, explore = false)
        }

    suspend fun explore(source: BookSource, category: ExploreCategory, page: Int = 1): List<SearchResult> =
        withContext(Dispatchers.IO) {
            val url = category.url
                .replace("{{page}}", page.toString())
                .replace("{{key}}", "")
                .replace("{{keyword}}", "")
            val html = fetch(url)
            parseList(html, url, source, explore = true)
        }

    suspend fun test(source: BookSource): String = withContext(Dispatchers.IO) {
        val html = fetch(source.url)
        val doc = Jsoup.parse(html, source.url)
        val title = doc.title().trim().take(48)
        if (title.isBlank()) "HTTP 200" else "HTTP 200 · $title"
    }

    suspend fun chapters(source: BookSource, bookUrl: String): List<Chapter> =
        withContext(Dispatchers.IO) {
            if (source.chapterListSelector.isBlank()) return@withContext emptyList()
            val doc = Jsoup.parse(fetch(bookUrl), bookUrl)
            val rows = selectElements(doc, source.chapterListSelector)
            rows.mapIndexedNotNull { index, row ->
                val title = selectText(row, source.chapterNameSelector)
                    .ifBlank { row.text().trim() }
                    .ifBlank { "Chapter ${index + 1}" }
                val link = selectLink(row, source.chapterUrlSelector)
                if (link.isBlank()) null else Chapter(title, resolve(bookUrl, link), index)
            }.distinctBy { it.url }
        }

    suspend fun chapterContent(source: BookSource, chapterUrl: String): String =
        withContext(Dispatchers.IO) {
            val doc = Jsoup.parse(fetch(chapterUrl), chapterUrl)
            val selector = source.contentSelector.ifBlank { "body" }
            val raw = selectText(doc.body(), selector)
            TextCleaner.clean(raw, Store.state.rules)
        }

    private fun parseList(
        html: String,
        baseUrl: String,
        source: BookSource,
        explore: Boolean,
    ): List<SearchResult> {
        val doc = Jsoup.parse(html, baseUrl)
        val listRule = if (explore) source.exploreBookListSelector.ifBlank { source.bookListSelector } else source.bookListSelector
        val nameRule = if (explore) source.exploreNameSelector.ifBlank { source.nameSelector } else source.nameSelector
        val authorRule = if (explore) source.exploreAuthorSelector.ifBlank { source.authorSelector } else source.authorSelector
        val urlRule = if (explore) source.exploreUrlSelector.ifBlank { source.urlSelector } else source.urlSelector

        val rows = selectElements(doc, listRule).ifEmpty {
            if (listRule.isBlank()) doc.select("a[href]") else emptyList()
        }
        val results = mutableListOf<SearchResult>()
        for (row in rows) {
            val title = selectText(row, nameRule)
                .ifBlank { if (row.tagName() == "a") row.text().trim() else "" }
            if (title.isBlank()) continue
            val link = selectLink(row, urlRule)
            if (link.isBlank()) continue
            val absolute = resolve(baseUrl, link)
            if (!absolute.startsWith("http")) continue
            val cover = selectAttr(row, source.coverSelector, "src")
                .ifBlank { selectAttr(row, "img[src]", "src") }
            results.add(
                SearchResult(
                    title = title,
                    author = selectText(row, authorRule),
                    url = absolute,
                    coverUrl = if (cover.isBlank()) "" else resolve(baseUrl, cover),
                    sourceName = source.name,
                    sourceUrl = source.url,
                ),
            )
        }
        return results.distinctBy { it.url }.take(100)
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
            group = str("bookSourceGroup").ifBlank { str("group") },
            searchUrl = str("searchUrl"),
            discoverUrl = str("discoverUrl"),
            exploreUrl = str("exploreUrl"),
            bookListSelector = nested("ruleSearch", "bookList").ifBlank { str("bookListSelector") },
            nameSelector = nested("ruleSearch", "name").ifBlank { str("nameSelector") },
            authorSelector = nested("ruleSearch", "author").ifBlank { str("authorSelector") },
            coverSelector = nested("ruleSearch", "coverUrl").ifBlank { str("coverSelector") },
            urlSelector = nested("ruleSearch", "bookUrl").ifBlank { str("urlSelector") },
            exploreBookListSelector = nested("ruleExplore", "bookList"),
            exploreNameSelector = nested("ruleExplore", "name"),
            exploreAuthorSelector = nested("ruleExplore", "author"),
            exploreUrlSelector = nested("ruleExplore", "bookUrl"),
            chapterListSelector = nested("ruleToc", "chapterList").ifBlank { str("chapterListSelector") },
            chapterNameSelector = nested("ruleToc", "chapterName").ifBlank { str("chapterNameSelector") },
            chapterUrlSelector = nested("ruleToc", "chapterUrl").ifBlank { str("chapterUrlSelector") },
            contentSelector = nested("ruleContent", "content").ifBlank { str("contentSelector") },
        )
    }

    private fun splitSpec(raw: String): RequestSpec {
        val trimmed = raw.trim()
        val index = trimmed.lastIndexOf(",{")
        if (index <= 0 || !trimmed.endsWith("}")) return RequestSpec(trimmed)
        val url = trimmed.substring(0, index).trim()
        val options = trimmed.substring(index + 1)
        return runCatching {
            val obj = parser.parseToJsonElement(options) as JsonObject
            fun str(key: String) = (obj[key] as? JsonPrimitive)?.content.orEmpty()
            RequestSpec(
                url = url,
                method = str("method").ifBlank { "GET" }.uppercase(),
                body = str("body"),
                charset = str("charset"),
            )
        }.getOrDefault(RequestSpec(url))
    }

    /** 将 Legado 选择器语法转换为 CSS 候选列表：返回 (css, 提取属性) 的列表，css 为空表示节点自身。 */
    private fun parseRule(raw: String): List<Pair<String, String>> {
        if (raw.isBlank()) return emptyList()
        val result = mutableListOf<Pair<String, String>>()
        for (alternative in raw.split("||")) {
            val trimmed = alternative.trim()
            if (trimmed.isBlank()) continue
            if (trimmed.startsWith("$") || trimmed.startsWith("/") ||
                trimmed.startsWith("@json:") || trimmed.startsWith("@js:") || trimmed.startsWith("<js>")
            ) continue
            val parts = trimmed.split("@").map { it.trim() }.filter { it.isNotBlank() }
            if (parts.isEmpty()) continue
            if (parts.size == 1 && parts[0] == "text") {
                result.add("" to "text")
                continue
            }
            val cssParts = mutableListOf<String>()
            var attr = ""
            for ((index, part) in parts.withIndex()) {
                if (index == 0) {
                    cssParts.add(part)
                    continue
                }
                when {
                    part.startsWith("tag.") || part.startsWith("class.") || part.startsWith("id.") -> cssParts.add(part)
                    part == "text" || part == "ownText" || part == "html" -> attr = part
                    part == "href" || part == "src" || part == "value" || part == "content" -> attr = part
                    part.toIntOrNull() != null -> Unit
                    else -> attr = part.removePrefix("@")
                }
            }
            val css = cssParts
                .map { translateSelector(it) }
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (css.isBlank() && attr.isBlank()) continue
            result.add(css to attr)
        }
        return result
    }

    private fun translateSelector(selector: String): String {
        var value = selector.trim().removePrefix("@css:").removePrefix("css:").removePrefix("@")
        if (value.isBlank()) return ""
        if (value == "text") return ""
        value = value.split(Regex("\\s+")).joinToString(" ") { part ->
            when {
                part.startsWith("class.") -> "." + part.removePrefix("class.")
                part.startsWith("id.") -> "#" + part.removePrefix("id.")
                part.startsWith("tag.") -> part.removePrefix("tag.")
                part.startsWith("text.") -> ":containsOwn(${part.removePrefix("text.")})"
                else -> part
            }
        }
        return value
    }

    private fun findFirst(scope: Element, css: String): Element? {
        if (css.isBlank()) return scope
        val found = runCatching { scope.select(css) }.getOrNull()?.firstOrNull()
        if (found != null) return found
        return if (runCatching { scope.`is`(css) }.getOrDefault(false)) scope else null
    }

    private fun selectElements(doc: Document, raw: String): List<Element> {
        for ((css, _) in parseRule(raw)) {
            if (css.isBlank()) continue
            val found = runCatching { doc.select(css) }.getOrDefault(emptyList())
            if (found.isNotEmpty()) return found
        }
        return emptyList()
    }

    private fun selectText(scope: Element, raw: String): String {
        for ((css, attr) in parseRule(raw)) {
            val element = findFirst(scope, css) ?: continue
            val value = when (attr) {
                "", "text" -> element.text()
                "ownText" -> element.ownText()
                "html" -> element.html()
                else -> element.attr(attr)
            }.trim()
            if (value.isNotBlank()) return value
        }
        return ""
    }

    private fun selectAttr(scope: Element, raw: String, defaultAttr: String): String {
        for ((css, attr) in parseRule(raw)) {
            val element = findFirst(scope, css) ?: continue
            val key = when (attr) {
                "", "text", "ownText", "html" -> defaultAttr
                else -> attr
            }
            val value = element.attr(key).trim()
            if (value.isNotBlank()) return value
        }
        return ""
    }

    private fun selectLink(scope: Element, raw: String): String {
        val candidates = parseRule(raw).ifEmpty { listOf("a[href]" to "href") }
        for ((css, attr) in candidates) {
            val element = findFirst(scope, css) ?: continue
            val value = when (attr) {
                "", "text", "ownText", "html" ->
                    element.attr("href").ifBlank {
                        element.select("a[href]").firstOrNull()?.attr("href").orEmpty()
                    }
                else -> element.attr(attr)
            }.trim()
            if (value.isNotBlank()) return value
        }
        return ""
    }

    private fun resolve(base: String, link: String): String {
        val trimmed = link.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        return runCatching { URL(URL(base), trimmed).toString() }.getOrDefault(trimmed)
    }
}
