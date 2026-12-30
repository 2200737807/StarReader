package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.R
import com.starreader.app.core.SearchResult
import com.starreader.app.core.SourceEngine
import com.starreader.app.data.Store
import com.starreader.app.model.Book
import com.starreader.app.model.BookSource
import com.starreader.app.model.BookType
import com.starreader.app.model.ExploreCategory
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun DiscoverScreen(
    onOpenOnlineBook: (Book) -> Unit,
    onManageSources: () -> Unit,
) {
    @Suppress("UNUSED_VARIABLE")
    val version = Store.version
    val c = LocalEInkColors.current
    val scope = rememberCoroutineScope()
    val sources = Store.state.sources.filter { it.enabled }

    var keyword by remember { mutableStateOf("") }
    var selectedSourceUrl by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf<ExploreCategory?>(null) }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val noSources = stringResource(R.string.no_sources)
    val emptyResult = stringResource(R.string.discover_empty)
    val loadError = stringResource(R.string.error_load)
    val loadingText = stringResource(R.string.loading)
    val noCategories = stringResource(R.string.no_categories)
    val allSources = stringResource(R.string.all_sources)
    val sourceLabel = stringResource(R.string.source_manage)

    val selectedSource = sources.firstOrNull { it.url == selectedSourceUrl }
    val categories = remember(selectedSource?.url, selectedSource?.exploreUrl) {
        selectedSource?.let { SourceEngine.exploreCategories(it) }.orEmpty()
    }

    suspend fun loadExplore(source: BookSource, category: ExploreCategory) {
        busy = true
        message = ""
        runCatching { SourceEngine.explore(source, category) }
            .onSuccess { list ->
                results = list
                if (list.isEmpty()) message = emptyResult
            }
            .onFailure { message = it.message ?: loadError }
        busy = false
    }

    suspend fun loadSearch(term: String) {
        if (sources.isEmpty()) {
            message = noSources
            return
        }
        busy = true
        message = ""
        val found = mutableListOf<SearchResult>()
        val errors = mutableListOf<String>()
        for (source in sources) {
            runCatching { SourceEngine.search(source, term) }
                .onSuccess { found.addAll(it) }
                .onFailure { errors.add("${source.name}: ${it.message}") }
        }
        results = found.distinctBy { it.url }
        message = when {
            results.isNotEmpty() -> ""
            errors.isNotEmpty() -> errors.first()
            else -> emptyResult
        }
        busy = false
    }

    // 首次进入或书源变化时，自动选中第一个已启用书源并加载其首个发现分类
    LaunchedEffect(sources.size) {
        if (selectedSourceUrl == null || sources.none { it.url == selectedSourceUrl }) {
            val first = sources.firstOrNull()
            selectedSourceUrl = first?.url
            selectedCategory = null
            results = emptyList()
            message = ""
            if (first != null) {
                val cats = SourceEngine.exploreCategories(first)
                if (cats.isNotEmpty()) {
                    selectedCategory = cats.first()
                    loadExplore(first, cats.first())
                } else {
                    message = noCategories
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.discover),
                color = c.fg,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            EInkMiniButton(stringResource(R.string.manage_sources), onClick = onManageSources)
        }
        EInkDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EInkField(
                value = keyword,
                onValueChange = { keyword = it },
                label = stringResource(R.string.discover_search_hint),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            EInkButton(stringResource(R.string.search), onClick = { scope.launch { loadSearch(keyword) } })
        }

        if (sources.isEmpty()) {
            Text(
                text = noSources,
                color = c.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(14.dp),
            )
            EInkButton(
                text = stringResource(R.string.manage_sources),
                onClick = onManageSources,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EInkChip(
                    text = allSources,
                    selected = selectedSourceUrl == null,
                    onClick = {
                        selectedSourceUrl = null
                        selectedCategory = null
                        results = emptyList()
                        message = ""
                    },
                )
                sources.forEach { source ->
                    Spacer(Modifier.width(6.dp))
                    EInkChip(
                        text = source.name,
                        selected = selectedSourceUrl == source.url,
                        onClick = {
                            selectedSourceUrl = source.url
                            selectedCategory = null
                            results = emptyList()
                            message = ""
                            val cats = SourceEngine.exploreCategories(source)
                            if (cats.isNotEmpty()) {
                                selectedCategory = cats.first()
                                scope.launch { loadExplore(source, cats.first()) }
                            } else {
                                message = noCategories
                            }
                        },
                    )
                }
            }
            if (selectedSource != null) {
                if (categories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        categories.forEach { category ->
                            EInkChip(
                                text = category.name,
                                selected = selectedCategory?.url == category.url,
                                onClick = {
                                    selectedCategory = category
                                    scope.launch { loadExplore(selectedSource, category) }
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                } else {
                    EInkLabel(noCategories)
                }
            }
        }

        EInkDivider()
        if (busy) {
            Text(
                text = loadingText,
                color = c.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        if (message.isNotBlank()) {
            Text(
                text = message,
                color = c.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(results, key = { it.url }) { item ->
                EInkRow(
                    title = item.title,
                    subtitle = listOf(item.author, item.sourceName)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    onClick = {
                        scope.launch {
                            message = ""
                            runCatching {
                                val source = Store.state.sources.firstOrNull { it.url == item.sourceUrl }
                                    ?: sources.firstOrNull { it.name == item.sourceName }
                                    ?: throw IllegalStateException("$sourceLabel: ${item.sourceName}")
                                val chapters = SourceEngine.chapters(source, item.url)
                                if (chapters.isEmpty()) throw IllegalStateException(loadError)
                                val existingIndex = Store.state.books.indexOfFirst {
                                    it.sourceUrl == source.url && it.title == item.title
                                }
                                if (existingIndex >= 0) {
                                    val updated = Store.state.books[existingIndex].copy(chapters = chapters)
                                    Store.state.books[existingIndex] = updated
                                    Store.updateBook(updated)
                                    onOpenOnlineBook(updated)
                                } else {
                                    val book = Book(
                                        id = UUID.randomUUID().toString(),
                                        title = item.title,
                                        author = item.author,
                                        sourceName = source.name,
                                        sourceUrl = source.url,
                                        type = BookType.ONLINE,
                                        chapters = chapters,
                                        addedAt = System.currentTimeMillis(),
                                    )
                                    Store.addBook(book)
                                    onOpenOnlineBook(book)
                                }
                            }.onFailure {
                                message = it.message ?: loadError
                            }
                        }
                    },
                )
            }
        }
    }
}
