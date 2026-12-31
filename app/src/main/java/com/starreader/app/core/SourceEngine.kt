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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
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
    val headers: Map<String, String> = emptyMap(),
    val bodyJs: String = "",
)

/** 规则求值的内容载体：HTML 文档节点或 JSON 数据。 */
private data class Content(
    val text: String,
    val baseUrl: String,
    val element: Element? = null,
    val json: JsonElement? = null,
)

private class EvalCtx(
    val source: BookSource,
    val baseUrl: String,
    val page: Int = 1,
    val key: String = "",
    val encodedKey: String = "",
    val store: MutableMap<String, String> = storeFor(source.url),
)

/** 书源常依赖 WAF/登录 Cookie（enabledCookieJar），按域名内存持久化。 */
private val cookieJar = object : CookieJar {
    private val jar = ConcurrentHashMap<String, MutableList<Cookie>>()
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val bucket = jar.getOrPut(url.host) { mutableListOf() }
        synchronized(bucket) {
            bucket.removeAll { old -> cookies.any { it.name == old.name && it.path == old.path && it.domain == old.domain } }
            bucket.addAll(cookies)
        }
    }
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val bucket = jar[url.host] ?: return emptyList()
        val now = System.currentTimeMillis()
        return synchronized(bucket) {
            bucket.removeAll { it.expiresAt < now }
            bucket.filter { it.expiresAt >= now }
        }
    }
}

private val client = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .followRedirects(true)
    .cookieJar(cookieJar)
    .build()

private val parser = Json { ignoreUnknownKeys = true }

private val scriptStores = ConcurrentHashMap<String, MutableMap<String, String>>()

private fun storeFor(sourceUrl: String): MutableMap<String, String> =
    scriptStores.getOrPut(sourceUrl) { ConcurrentHashMap() }

private const val DEFAULT_UA =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

object SourceEngine {

    // ---------------------------------------------------------------- HTTP

