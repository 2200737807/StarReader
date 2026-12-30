package com.starreader.app.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.MainActivity
import com.starreader.app.R
import com.starreader.app.core.BookParser
import com.starreader.app.core.SourceEngine
import com.starreader.app.data.Store
import com.starreader.app.model.Book
import com.starreader.app.model.BookType
import com.starreader.app.model.ReadEvent

@Composable
fun ReaderScreen(
    activity: MainActivity,
    book: Book,
    onBack: () -> Unit,
    onOpenAudio: (Book) -> Unit,
) {
    @Suppress("UNUSED_VARIABLE")
    val version = Store.version
    val c = LocalEInkColors.current
    val settings = Store.state.settings

    var chapterIndex by remember(book.id) { mutableIntStateOf(book.chapterIndex.coerceAtMost(book.chapters.lastIndex.coerceAtLeast(0))) }
    var page by remember(book.id) { mutableIntStateOf(book.pageProgress) }
    var content by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var tocOpen by remember { mutableStateOf(false) }
    var controlOpen by remember { mutableStateOf(true) }
    var lastTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val loadError = stringResource(R.string.error_load)

    LaunchedEffect(book.id, chapterIndex, version) {
        error = ""
        val chapter = book.chapters.getOrNull(chapterIndex)
        if (chapter == null) {
            content = ""
            return@LaunchedEffect
        }
        val result = runCatching {
            if (book.type == BookType.ONLINE) {
                val source = Store.state.sources.firstOrNull { it.url == book.sourceUrl }
                    ?: throw IllegalStateException("Source missing")
                SourceEngine.chapterContent(source, chapter.url)
            } else {
                BookParser.chapterText(book, chapterIndex)
            }
        }
        result.onSuccess { content = it }.onFailure {
            content = ""
            error = it.message ?: loadError
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val fontSize = settings.fontSize
        val lineSpacing = settings.lineSpacing
        val approxLines = (maxHeight.value / (fontSize * 1.6f + lineSpacing)).toInt().coerceAtLeast(6)
        val approxCharsPerLine = (maxWidth.value / (fontSize * 0.62f)).toInt().coerceAtLeast(10)
        val charsPerPage = (approxLines * approxCharsPerLine).coerceIn(180, 2400)
        val pages = remember(content, charsPerPage) {
            if (content.isEmpty()) listOf("") else content.chunked(charsPerPage)
        }

        fun logRead() {
            val now = System.currentTimeMillis()
            val chapter = book.chapters.getOrNull(chapterIndex)
            book.chapterIndex = chapterIndex
            book.pageProgress = page
            book.lastReadAt = now
            if (chapterIndex >= book.chapters.lastIndex && page >= pages.lastIndex.coerceAtLeast(0)) {
                book.finished = true
            }
            Store.updateBook(book)
            Store.recordEvent(
                ReadEvent(
                    timestamp = now,
                    bookId = book.id,
                    bookTitle = book.title,
                    chapterIndex = chapterIndex,
                    chapterTitle = chapter?.title.orEmpty(),
                    durationMs = (now - lastTick).coerceIn(0, 3_600_000),
                ),
            )
            lastTick = now
        }

        fun nextPage() {
            if (page + 1 < pages.size) {
                page++
            } else if (chapterIndex + 1 < book.chapters.size) {
                chapterIndex++
                page = 0
            } else {
                return
            }
            logRead()
        }

        fun prevPage() {
            if (page > 0) {
                page--
            } else if (chapterIndex > 0) {
                chapterIndex--
                page = 0
            } else {
                return
            }
            logRead()
        }

        DisposableEffect(activity) {
            activity.setPageKeyHandler { event ->
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_PAGE_UP,
                    KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_BUTTON_L1,
                    KeyEvent.KEYCODE_BUTTON_1, KeyEvent.KEYCODE_BUTTON_3,
                    -> { prevPage(); true }

                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_PAGE_DOWN,
                    KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_BUTTON_R1,
                    KeyEvent.KEYCODE_BUTTON_2, KeyEvent.KEYCODE_BUTTON_4,
                    -> { nextPage(); true }

                    else -> false
                }
            }
            onDispose { activity.setPageKeyHandler(null) }
        }

        LaunchedEffect(Unit) { logRead() }

        Column(Modifier.fillMaxSize()) {
            if (controlOpen) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("<", color = c.fg, fontSize = 22.sp, modifier = Modifier.eInkClickable(onBack).width(36.dp))
                    Text(
                        book.title,
                        color = c.fg,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(stringResource(R.string.toc), color = c.fg, fontSize = 13.sp,
                        modifier = Modifier.eInkClickable { tocOpen = !tocOpen }.padding(horizontal = 6.dp))
                    Text(stringResource(R.string.audio), color = c.fg, fontSize = 13.sp,
                        modifier = Modifier.eInkClickable { onOpenAudio(book) }.padding(horizontal = 6.dp))
                }
                EInkDivider()
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Text(
                        book.chapters.getOrNull(chapterIndex)?.title.orEmpty(),
                        color = c.fg,
                        fontSize = (fontSize + 2).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = error.ifBlank { pages.getOrNull(page).orEmpty() },
                        color = c.fg,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * 1.5f + lineSpacing).sp,
                    )
                }
                Row(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .eInkClickable { prevPage() },
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .eInkClickable { nextPage() },
                    )
                }
            }

            EInkDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.prev_page), color = c.fg, fontSize = 13.sp,
                    modifier = Modifier.eInkClickable { prevPage() }.padding(end = 8.dp))
                Text(
                    "${chapterIndex + 1}/${book.chapters.size} · ${page + 1}/${pages.size}",
                    color = c.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Text("A-", color = c.fg, fontSize = 13.sp,
                    modifier = Modifier.eInkClickable {
                        Store.updateSettings { it.copy(fontSize = (it.fontSize - 2).coerceIn(12, 34)) }
                    }.padding(end = 6.dp))
                Text("A+", color = c.fg, fontSize = 13.sp,
                    modifier = Modifier.eInkClickable {
                        Store.updateSettings { it.copy(fontSize = (it.fontSize + 2).coerceIn(12, 34)) }
                    }.padding(end = 6.dp))
                Text(
                    if (book.chapterIndex in book.bookmarks) "BM*" else "BM",
                    color = c.fg,
                    fontSize = 12.sp,
                    modifier = Modifier.eInkClickable {
                        if (book.chapterIndex in book.bookmarks) book.bookmarks.remove(chapterIndex)
                        else book.bookmarks.add(chapterIndex)
                        Store.updateBook(book)
                    }.padding(end = 8.dp),
                )
                Text(stringResource(R.string.next_page), color = c.fg, fontSize = 13.sp,
                    modifier = Modifier.eInkClickable { nextPage() })
            }
        }

        if (tocOpen) {
            EInkDialog(stringResource(R.string.toc), onDismiss = { tocOpen = false }) {
                LazyColumn(Modifier.height(420.dp)) {
                    itemsIndexed(book.chapters) { index, chapter ->
                        EInkRow(
                            title = chapter.title,
                            subtitle = if (index == chapterIndex) stringResource(R.string.read) else null,
                            onClick = {
                                chapterIndex = index
                                page = 0
                                tocOpen = false
                                logRead()
                            },
                        )
                    }
                }
            }
        }
    }
}
