package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.R
import com.starreader.app.core.SearchResult
import com.starreader.app.core.SourceEngine
import com.starreader.app.data.Store
import com.starreader.app.model.Book
import com.starreader.app.model.BookType
import java.util.UUID

@Composable
fun DiscoverScreen(
    onOpenOnlineBook: (Book) -> Unit,
) {
    @Suppress("UNUSED_VARIABLE")
    val version = Store.version
    val c = LocalEInkColors.current
    val sources = Store.state.sources.filter { it.enabled }

    var keyword by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val noSources = stringResource(R.string.no_sources)
    val emptyResult = stringResource(R.string.discover_empty)
    val loadError = stringResource(R.string.error_load)

    suspend fun runSearch(term: String) {
        if (sources.isEmpty()) {
            message = noSources
            return
        }
        busy = true
        message = ""
        val found = mutableListOf<SearchResult>()
        val errors = mutableListOf<String>()
        for (source in sources) {
            runCatching {
                if (term.isBlank()) SourceEngine.discover(source) else SourceEngine.search(source, term)
            }.onSuccess { found.addAll(it) }.onFailure { errors.add("${source.name}: ${it.message}") }
        }
        results = found.distinctBy { it.url }
        message = errors.firstOrNull() ?: if (results.isEmpty()) emptyResult else ""
        busy = false
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Text(
            stringResource(R.string.discover),
            color = c.fg,
            fontSize = 20.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
        EInkDivider()
        EInkField(keyword, { keyword = it }, stringResource(R.string.discover_search_hint),
            modifier = Modifier.padding(8.dp))
        Row(Modifier.padding(horizontal = 8.dp)) {
            EInkButton(stringResource(R.string.search), onClick = { scope.launch { runSearch(keyword) } })
            Spacer(Modifier.width(6.dp))
            EInkButton(stringResource(R.string.discover), onClick = { scope.launch { runSearch("") } })
        }
        Spacer(Modifier.height(6.dp))
        EInkDivider()
        if (busy) {
            Text("...", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        }
        if (message.isNotBlank()) {
            Text(message, color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(results, key = { it.url }) { item ->
                EInkRow(
                    title = item.title,
                    subtitle = "${item.author} · ${item.sourceName}",
                    onClick = {
                        scope.launch {
                            runCatching {
                                val source = sources.first { it.name == item.sourceName }
                                val chapters = SourceEngine.chapters(source, item.url)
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
