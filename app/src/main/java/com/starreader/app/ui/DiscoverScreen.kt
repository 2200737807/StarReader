package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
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

private const val DISCOVER_COLUMNS = 5

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    onOpenOnlineBook: (Book) -> Unit,
    onManageSources: () -> Unit,
) {
    val c = LocalEInkColors.current
    val scope = rememberCoroutineScope()
    val allSources = Store.state.sources
    val enabledSources = allSources.filter { it.enabled }

    var keyword by remember { mutableStateOf("") }
    var selectedSourceUrl by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf<ExploreCategory?>(null) }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pageNo by remember { mutableIntStateOf(1) }
    var exploreMode by remember { mutableStateOf(true) }
    var moreAvailable by remember { mutableStateOf(false) }
    var cloudExpanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }

    val noSources = stringResource(R.string.no_sources)
    val emptyResult = stringResource(R.string.discover_empty)
    val noResultHint = stringResource(R.string.no_results_hint)
    val loadError = stringResource(R.string.error_load)
    val loadingText = stringResource(R.string.loading)
    val noCategories = stringResource(R.string.no_categories)
    val sourceLabel = stringResource(R.string.source_manage)
    val noMore = stringResource(R.string.no_more)

    val selectedSource = enabledSources.firstOrNull { it.url == selectedSourceUrl }
    val categories = remember(selectedSource?.url, selectedSource?.exploreUrl) {
        selectedSource?.let { SourceEngine.exploreCategories(it) }.orEmpty()
    }

    suspend fun loadExplore(source: BookSource, category: ExploreCategory, page: Int, append: Boolean) {
        busy = true
        if (!append) message = ""
        runCatching { SourceEngine.explore(source, category, page) }
            .onSuccess { list ->
                if (append) {
                    val merged = (results + list).distinctBy { it.url }
                    if (list.isEmpty()) {
                        moreAvailable = false
                        message = noMore
                    } else {
                        results = merged
                        pageNo = page
                        moreAvailable = true
                    }
                } else {
                    results = list
                    pageNo = page
                    moreAvailable = list.isNotEmpty()
                    if (list.isEmpty()) message = emptyResult
                }
            }
            .onFailure {
                if (append) moreAvailable = false
                message = it.message ?: loadError
            }
        busy = false
    }

    suspend fun loadSearch(term: String) {
        if (enabledSources.isEmpty()) {
            message = noSources
            return
        }
        if (term.isBlank()) return
        busy = true
        message = ""
        exploreMode = false
        moreAvailable = false
        cloudExpanded = false
        categoryExpanded = false
        val found = mutableListOf<SearchResult>()
        val errors = mutableListOf<String>()
        for (source in enabledSources) {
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

    fun openItem(item: SearchResult) {
        scope.launch {
            message = ""
            runCatching {
                val source = Store.state.sources.firstOrNull { it.url == item.sourceUrl }
                    ?: enabledSources.firstOrNull { it.name == item.sourceName }
                    ?: throw IllegalStateException("$sourceLabel: ${item.sourceName}")
                val chapters = SourceEngine.chapters(source, item.url)
                if (chapters.isEmpty()) throw IllegalStateException(loadError)
                val existing = Store.state.books.firstOrNull {
                    it.sourceUrl == source.url && it.title == item.title
                }
                if (existing != null) {
                    val updated = existing.copy(chapters = chapters, coverUrl = item.coverUrl)
                    val index = Store.state.books.indexOfFirst { it.id == existing.id }
                    if (index >= 0) Store.state.books[index] = updated
                    Store.updateBook(updated)
                    onOpenOnlineBook(updated)
                } else {
                    val book = Book(
                        id = UUID.randomUUID().toString(),
                        title = item.title,
                        author = item.author,
                        sourceName = source.name,
                        sourceUrl = source.url,
                        coverUrl = item.coverUrl,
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
    }

    fun chooseSource(source: BookSource) {
        selectedSourceUrl = source.url
        selectedCategory = null
        results = emptyList()
        message = ""
        moreAvailable = false
        cloudExpanded = false
        categoryExpanded = false
        exploreMode = true
        val cats = SourceEngine.exploreCategories(source)
        if (cats.isNotEmpty()) {
            selectedCategory = cats.first()
            scope.launch { loadExplore(source, cats.first(), 1, append = false) }
        } else {
            message = noCategories
        }
    }

    fun chooseCategory(source: BookSource, category: ExploreCategory) {
        selectedCategory = category
        categoryExpanded = false
        exploreMode = true
        scope.launch { loadExplore(source, category, 1, append = false) }
    }

    val sourceKey = enabledSources.joinToString("|") { it.url }
    LaunchedEffect(sourceKey) {
        if (selectedSourceUrl == null || enabledSources.none { it.url == selectedSourceUrl }) {
            val first = enabledSources.firstOrNull()
            selectedSourceUrl = first?.url
            selectedCategory = null
            results = emptyList()
            message = ""
            moreAvailable = false
            cloudExpanded = false
            categoryExpanded = false
            if (first != null) {
                val cats = SourceEngine.exploreCategories(first)
                if (cats.isNotEmpty()) {
                    selectedCategory = cats.first()
                    exploreMode = true
                    loadExplore(first, cats.first(), 1, append = false)
                } else {
                    message = noCategories
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        EInkMainHeader(
            title = stringResource(R.string.discover),
            subtitle = stringResource(R.string.source_summary, enabledSources.size, allSources.size),
            actions = {
                EInkMiniButton(stringResource(R.string.manage_sources), onClick = onManageSources)
            },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            EInkField(
                value = keyword,
                onValueChange = { keyword = it },
                label = stringResource(R.string.discover_search_hint),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            EInkButton(
                text = stringResource(R.string.search),
                onClick = { scope.launch { loadSearch(keyword.trim()) } },
                filled = true,
            )
        }

        if (enabledSources.isEmpty()) {
            EInkEmpty(
                icon = EInkIconType.SOURCE,
                title = noSources,
                hint = stringResource(R.string.source_import_hint),
                actionText = stringResource(R.string.manage_sources),
                onAction = onManageSources,
            )
        } else {
            EInkDropdownBar(
                label = stringResource(R.string.source_label),
                value = selectedSource?.name ?: stringResource(R.string.source_none_selected),
                count = enabledSources.size,
                expanded = cloudExpanded,
                onClick = {
                    cloudExpanded = !cloudExpanded
                    if (cloudExpanded) categoryExpanded = false
                },
            )
            if (cloudExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        enabledSources.forEach { source ->
                            EInkChip(
                                text = source.name,
                                selected = selectedSourceUrl == source.url,
                                onClick = { chooseSource(source) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                EInkHairline()
            }

            if (selectedSource != null && categories.isNotEmpty()) {
                EInkDropdownBar(
                    label = stringResource(R.string.category_label),
                    value = selectedCategory?.name ?: stringResource(R.string.source_none_selected),
                    count = categories.size,
                    expanded = categoryExpanded,
                    onClick = {
                        categoryExpanded = !categoryExpanded
                        if (categoryExpanded) cloudExpanded = false
                    },
                )
                if (categoryExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 2.dp),
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            categories.forEach { category ->
                                EInkChip(
                                    text = category.name,
                                    selected = selectedCategory?.url == category.url,
                                    onClick = { chooseCategory(selectedSource, category) },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    EInkHairline()
                }
            } else if (selectedSource != null) {
                Text(
                    text = noCategories,
                    color = c.muted,
                    style = EInkType.caption,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (busy) {
                        loadingText
                    } else {
                        val title = if (exploreMode) selectedCategory?.name ?: stringResource(R.string.discover) else stringResource(R.string.search)
                        "$title · ${results.size}"
                    },
                    color = c.muted,
                    style = EInkType.section,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            EInkHairline()

            if (message.isNotBlank()) {
                Text(
                    text = message,
                    color = c.muted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(DISCOVER_COLUMNS),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 20.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(results, key = { _, it -> it.url }) { index, item ->
                    SearchResultTile(
                        item = item,
                        index = index,
                        onClick = { openItem(item) },
                    )
                }
                val moreSource = selectedSource
                val moreCategory = selectedCategory
                if (exploreMode && moreSource != null && moreCategory != null) {
                    item(span = { GridItemSpan(DISCOVER_COLUMNS) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (moreAvailable) {
                                EInkMiniButton(
                                    text = if (busy) loadingText else stringResource(R.string.load_more),
                                    onClick = {
                                        if (!busy) {
                                            scope.launch {
                                                loadExplore(moreSource, moreCategory, pageNo + 1, append = true)
                                            }
                                        }
                                    },
                                )
                            } else if (results.isNotEmpty()) {
                                Text(text = noMore, color = c.muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (!busy && results.isEmpty() && message.isBlank() && enabledSources.isNotEmpty()) {
                    item(span = { GridItemSpan(DISCOVER_COLUMNS) }) {
                        EInkEmpty(
                            icon = EInkIconType.DISCOVER,
                            title = emptyResult,
                            hint = noResultHint,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EInkDropdownBar(
    label: String,
    value: String,
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp)
            .border(1.dp, c.hairline)
            .eInkClickable(onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = c.muted,
            fontSize = 11.sp,
            letterSpacing = 0.3.sp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            color = c.fg,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "$count",
            color = c.muted,
            fontSize = 11.sp,
        )
        Spacer(Modifier.width(8.dp))
        EInkIcon(
            type = if (expanded) EInkIconType.CHEVRON_DOWN else EInkIconType.CHEVRON_RIGHT,
            iconSize = 14.dp,
            color = c.muted,
            strokeWidth = 1.4.dp,
        )
    }
}

@Composable
private fun SearchResultTile(
    item: SearchResult,
    index: Int,
    onClick: () -> Unit,
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .eInkClickable(onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .border(1.dp, c.hairline),
        ) {
            if (item.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                EInkCover(
                    title = item.title,
                    author = item.author,
                    source = item.sourceName,
                    index = index,
                    modifier = Modifier.fillMaxSize(),
                    compact = true,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            color = c.fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
        )
        val subtitle = listOf(item.author, item.sourceName)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                color = c.muted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
