package com.starreader.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.starreader.app.core.ChapterCache
import com.starreader.app.model.AppSettings
import com.starreader.app.model.AppState
import com.starreader.app.model.Book
import com.starreader.app.model.BookSource
import com.starreader.app.model.ReadEvent
import com.starreader.app.model.ReplaceRule
import com.starreader.app.model.Subscription
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val json = Json {
    prettyPrint = false
    ignoreUnknownKeys = true
    encodeDefaults = true
}

object Store {
    private lateinit var appContext: Context
    private lateinit var stateFile: File
    var state: AppState = AppState()
        private set
    var version by mutableIntStateOf(0)
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        ChapterCache.init(appContext)
        stateFile = File(appContext.filesDir, "starreader-state.json")
        if (stateFile.exists()) {
            runCatching { json.decodeFromString<AppState>(stateFile.readText()) }
                .onSuccess { state = it }
                .onFailure { stateFile.delete() }
        }
    }

    fun filesDir(): File = appContext.filesDir

    private fun commit() {
        runCatching {
            val tmp = File(stateFile.path + ".tmp")
            tmp.writeText(json.encodeToString(state))
            if (!tmp.renameTo(stateFile)) {
                stateFile.writeText(tmp.readText())
                tmp.delete()
            }
        }
        version++
    }

    fun addBook(book: Book) {
        if (state.books.any { it.id == book.id }) return
        state.books.add(0, book)
        commit()
    }

    fun findBook(id: String): Book? = state.books.firstOrNull { it.id == id }

    fun updateBook(book: Book) = commit()

    fun deleteBook(id: String) {
        state.books.removeAll { it.id == id }
        state.events.removeAll { it.bookId == id }
        runCatching { File(appContext.filesDir, "books/$id").deleteRecursively() }
        ChapterCache.clearBook(id)
        commit()
    }

    fun upsertSources(incoming: List<BookSource>): Int {
        var added = 0
        for (source in incoming) {
            if (source.url.isBlank()) continue
            val index = state.sources.indexOfFirst { it.url == source.url }
            if (index < 0) {
                state.sources.add(source)
                added++
            } else {
                // 重复导入时更新规则与分类，保留用户当前的启用状态
                state.sources[index] = source.copy(enabled = state.sources[index].enabled)
            }
        }
        commit()
        return added
    }

    fun removeSource(url: String) {
        state.sources.removeAll { it.url == url }
        commit()
    }

    fun removeSources(urls: Set<String>): Int {
        if (urls.isEmpty()) return 0
        val before = state.sources.size
        state.sources.removeAll { it.url in urls }
        val removed = before - state.sources.size
        if (removed > 0) commit()
        return removed
    }

    fun setSourceEnabled(url: String, enabled: Boolean) {
        state.sources.firstOrNull { it.url == url }?.let { it.enabled = enabled }
        commit()
    }

    fun setSourcesEnabled(urls: Set<String>, enabled: Boolean) {
        if (urls.isEmpty()) return
        state.sources.forEach { if (it.url in urls) it.enabled = enabled }
        commit()
    }

    fun setAllSourcesEnabled(enabled: Boolean) {
        state.sources.forEach { it.enabled = enabled }
        commit()
    }

    fun addSubscription(subscription: Subscription) {
        if (state.subscriptions.none { it.url == subscription.url }) {
            state.subscriptions.add(subscription)
            commit()
        }
    }

    fun removeSubscription(url: String) {
        state.subscriptions.removeAll { it.url == url }
        commit()
    }

    fun addRule(rule: ReplaceRule) {
        state.rules.add(rule)
        commit()
    }

    fun updateRule(rule: ReplaceRule) {
        val index = state.rules.indexOfFirst { it.id == rule.id }
        if (index >= 0) state.rules[index] = rule
        commit()
    }

    fun removeRule(id: String) {
        state.rules.removeAll { it.id == id }
        commit()
    }

    fun recordEvent(event: ReadEvent) {
        state.events.add(event)
        while (state.events.size > 2000) state.events.removeAt(0)
        commit()
    }

    fun clearEvents() {
        state.events.clear()
        commit()
    }

    fun exportJson(): String = json.encodeToString(state)

    fun importJson(text: String): Boolean {
        val restored = runCatching { json.decodeFromString<AppState>(text) }.getOrNull() ?: return false
        state = restored
        commit()
        return true
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        state.settings = transform(state.settings)
        commit()
    }

    /** 将用户选择的字体文件复制到应用私有目录，并切换为自定义字体。 */
    fun importCustomFont(context: Context, uri: android.net.Uri, displayName: String): Boolean {
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        val rawName = displayName.substringAfterLast('/').substringAfterLast(':')
        val ext = rawName.substringAfterLast('.', "ttf").lowercase()
            .takeIf { it == "ttf" || it == "otf" || it == "ttc" } ?: "ttf"
        val target = File(dir, "custom_font.$ext")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            target.length() > 0
        }.getOrDefault(false)
        if (!copied) {
            target.delete()
            return false
        }
        dir.listFiles()?.forEach { if (it != target) it.delete() }
        state.settings = state.settings.copy(
            customFontPath = target.absolutePath,
            customFontName = rawName.substringBeforeLast('.').ifBlank { "Custom" },
            fontFamily = "custom",
        )
        commit()
        return true
    }

    fun clearCustomFont() {
        val dir = File(appContext.filesDir, "fonts")
        runCatching { dir.listFiles()?.forEach { it.delete() } }
        state.settings = state.settings.copy(
            customFontPath = "",
            customFontName = "",
            fontFamily = "serif",
        )
        commit()
    }

    fun clearAll() {
        val dir = File(appContext.filesDir, "books")
        if (dir.exists()) dir.deleteRecursively()
        ChapterCache.clearAll()
        state = AppState()
        commit()
    }
}
