package com.starreader.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.MainActivity
import com.starreader.app.R
import com.starreader.app.core.BookParser
import com.starreader.app.data.Store
import com.starreader.app.model.Book
import com.starreader.app.model.BookType
import kotlinx.coroutines.launch

@Composable
fun StarReaderApp(activity: MainActivity) {
    EInkTheme(invert = Store.state.settings.invert) {
        StarReaderContent(activity)
    }
}

@Composable
private fun StarReaderContent(activity: MainActivity) {
    @Suppress("UNUSED_VARIABLE")
    val version = Store.version
    val c = LocalEInkColors.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf("bookshelf") }
    var overlay by remember { mutableStateOf<String?>(null) }
    var readerBook by remember { mutableStateOf<Book?>(null) }
    var mangaBook by remember { mutableStateOf<Book?>(null) }
    var audioBook by remember { mutableStateOf<Book?>(null) }
    var error by remember { mutableStateOf("") }

    val importBooks = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        scope.launch {
            for (uri in uris) {
                runCatching {
                    val name = BookParser.displayName(activity, uri)
                    BookParser.importUri(activity, uri, name)
                }.onSuccess { book ->
                    if (book != null) Store.addBook(book)
                }.onFailure { error = it.message ?: activity.getString(R.string.error_load) }
            }
        }
    }

    val importManga = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                BookParser.importMangaPages(activity, uris, activity.getString(R.string.manga))
            }.onSuccess { Store.addBook(it) }
                .onFailure { error = it.message ?: activity.getString(R.string.error_load) }
        }
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        readerBook != null -> ReaderScreen(
                            activity = activity,
                            book = readerBook!!,
                            onBack = { readerBook = null },
                            onOpenAudio = { book ->
                                readerBook = null
                                audioBook = book
                            },
                        )

                        mangaBook != null -> MangaScreen(
                            book = mangaBook!!,
                            onBack = { mangaBook = null },
                        )

                        audioBook != null -> AudioScreen(
                            book = audioBook!!,
                            onBack = { audioBook = null },
                        )

                        overlay == "settings" -> SettingsScreen(activity) { overlay = null }
                        overlay == "sources" -> SourcesScreen { overlay = null }
                        overlay == "replace" -> ReplaceRulesScreen { overlay = null }
                        overlay == "record" -> RecordScreen { overlay = null }
                        overlay == "about" -> AboutScreen { overlay = null }

                        tab == "bookshelf" -> BookshelfScreen(
                            onOpenBook = { book ->
                                when (book.type) {
                                    BookType.MANGA -> mangaBook = book
                                    else -> readerBook = book
                                }
                            },
                            onImportBooks = {
                                importBooks.launch(arrayOf("text/*", "application/epub+zip", "application/octet-stream"))
                            },
                            onImportManga = { importManga.launch(arrayOf("image/*")) },
                        )

                        tab == "discover" -> DiscoverScreen(
                            onOpenOnlineBook = { book -> readerBook = book },
                            onManageSources = { overlay = "sources" },
                        )
                        else -> MyScreen { target -> overlay = target }
                    }
                }

                if (readerBook == null && mangaBook == null && audioBook == null && overlay == null) {
                    EInkDivider()
                    Row(
                        Modifier.fillMaxWidth().height(50.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val items = listOf(
                            "bookshelf" to R.string.bookshelf,
                            "discover" to R.string.discover,
                            "my" to R.string.my,
                        )
                        items.forEach { (key, label) ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .background(if (tab == key) c.fg else c.bg)
                                    .eInkClickable { tab = key },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    stringResource(label),
                                    color = if (tab == key) c.bg else c.fg,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            }
            if (error.isNotBlank()) {
                EInkDialog(stringResource(R.string.error_load), onDismiss = { error = "" }) {
                    Text(error, color = c.fg, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    EInkButton(stringResource(R.string.ok), onClick = { error = "" })
                }
            }
    }
}