    private fun execute(spec: RequestSpec, headers: Map<String, String>, referer: String): String {
        val builder = Request.Builder().url(spec.url)
        var hasUa = false
        var hasReferer = false
        val merged = LinkedHashMap<String, String>()
        merged.putAll(headers)
        merged.putAll(spec.headers)
        for ((key, value) in merged) {
            if (key.isBlank() || value.contains("@js", ignoreCase = true)) continue
            if (key.equals("User-Agent", ignoreCase = true)) hasUa = true
            if (key.equals("Referer", ignoreCase = true)) hasReferer = true
            runCatching { builder.header(key, value) }
        }
        if (!hasUa) builder.header("User-Agent", DEFAULT_UA)
        if (!hasReferer && referer.isNotBlank()) {
            runCatching { builder.header("Referer", referer) }
        }
        builder.header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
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
            return String(bytes, declared ?: fallback ?: detectCharset(bytes))
        }
    }

    /** 供 JS 桥接 `java.ajax` 同步调用。 */
    internal fun blockingRequest(rawUrl: String, store: Map<String, String>): String {
        val spec = splitSpec(rawUrl)
        val headers = LinkedHashMap<String, String>()
        val stored = store["headers"]
        if (spec.headers.isEmpty() && !stored.isNullOrBlank()) {
            headers.putAll(parseHeadersJson(stored))
        }
        return execute(spec, headers, "")
    }

    suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        execute(RequestSpec(url), emptyMap(), "")
    }

    /** 等价于原项目 AnalyzeUrl.initUrl()：执行 @js:/<js>、模板、相对地址解析与选项保留。 */
    private fun evalUrl(source: BookSource, raw: String, ctx: EvalCtx, content: Content): String {
        var url = raw.trim()
        if (url.isEmpty()) return ""
        if (url.startsWith("@js:") || url.startsWith("<js>")) {
            url = JsEngine.asString(runJs(url, content, ctx)).trim()
        }
        if (url.contains("{{")) url = fillTemplates(url, content, ctx)
        if (url.isBlank()) return ""
        return resolveWithOptions(source.url, url)
    }

    /** 书源 header 支持静态 JSON、@js:/<js> 动态规则，与原项目 BaseSource.getHeaderMap 对齐。 */
    private fun evalHeaders(source: BookSource, ctx: EvalCtx, content: Content): Map<String, String> {
        val merged = LinkedHashMap<String, String>(source.headers)
        val rule = source.headerRule.trim()
        if (rule.isNotEmpty()) {
            val json = when {
                rule.startsWith("@js:") || rule.startsWith("<js>") ->
                    JsEngine.asString(runJs(rule, content, ctx)).trim()
                else -> rule
            }
            merged.putAll(parseHeadersJson(json))
        }
        val stored = ctx.store["headers"]
        if (stored != null && stored != source.headerRule) {
            merged.putAll(parseHeadersJson(stored))
        }
        return merged.filterValues { !it.contains("@js", ignoreCase = true) && it.isNotBlank() }
    }

    /** 处理 URL 选项 bodyJs：与原项目 AnalyzeUrl.evalJS(bodyJs, result = body) 一致，result 为响应体字符串。 */
    private fun postProcess(spec: RequestSpec, body: String, ctx: EvalCtx): String {
        if (spec.bodyJs.isBlank() || body.isBlank()) return body
        val bindings = mapOf(
            "baseUrl" to spec.url,
            "page" to ctx.page,
            "key" to ctx.key,
            "result" to body,
            "resultText" to body,
            "src" to body,
            "infoMap" to ctx.store,
        )
        return runCatching {
            JsEngine.asString(JsEngine.eval(spec.bodyJs, bindings, ctx.store, ctx.source.jsLib))
        }.getOrDefault(body)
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

    // ---------------------------------------------------------------- 导入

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

    // ---------------------------------------------------------------- 发现分类

    /** 解析书源 exploreUrl，等价于原项目 BookSource.exploreKinds()：支持 @js:/<js> 动态生成、JSON 数组与 名称::地址&&...。 */
    fun exploreCategories(source: BookSource): List<ExploreCategory> {
        val raw = source.exploreUrl.trim()
        if (raw.isBlank()) return emptyList()
        val ctx = EvalCtx(source, source.url)
        val empty = Content("", source.url)
        val ruleText = when {
            raw.startsWith("<js>") -> {
                val end = raw.lastIndexOf("</js>")
                val js = if (end > 4) raw.substring(4, end) else raw.substring(4)
                runCatching { JsEngine.asString(runJs(js, empty, ctx)) }.getOrDefault("").trim()
            }
            raw.startsWith("@js:") ->
                runCatching { JsEngine.asString(runJs(raw.removePrefix("@js:"), empty, ctx)) }.getOrDefault("").trim()
            else -> raw
        }
        if (ruleText.isBlank()) return emptyList()
        val result = mutableListOf<ExploreCategory>()

        if (ruleText.startsWith("[")) {
            val array = runCatching { parser.parseToJsonElement(ruleText) as? JsonArray }.getOrNull()
            if (array != null) {
                for (item in array) {
                    val obj = item as? JsonObject ?: continue
                    fun field(vararg keys: String): String {
                        for (key in keys) {
                            val value = (obj[key] as? JsonPrimitive)?.content?.trim().orEmpty()
                            if (value.isNotBlank()) return value
                        }
                        return ""
                    }
                    val name = field("title", "name")
                    val link = field("url", "link")
                    val args = field("args", "variable")
                    if (link.isNotBlank()) {
                        result.add(ExploreCategory(name.ifBlank { "分类" }, resolveWithOptions(source.url, link), args))
                    }
                }
                if (result.isNotEmpty()) return result.distinctBy { it.name to it.url to it.args }
            }
        }

        for (line in ruleText.split(Regex("(?:&&|\\r?\\n)+")).map { it.trim() }.filter { it.isNotBlank() }) {
            val sep = line.indexOf("::")
            if (sep > 0) {
                val name = line.substring(0, sep).trim()
                val link = line.substring(sep + 2).trim()
                if (link.isNotBlank()) {
                    result.add(ExploreCategory(name, resolveWithOptions(source.url, link)))
                }
            } else if (line.startsWith("http://") || line.startsWith("https://")) {
                result.add(ExploreCategory(line, resolve(source.url, line)))
            }
        }
        return result.distinctBy { it.name to it.url to it.args }
    }

    // ---------------------------------------------------------------- 搜索 / 发现 / 目录 / 正文

    suspend fun search(source: BookSource, keyword: String): List<SearchResult> =
        withContext(Dispatchers.IO) {
            val template = source.searchUrl.ifBlank { source.discoverUrl }
            if (template.isBlank()) return@withContext emptyList()
            val encoded = runCatching { URLEncoder.encode(keyword, "UTF-8") }.getOrDefault(keyword)
            val ctx = EvalCtx(source, source.url, page = 1, key = keyword, encodedKey = encoded)
            val empty = Content("", source.url)
            val rawUrl = evalUrl(source, template, ctx, empty)
            if (rawUrl.isBlank()) return@withContext emptyList()
            val spec = splitSpec(rawUrl)
            val body = postProcess(spec, execute(spec, evalHeaders(source, ctx, empty), source.url), ctx)
            val content = parseContent(body, spec.url)
            val list = parseList(content, source, ctx, explore = false)
            if (list.isEmpty() && !ctx.store["__lastAjaxError"].isNullOrBlank()) {
                throw IllegalStateException(ctx.store["__lastAjaxError"])
            }
            list
        }

    suspend fun explore(source: BookSource, category: ExploreCategory, page: Int = 1): List<SearchResult> =
        withContext(Dispatchers.IO) {
            val ctx = EvalCtx(source, source.url, page = page)
            if (category.args.isNotBlank()) ctx.store["__temporaryVariable"] = category.args
            val empty = Content("", source.url)
            val filled = evalUrl(source, category.url, ctx, empty)
            if (filled.isBlank()) return@withContext emptyList()
            val spec = splitSpec(filled)
            var fetchError: String? = null
            val body = postProcess(
                spec,
                runCatching { execute(spec, evalHeaders(source, ctx, empty), source.url) }
                    .onFailure { fetchError = it.message ?: "HTTP error" }
                    .getOrDefault(""),
                ctx,
            )
            val content = parseContent(body, spec.url)
            val list = try {
                parseList(content, source, ctx, explore = true)
            } catch (e: Exception) {
                if (fetchError != null) throw IllegalStateException("$fetchError · ${spec.url}")
                throw e
            }
            // 发现页常见「伪分类地址 + <js> java.ajax 真实接口」：失败时给出明确原因，不静默显示 0
            if (list.isEmpty()) {
                val ajaxError = ctx.store["__lastAjaxError"]
                val listRule = source.exploreBookListSelector.ifBlank { source.bookListSelector }.trim()
                when {
                    !ajaxError.isNullOrBlank() -> throw IllegalStateException(ajaxError)
                    fetchError != null -> throw IllegalStateException("$fetchError · ${spec.url}")
                    body.isBlank() -> throw IllegalStateException("空响应 · ${spec.url}")
                    content.json == null && (listRule.startsWith("$") || listRule.startsWith("@json:")) ->
                        throw IllegalStateException("返回非 JSON：${body.take(80).replace(Regex("\\s+"), " ")} · ${spec.url}")
                }
            }
            list
        }

    suspend fun test(source: BookSource): String = withContext(Dispatchers.IO) {
        val categories = exploreCategories(source)
        if (categories.isNotEmpty()) {
            return@withContext runCatching { explore(source, categories.first(), 1) }
                .map { "HTTP 200 · ${categories.first().name} · ${it.size}" }
                .getOrElse { it.message ?: "HTTP error" }
        }
        val html = execute(RequestSpec(source.url), source.headers, source.url)
        val doc = Jsoup.parse(html, source.url)
        val title = doc.title().trim().take(48)
        if (title.isBlank()) "HTTP 200" else "HTTP 200 · $title"
    }

    suspend fun chapters(source: BookSource, bookUrl: String): List<Chapter> =
        withContext(Dispatchers.IO) {
            val ctx = EvalCtx(source, bookUrl)
            val empty = Content("", source.url)
            // 先取书籍详情，供 init 下钻、tocUrl 与 @put 变量使用
            val bookSpec = splitSpec(bookUrl)
            val bookBody = postProcess(
                bookSpec,
                runCatching { execute(bookSpec, evalHeaders(source, ctx, empty), source.url) }.getOrDefault(""),
                ctx,
            )
            var bookContent = parseContent(bookBody, bookSpec.url)
            if (source.bookInfoInit.isNotBlank()) {
                val initResult = runCatching { evalString(source.bookInfoInit, bookContent, ctx) }.getOrDefault("")
                if (initResult.isNotBlank() && initResult != bookContent.text) {
                    bookContent = parseContent(initResult, bookSpec.url)
                }
            }
            if (source.bookNameSelector.isNotBlank()) {
                runCatching { evalString(source.bookNameSelector, bookContent, ctx) }
            }
            var tocUrl = if (source.tocUrl.isNotBlank()) {
                runCatching { evalUrl(source, source.tocUrl, ctx, bookContent) }.getOrDefault("").trim()
            } else {
                ""
            }
            if (tocUrl.isBlank()) tocUrl = bookUrl
            val tocSpec = splitSpec(tocUrl)
            val tocBody = postProcess(tocSpec, execute(tocSpec, evalHeaders(source, ctx, empty), source.url), ctx)
            val tocContent = parseContent(tocBody, tocSpec.url)
            if (source.chapterListSelector.isBlank()) return@withContext emptyList()
            val items = evalList(source.chapterListSelector, tocContent, ctx)
            val base = tocSpec.url
            items.mapIndexedNotNull { index, item ->
                val title = evalString(source.chapterNameSelector, item, ctx).trim()
                    .ifBlank { "Chapter ${index + 1}" }
                val link = evalString(source.chapterUrlSelector, item, ctx).trim()
                if (link.isBlank()) null else Chapter(title, resolveWithOptions(base, link), index)
            }.distinctBy { it.url }
        }

    suspend fun chapterContent(source: BookSource, chapterUrl: String): String =
        withContext(Dispatchers.IO) {
            val ctx = EvalCtx(source, chapterUrl)
            val empty = Content("", source.url)
            val spec = splitSpec(chapterUrl)
            val body = postProcess(
                spec,
                runCatching { execute(spec, evalHeaders(source, ctx, empty), source.url) }.getOrDefault(""),
                ctx,
            )
            val content = parseContent(body, spec.url)
            val selector = source.contentSelector.ifBlank { "body" }
            val raw = evalString(selector, content, ctx)
            TextCleaner.clean(raw, Store.state.rules)
        }

    // ---------------------------------------------------------------- 规则求值

    private fun parseContent(text: String, baseUrl: String): Content {
        val trimmed = text.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val parsed = runCatching { parser.parseToJsonElement(trimmed) }.getOrNull()
            if (parsed != null) return Content(text, baseUrl, json = parsed)
        }
        val doc = Jsoup.parse(text, baseUrl)
        return Content(text, baseUrl, element = doc)
    }

    private fun jsResultContent(value: Any?, baseUrl: String): Content = when (value) {
        null -> Content("", baseUrl)
        is List<*> -> {
            val json = toJsonElement(value)
            Content(json.toString(), baseUrl, json = json)
        }
        is String -> parseContent(value, baseUrl)
        else -> parseContent(value.toString(), baseUrl)
    }

    private fun toJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is String -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map { toJsonElement(it) })
        else -> JsonPrimitive(value.toString())
    }

    private fun evalList(ruleRaw: String, content: Content, ctx: EvalCtx): List<Content> {
        var rule = ruleRaw.trim()
        if (rule.startsWith("-") || rule.startsWith("+")) rule = rule.substring(1).trim()
        if (rule.isEmpty()) return emptyList()

        if (rule.startsWith("<js>")) {
            val end = rule.indexOf("</js>")
            if (end > 0) {
                val js = rule.substring(4, end)
                val rest = rule.substring(end + 5).trim()
                val out = runJs(js, content, ctx)
                if (rest.isEmpty()) {
                    return when (out) {
                        is List<*> -> out.mapNotNull { item -> if (item == null) null else jsResultContent(item, content.baseUrl) }
                        null -> emptyList()
                        else -> listOf(jsResultContent(out, content.baseUrl))
                    }
                }
                return evalList(rest, jsResultContent(out, content.baseUrl), ctx)
            }
        }
        if (rule.startsWith("@js:")) {
            val out = runJs(rule.removePrefix("@js:"), content, ctx)
            return when (out) {
                is List<*> -> out.mapNotNull { item -> if (item == null) null else jsResultContent(item, content.baseUrl) }
                null -> emptyList()
                else -> listOf(jsResultContent(out, content.baseUrl))
            }
        }

        val json = content.json
        if (json != null) {
            val expanded = if (rule.contains("{{")) fillTemplates(rule, content, ctx) else rule
            val selected = jsonSelect(json, expanded)
            // 列表规则命中的若是数组节点，展开为多个条目
            val flat = selected.flatMap { if (it is JsonArray) it.toList() else listOf(it) }
            return flat.map { Content(it.toString(), content.baseUrl, json = it) }
        }

        val doc = content.element ?: return emptyList()
        for ((css, _) in parseRule(rule)) {
            if (css.isBlank()) continue
            val found = runCatching { doc.select(css) }.getOrDefault(emptyList())
            if (found.isNotEmpty()) {
                return found.map { Content(it.outerHtml(), content.baseUrl, element = it) }
            }
        }
        return emptyList()
    }

    private fun evalString(ruleRaw: String, content: Content, ctx: EvalCtx): String {
        var rule = ruleRaw.trim()
        if (rule.isEmpty()) return content.text

        var regex: Regex? = null
        var replacement = ""
        val hashIndex = rule.indexOf("##")
        if (hashIndex > 0 && !rule.startsWith("@js:") && !rule.startsWith("<js>")) {
            val tail = rule.substring(hashIndex + 2)
            val second = tail.indexOf("##")
            val pattern = if (second >= 0) tail.substring(0, second) else tail
            replacement = if (second >= 0) tail.substring(second + 2) else ""
            regex = runCatching { Regex(pattern) }.getOrNull()
            rule = rule.substring(0, hashIndex).trim()
        }
        val value = evalStringCore(rule, content, ctx)
        return if (regex != null) runCatching { regex.replace(value, replacement) }.getOrDefault(value) else value
    }

    private fun evalStringCore(ruleRaw: String, content: Content, ctx: EvalCtx): String {
        var rule = ruleRaw.trim()

        val putMatch = Regex("@put:\\{([^}]*)\\}").find(rule)
        if (putMatch != null) {
            for (pair in putMatch.groupValues[1].split(",")) {
                val idx = pair.indexOf(":")
                if (idx <= 0) continue
                val name = pair.substring(0, idx).trim()
                val subRule = pair.substring(idx + 1).trim()
                val value = evalStringCore(subRule, content, ctx)
                if (name.isNotBlank() && value.isNotBlank()) ctx.store[name] = value
            }
            rule = rule.replace(putMatch.value, "").trim()
            if (rule.isEmpty()) return ""
        }

        if (rule.startsWith("<js>")) {
            val end = rule.indexOf("</js>")
            if (end > 0) {
                val js = rule.substring(4, end)
                val rest = rule.substring(end + 5).trim()
                val out = runJs(js, content, ctx)
                if (rest.isEmpty()) return JsEngine.asString(out)
                return evalStringCore(rest, jsResultContent(out, content.baseUrl), ctx)
            }
        }
        if (rule.startsWith("@js:")) {
            val out = JsEngine.asString(runJs(rule.removePrefix("@js:"), content, ctx)).trim()
            // 形如 url,<headers> 的结果在 headers 为空时会残留尾逗号
            return if (out.startsWith("http") && out.endsWith(",")) out.dropLast(1) else out
        }
        // 原项目 splitSourceRule：支持「选择器@js:模板」组合规则
        val inlineJs = rule.indexOf("@js:")
        if (inlineJs > 0) {
            val left = rule.substring(0, inlineJs).trim()
            val js = rule.substring(inlineJs + 4).trim()
            val base = if (left.isEmpty()) "" else evalStringCore(left, content, ctx)
            val out = JsEngine.asString(runJs(js, Content(base, content.baseUrl), ctx)).trim()
            return if (out.startsWith("http") && out.endsWith(",")) out.dropLast(1) else out
        }

        // 含 {{...}} 的规则属于模板拼接，填充后直接作为字符串返回，不能再当 JSONPath/CSS 解析
        if (rule.contains("{{")) return fillTemplates(rule, content, ctx)

        val expanded = rule
        val json = content.json
        if (json != null) {
            val items = jsonSelect(json, expanded)
            val first = items.firstOrNull() ?: return ""
            return jsonScalar(first)
        }
        val element = content.element ?: return expanded
        if (expanded.contains("href", ignoreCase = true) && !expanded.contains("@")) {
            val link = selectLink(element, expanded)
            if (link.isNotBlank()) return link
        }
        return selectText(element, expanded)
    }

    // ---------------------------------------------------------------- 模板与 JS

    private fun fillTemplates(template: String, content: Content, ctx: EvalCtx): String =
        Regex("\\{\\{\\s*(.+?)\\s*\\}\\}").replace(template) { match ->
            evalTemplate(match.groupValues[1].trim(), content, ctx)
        }

    private fun evalTemplate(expr: String, content: Content, ctx: EvalCtx): String {
        val lower = expr.lowercase()
        if (lower == "key" || lower == "keyword" || lower == "searchkey") return ctx.encodedKey
        if (lower == "page") return ctx.page.toString()
        if (Regex("^[\\d\\s+\\-*/%().]+$").matches(expr) ||
            Regex("^page(\\s*[+\\-*/%]\\s*[\\d().]+|\\s*)$").matches(lower)
        ) {
            val numeric = runCatching {
                val value = Arith(expr.replace("page", ctx.page.toString(), ignoreCase = true)).parse()
                if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
            }.getOrNull()
            if (numeric != null) return numeric
        }
        val jsExpr = expr.replace(Regex("\\$(?=\\.)"), "result")
        val out = runCatching { JsEngine.asString(runJs(jsExpr, content, ctx)) }.getOrNull()
        return if (out.isNullOrBlank()) expr else out
    }

    private fun runJs(code: String, content: Content, ctx: EvalCtx): Any? {
        // 必须在拼接 prelude 之前剥离规则前缀，否则 @js: / <js> 会以非法字符进入 JS
        var raw = code.trim()
        if (raw.startsWith("@js:")) raw = raw.removePrefix("@js:").trim()
        if (raw.startsWith("<js>")) {
            val end = raw.lastIndexOf("</js>")
            raw = if (end > 4) raw.substring(4, end).trim() else raw.removePrefix("<js>").trim()
        }
        val expanded = if (raw.contains("{{")) fillTemplates(raw, content, ctx) else raw
        val prelude = "var result = null;\n" +
            "if (resultJson && resultJson.length > 0) { try { result = JSON.parse(resultJson); } catch (e) { result = resultText; } } else if (resultText && resultText.length > 0) { result = resultText; }\n"
        val bindings = mapOf(
            "baseUrl" to content.baseUrl,
            "page" to ctx.page,
            "key" to ctx.key,
            "resultJson" to (content.json?.toString() ?: ""),
            "resultText" to content.text,
            "src" to content.text,
            "infoMap" to ctx.store,
        )
        return JsEngine.eval(prelude + expanded, bindings, ctx.store, ctx.source.jsLib)
    }

    /** 极简算术求值器，支持 + - * / % 与括号。 */
    private class Arith(private val source: String) {
        private var pos = 0
        fun parse(): Double {
            val value = expression()
            skipSpace()
            return value
        }
        private fun skipSpace() { while (pos < source.length && source[pos].isWhitespace()) pos++ }
        private fun expression(): Double {
            var value = term()
            while (true) {
                skipSpace()
                if (pos >= source.length) break
                when (source[pos]) {
                    '+' -> { pos++; value += term() }
                    '-' -> { pos++; value -= term() }
                    else -> break
                }
            }
            return value
        }
        private fun term(): Double {
            var value = factor()
            while (true) {
                skipSpace()
                if (pos >= source.length) break
                when (source[pos]) {
                    '*' -> { pos++; value *= factor() }
                    '/' -> { pos++; value /= factor() }
                    '%' -> { pos++; value %= factor() }
                    else -> break
                }
            }
            return value
        }
        private fun factor(): Double {
            skipSpace()
            if (pos >= source.length) return 0.0
            val ch = source[pos]
            if (ch == '+') { pos++; return factor() }
            if (ch == '-') { pos++; return -factor() }
            if (ch == '(') {
                pos++
                val value = expression()
                skipSpace()
                if (pos < source.length && source[pos] == ')') pos++
                return value
            }
            val start = pos
            while (pos < source.length && (source[pos].isDigit() || source[pos] == '.')) pos++
            return source.substring(start, pos).toDoubleOrNull() ?: 0.0
        }
    }

    // ---------------------------------------------------------------- JSONPath

    private sealed interface PathToken {
        data class Key(val name: String) : PathToken
        data class Index(val index: Int) : PathToken
        data object Wildcard : PathToken
        data class Deep(val name: String) : PathToken
    }

    private fun jsonSelect(root: JsonElement, rawPath: String): List<JsonElement> {
        var p = rawPath.trim()
        if (p.startsWith("@json:")) p = p.removePrefix("@json:").trim()
        if (p.startsWith("$")) p = p.substring(1).trim()
        if (p.startsWith(".")) p = p.substring(1).trim()
        if (p.isEmpty()) return listOf(root)
        var current = listOf(root)
        for (token in parseJsonPath(p)) {
            val next = mutableListOf<JsonElement>()
            for (node in current) next.addAll(applyToken(node, token))
            current = next
            if (current.isEmpty()) break
        }
        return current
    }

    private fun parseJsonPath(path: String): List<PathToken> {
        val tokens = mutableListOf<PathToken>()
        var i = 0
        while (i < path.length) {
            when (path[i]) {
                '.' -> {
                    if (i + 1 < path.length && path[i + 1] == '.') {
                        i += 2
                        val start = i
                        while (i < path.length && path[i] != '.' && path[i] != '[') i++
                        val name = path.substring(start, i)
                        if (name.isNotBlank()) tokens.add(PathToken.Deep(name))
                    } else {
                        i++
                    }
                }
                '[' -> {
                    val close = path.indexOf(']', i)
                    if (close < 0) break
                    val inside = path.substring(i + 1, close).trim()
                    when {
                        inside == "*" -> tokens.add(PathToken.Wildcard)
                        inside.startsWith("'") || inside.startsWith("\"") ->
                            tokens.add(PathToken.Key(inside.trim('\'', '"')))
                        inside.toIntOrNull() != null -> tokens.add(PathToken.Index(inside.toInt()))
                        inside.isNotBlank() -> tokens.add(PathToken.Key(inside))
                    }
                    i = close + 1
                }
                else -> {
                    val start = i
                    while (i < path.length && path[i] != '.' && path[i] != '[') i++
                    val name = path.substring(start, i)
                    if (name.isNotBlank()) tokens.add(PathToken.Key(name))
                }
            }
        }
        return tokens
    }

    private fun applyToken(node: JsonElement, token: PathToken): List<JsonElement> = when (token) {
        is PathToken.Key -> when (node) {
            is JsonObject -> listOfNotNull(node[token.name])
            is JsonArray -> node.flatMap { item ->
                if (item is JsonObject) listOfNotNull(item[token.name]) else emptyList()
            }
            else -> emptyList()
        }
        is PathToken.Index -> if (node is JsonArray && token.index in 0 until node.size) {
            listOf(node[token.index])
        } else {
            emptyList()
        }
        PathToken.Wildcard -> when (node) {
            is JsonArray -> node.toList()
            is JsonObject -> node.values.toList()
            else -> emptyList()
        }
        is PathToken.Deep -> {
            val out = mutableListOf<JsonElement>()
            fun walk(element: JsonElement) {
                when (element) {
                    is JsonObject -> {
                        element[token.name]?.let { out.add(it) }
                        element.values.forEach { walk(it) }
                    }
                    is JsonArray -> element.forEach { walk(it) }
                    else -> Unit
                }
            }
            walk(node)
            out
        }
    }

    private fun jsonScalar(element: JsonElement): String = when (element) {
        is JsonPrimitive -> element.content
        else -> element.toString()
    }

    // ---------------------------------------------------------------- 列表解析

    private fun parseList(
        content: Content,
        source: BookSource,
        ctx: EvalCtx,
        explore: Boolean,
    ): List<SearchResult> {
        val listRule = if (explore) source.exploreBookListSelector.ifBlank { source.bookListSelector } else source.bookListSelector
        val nameRule = if (explore) source.exploreNameSelector.ifBlank { source.nameSelector } else source.nameSelector
        val authorRule = if (explore) source.exploreAuthorSelector.ifBlank { source.authorSelector } else source.authorSelector
        val urlRule = if (explore) source.exploreUrlSelector.ifBlank { source.urlSelector } else source.urlSelector
        val coverRule = if (explore) source.exploreCoverSelector.ifBlank { source.coverSelector } else source.coverSelector

        val items = evalList(listRule, content, ctx)
        val results = mutableListOf<SearchResult>()
        for (item in items) {
            val title = evalString(nameRule, item, ctx).trim()
            if (title.isBlank()) continue
            val link = evalString(urlRule, item, ctx).trim().ifBlank { content.baseUrl }
            val absolute = resolveWithOptions(content.baseUrl, link)
            if (!absolute.startsWith("http")) continue
            val coverRaw = if (coverRule.isBlank()) "" else evalString(coverRule, item, ctx).trim()
            val cover = if (coverRaw.isBlank()) "" else resolveWithOptions(content.baseUrl, coverRaw)
            results.add(
                SearchResult(
                    title = title,
                    author = if (authorRule.isBlank()) "" else evalString(authorRule, item, ctx).trim(),
                    url = absolute,
                    coverUrl = cover,
                    sourceName = source.name,
                    sourceUrl = source.url,
                ),
            )
        }
        return results.distinctBy { it.url }.take(100)
    }

    // ---------------------------------------------------------------- 书源解析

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
            exploreCoverSelector = nested("ruleExplore", "coverUrl"),
            bookNameSelector = nested("ruleBookInfo", "name"),
            tocUrl = nested("ruleBookInfo", "tocUrl"),
            chapterListSelector = nested("ruleToc", "chapterList").ifBlank { str("chapterListSelector") },
            chapterNameSelector = nested("ruleToc", "chapterName").ifBlank { str("chapterNameSelector") },
            chapterUrlSelector = nested("ruleToc", "chapterUrl").ifBlank { str("chapterUrlSelector") },
            contentSelector = nested("ruleContent", "content").ifBlank { str("contentSelector") },
            headers = parseHeaders(obj["header"]),
            headerRule = str("header"),
            jsLib = str("jsLib"),
            bookUrlPattern = str("bookUrlPattern"),
            bookInfoInit = nested("ruleBookInfo", "init"),
            enabledExplore = (obj["enabledExplore"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true,
        )
    }

    private fun parseHeaders(element: JsonElement?): Map<String, String> {
        if (element == null) return emptyMap()
        val obj: JsonObject = when (element) {
            is JsonObject -> element
            is JsonPrimitive -> {
                val content = element.content.trim()
                if (!content.startsWith("{")) return emptyMap()
                runCatching { parser.parseToJsonElement(content) as? JsonObject }.getOrNull() ?: return emptyMap()
            }
            else -> return emptyMap()
        }
        val map = linkedMapOf<String, String>()
        for ((key, value) in obj) {
            val text = (value as? JsonPrimitive)?.content ?: continue
            if (key.isNotBlank() && text.isNotBlank()) map[key.trim()] = text
        }
        return map
    }

    private fun parseHeadersJson(text: String): Map<String, String> {
        val obj = runCatching { parser.parseToJsonElement(text.trim()) as? JsonObject }.getOrNull() ?: return emptyMap()
        val target = (obj["headers"] as? JsonObject) ?: obj
        val map = linkedMapOf<String, String>()
        for ((key, value) in target) {
            val content = (value as? JsonPrimitive)?.content ?: continue
            if (key.isNotBlank() && content.isNotBlank()) map[key.trim()] = content
        }
        return map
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
            val headers = linkedMapOf<String, String>()
            when (val h = obj["headers"]) {
                is JsonObject -> for ((key, value) in h) {
                    val content = (value as? JsonPrimitive)?.content ?: continue
                    if (key.isNotBlank() && content.isNotBlank()) headers[key.trim()] = content
                }
                is JsonPrimitive -> headers.putAll(parseHeadersJson(h.content))
                else -> Unit
            }
            for ((key, value) in obj) {
                if (key == "headers" || key == "method" || key == "body" || key == "charset" || key == "type" || key == "webView") continue
                val content = (value as? JsonPrimitive)?.content ?: continue
                if (key.isNotBlank() && content.isNotBlank()) headers[key.trim()] = content
            }
            RequestSpec(
                url = url,
                method = str("method").ifBlank { "GET" }.uppercase(),
                body = str("body"),
                charset = str("charset"),
                headers = headers,
                bodyJs = str("bodyJs"),
            )
        }.getOrDefault(RequestSpec(url))
    }

    // ---------------------------------------------------------------- 测试辅助

    internal fun debugEvalList(rule: String, text: String, baseUrl: String): List<String> {
        val source = BookSource(url = baseUrl)
        val ctx = EvalCtx(source, baseUrl)
        return evalList(rule, parseContent(text, baseUrl), ctx).map { it.text }
    }

    internal fun debugEvalString(rule: String, text: String, baseUrl: String, page: Int = 1): String {
        val source = BookSource(url = baseUrl)
        val ctx = EvalCtx(source, baseUrl, page = page)
        return evalString(rule, parseContent(text, baseUrl), ctx)
    }

    internal fun debugTemplate(template: String, page: Int, key: String = ""): String {
        val source = BookSource(url = "https://example.com/")
        val ctx = EvalCtx(source, source.url, page = page, key = key, encodedKey = key)
        return fillTemplates(template, Content("", source.url), ctx)
    }

    // ---------------------------------------------------------------- 选择器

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
        val baseNoOptions = base.substringBefore(",{").trim()
        return runCatching { URL(URL(baseNoOptions), trimmed).toString() }.getOrDefault(trimmed)
    }

    /** 解析带 Legado 选项后缀的地址：/path,{"method":"POST"} → 绝对地址 + 选项保留。 */
    private fun resolveWithOptions(base: String, link: String): String {
        val trimmed = link.trim()
        val idx = trimmed.lastIndexOf(",{")
        if (idx > 0 && trimmed.endsWith("}")) {
            val urlPart = trimmed.substring(0, idx).trim()
            val options = trimmed.substring(idx)
            return resolve(base, urlPart) + options
        }
        return resolve(base, trimmed)
    }
}
