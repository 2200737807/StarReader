package com.starreader.app.model

import kotlinx.serialization.Serializable

enum class BookType { TEXT, EPUB, MANGA, ONLINE }

@Serializable
data class Chapter(
    val title: String,
    val url: String,
    val index: Int,
)

@Serializable
data class Book(
    val id: String,
    val title: String,
    val author: String = "",
    val sourceName: String = "Local",
    val sourceUrl: String = "",
    val coverUrl: String = "",
    val type: BookType = BookType.TEXT,
    val chapters: List<Chapter> = emptyList(),
    var note: String = "",
    var chapterIndex: Int = 0,
    var pageProgress: Int = 0,
    var finished: Boolean = false,
    var lastReadAt: Long = 0L,
    var addedAt: Long = 0L,
    val bookmarks: MutableList<Int> = mutableListOf(),
)

@Serializable
data class BookSource(
    val url: String,
    val name: String = "",
    var enabled: Boolean = true,
    val group: String = "",
    val searchUrl: String = "",
    val discoverUrl: String = "",
    val exploreUrl: String = "",
    val bookListSelector: String = "",
    val nameSelector: String = "",
    val authorSelector: String = "",
    val coverSelector: String = "",
    val urlSelector: String = "a[href]",
    val exploreBookListSelector: String = "",
    val exploreNameSelector: String = "",
    val exploreAuthorSelector: String = "",
    val exploreUrlSelector: String = "",
    val exploreCoverSelector: String = "",
    val bookNameSelector: String = "",
    val tocUrl: String = "",
    val chapterListSelector: String = "",
    val chapterNameSelector: String = "",
    val chapterUrlSelector: String = "a[href]",
    val contentSelector: String = "",
    val headers: Map<String, String> = emptyMap(),
    val jsLib: String = "",
    val headerRule: String = "",
    val bookUrlPattern: String = "",
    val bookInfoInit: String = "",
    val enabledExplore: Boolean = true,
)

@Serializable
data class ExploreCategory(
    val name: String,
    val url: String,
    val args: String = "",
)

@Serializable
data class Subscription(
    val url: String,
    val name: String = "",
)

@Serializable
data class ReplaceRule(
    val id: String,
    val pattern: String,
    val replacement: String = "",
    var enabled: Boolean = true,
)

@Serializable
data class ReadEvent(
    val timestamp: Long,
    val bookId: String,
    val bookTitle: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val durationMs: Long = 0L,
)

@Serializable
data class AppSettings(
    val language: String = "auto",
    val invert: Boolean = false,
    val fontSize: Int = 18,
    val lineSpacing: Int = 8,
    val paragraphSpacing: Int = 10,
    val fontFamily: String = "serif",
    val customFontPath: String = "",
    val customFontName: String = "",
    val autoTurnSeconds: Int = 0,
    val preloadChapters: Int = 3,
    val readMode: String = "auto",
    val adaptiveLayout: Boolean = true,
    val volumeKeyTurn: Boolean = true,
    val keepScreenOn: Boolean = true,
    val shelfLayout: String = "grid",
    val shelfSort: String = "recent",
    val group: String = "all",
    val binarize: Boolean = false,
)

@Serializable
data class AppState(
    val books: MutableList<Book> = mutableListOf(),
    val sources: MutableList<BookSource> = mutableListOf(),
    val subscriptions: MutableList<Subscription> = mutableListOf(),
    val rules: MutableList<ReplaceRule> = mutableListOf(),
    val events: MutableList<ReadEvent> = mutableListOf(),
    var settings: AppSettings = AppSettings(),
)
