package com.starreader.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.MainActivity
import com.starreader.app.R
import com.starreader.app.core.BookParser
import com.starreader.app.data.Store
import com.starreader.app.model.Book
import com.starreader.app.model.BookType
import kotlinx.coroutines.launch

private data class NavItem(val key: String, val label: Int, val icon: EInkIconType)

private val navItems = listOf(
    NavItem("bookshelf", R.string.bookshelf, EInkIconType.SHELF),
    NavItem("discover", R.string.discover, EInkIconType.DISCOVER),
    NavItem("my", R.string.my, EInkIconType.MY),
)

@Composable
fun StarReaderApp(activity: MainActivity) {
    EInkTheme(invert = Store.state.settings.invert) {
        StarReaderContent(activity)
    }
}

@Composable
private fun StarReaderContent(activity: MainActivity) {
    val version = Store.version
    val c = LocalEInkColors.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf("bookshelf") }
    var overlay by remember { mutableStateOf<String?>(null) }
    var readerBook by remember { mutableStateOf<Book?>(null) }
    var mangaBook by remember { mutableStateOf<Book?>(null) }
    var audioBook by remember { mutableStateOf<Book?>(null) }
    var error by remember { mutableStateOf("") }

    // 系统返回键逐级回退：阅读器/漫画/有声书 → 二级页面 → 非书架 Tab 回到书架
    BackHandler(
        enabled = readerBook != null || mangaBook != null || audioBook != null ||
            overlay != null || tab != "bookshelf",
    ) {
        when {
            readerBook != null -> readerBook = null
            mangaBook != null -> mangaBook = null
            audioBook != null -> audioBook = null
            overlay != null -> overlay = null
            tab != "bookshelf" -> tab = "bookshelf"
        }
    }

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

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val wide = maxWidth >= 840.dp
        val showNav = readerBook == null && mangaBook == null && audioBook == null && overlay == null

        BackHandler(enabled = readerBook != null || mangaBook != null || audioBook != null || overlay != null || tab != "bookshelf") {
            when {
                readerBook != null -> readerBook = null
                mangaBook != null -> mangaBook = null
                audioBook != null -> audioBook = null
                overlay != null -> overlay = null
                tab != "bookshelf" -> tab = "bookshelf"
            }
        }

        val body: @Composable () -> Unit = {
            AppBody(
                activity = activity,
                tab = tab,
                readerBook = readerBook,
                mangaBook = mangaBook,
                audioBook = audioBook,
                overlay = overlay,
                onOpenBook = { book ->
                    when (book.type) {
                        BookType.MANGA -> mangaBook = book
                        else -> readerBook = book
                    }
                },
                onOpenOnlineBook = { book -> readerBook = book },
                onImportBooks = {
                    importBooks.launch(arrayOf("text/*", "application/epub+zip", "application/octet-stream"))
                },
                onImportManga = { importManga.launch(arrayOf("image/*")) },
                onBackReader = { readerBook = null },
                onBackManga = { mangaBook = null },
                onBackAudio = { audioBook = null },
                onOpenAudio = { book ->
                    readerBook = null
                    audioBook = book
                },
                onOverlay = { overlay = it },
                onManageSources = { overlay = "sources" },
            )
        }

        if (wide) {
            Row(Modifier.fillMaxSize()) {
                if (showNav) {
                    NavRail(current = tab, onSelect = { tab = it })
                }
                Box(Modifier.weight(1f).fillMaxHeight()) { body() }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) { body() }
                if (showNav) {
                    EInkDivider()
                    BottomNav(current = tab, onSelect = { tab = it })
                }
            }
        }

        if (error.isNotBlank()) {
            EInkDialog(stringResource(R.string.error_load), onDismiss = { error = "" }) {
                Text(error, color = c.fg, fontSize = 13.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(12.dp))
                EInkButton(stringResource(R.string.ok), onClick = { error = "" })
            }
        }
    }
}

@Composable
private fun AppBody(
    activity: MainActivity,
    tab: String,
    readerBook: Book?,
    mangaBook: Book?,
    audioBook: Book?,
    overlay: String?,
    onOpenBook: (Book) -> Unit,
    onOpenOnlineBook: (Book) -> Unit,
    onImportBooks: () -> Unit,
    onImportManga: () -> Unit,
    onBackReader: () -> Unit,
    onBackManga: () -> Unit,
    onBackAudio: () -> Unit,
    onOpenAudio: (Book) -> Unit,
    onOverlay: (String?) -> Unit,
    onManageSources: () -> Unit,
) {
    when {
        readerBook != null -> ReaderScreen(
            activity = activity,
            book = readerBook,
            onBack = onBackReader,
            onOpenAudio = onOpenAudio,
        )

        mangaBook != null -> MangaScreen(
            book = mangaBook,
            onBack = onBackManga,
        )

        audioBook != null -> AudioScreen(
            book = audioBook,
            onBack = onBackAudio,
        )

        overlay == "settings" -> SettingsScreen(activity) { onOverlay(null) }
        overlay == "sources" -> SourcesScreen { onOverlay(null) }
        overlay == "replace" -> ReplaceRulesScreen { onOverlay(null) }
        overlay == "record" -> RecordScreen { onOverlay(null) }
        overlay == "about" -> AboutScreen { onOverlay(null) }

        tab == "bookshelf" -> BookshelfScreen(
            onOpenBook = onOpenBook,
            onImportBooks = onImportBooks,
            onImportManga = onImportManga,
        )

        tab == "discover" -> DiscoverScreen(
            onOpenOnlineBook = onOpenOnlineBook,
            onManageSources = onManageSources,
        )

        else -> MyScreen { target -> onOverlay(target) }
    }
}

@Composable
private fun BottomNav(current: String, onSelect: (String) -> Unit) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navItems.forEach { item ->
            val active = current == item.key
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .eInkClickable { onSelect(item.key) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Spacer(Modifier.height(8.dp))
                EInkIcon(
                    type = item.icon,
                    color = if (active) c.fg else c.muted,
                    iconSize = 21.dp,
                    strokeWidth = if (active) 1.8.dp else 1.3.dp,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = stringResource(item.label),
                    color = if (active) c.fg else c.muted,
                    fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun NavRail(current: String, onSelect: (String) -> Unit) {
    val c = LocalEInkColors.current
    Row(Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(92.dp)
                .fillMaxHeight()
                .padding(top = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EInkIcon(EInkIconType.STAR, iconSize = 18.dp, color = c.fg)
            Spacer(Modifier.height(7.dp))
            Text("STAR", color = c.muted, style = EInkType.eyebrow)
            Spacer(Modifier.height(30.dp))
            navItems.forEach { item ->
                val active = current == item.key
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .eInkClickable { onSelect(item.key) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (active) {
                        Box(
                            Modifier
                                .align(Alignment.CenterStart)
                                .width(2.dp)
                                .height(28.dp)
                                .background(c.fg),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EInkIcon(
                            type = item.icon,
                            color = if (active) c.fg else c.muted,
                            iconSize = 21.dp,
                            strokeWidth = if (active) 1.8.dp else 1.3.dp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(item.label),
                            color = if (active) c.fg else c.muted,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(c.hairline),
        )
    }
}
