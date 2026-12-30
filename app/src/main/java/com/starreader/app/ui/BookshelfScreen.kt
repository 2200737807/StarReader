package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.starreader.app.R
import com.starreader.app.data.Store
import com.starreader.app.model.Book

@Composable
fun BookshelfScreen(
    onOpenBook: (Book) -> Unit,
    onImportBooks: () -> Unit,
    onImportManga: () -> Unit,
) {
    val version = Store.version
    val state = Store.state
    val c = LocalEInkColors.current

    var query by remember { mutableStateOf("") }
    var menuBook by remember { mutableStateOf<Book?>(null) }
    var sortOpen by remember { mutableStateOf(false) }

    val settings = state.settings
    val allCount = state.books.size
    val unreadCount = state.books.count { !it.finished }
    val readCount = state.books.count { it.finished }

    val visible = state.books
        .filter { book ->
            val groupOk = when (settings.group) {
                "unread" -> !book.finished
                "read" -> book.finished
                else -> true
            }
            val queryOk = query.isBlank() || listOf(book.title, book.author, book.note)
                .any { it.contains(query, ignoreCase = true) }
            groupOk && queryOk
        }
        .let { list ->
            when (settings.shelfSort) {
                "added" -> list.sortedByDescending { it.addedAt }
                "title" -> list.sortedBy { it.title.lowercase() }
                "progress" -> list.sortedByDescending { progressOf(it) }
                else -> list.sortedWith(
                    compareByDescending<Book> { it.lastReadAt }.thenByDescending { it.addedAt },
                )
            }
        }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val wide = maxWidth >= 600.dp
        val layout = settings.shelfLayout
        val columns = when (layout) {
            "compact" -> if (wide) 5 else 3
            "grid" -> if (wide) 3 else 2
            else -> 1
        }

        Column(Modifier.fillMaxSize()) {
            EInkMainHeader(
                eyebrow = "STAR READER · 01",
                title = stringResource(R.string.bookshelf),
                subtitle = stringResource(R.string.book_count, allCount, readCount),
                actions = {
                    EInkMiniButton(stringResource(R.string.import_book), onClick = onImportBooks)
                    Spacer(Modifier.width(6.dp))
                    EInkMiniButton(stringResource(R.string.manga), onClick = onImportManga)
                },
            )

            EInkField(
                value = query,
                onValueChange = { query = it },
                label = stringResource(R.string.search),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val groups = listOf(
                        Triple("all", R.string.group_all, allCount),
                        Triple("unread", R.string.group_unread, unreadCount),
                        Triple("read", R.string.group_read, readCount),
                    )
                    groups.forEach { (key, label, count) ->
                        EInkChip(
                            text = "${stringResource(label)} $count",
                            selected = settings.group == key,
                            onClick = { Store.updateSettings { it.copy(group = key) } },
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Spacer(Modifier.width(6.dp))
                EInkIconButton(
                    icon = EInkIconType.SORT,
                    onClick = { sortOpen = true },
                    size = 34.dp,
                )
                Spacer(Modifier.width(4.dp))
                EInkIconButton(
                    icon = EInkIconType.LIST,
                    onClick = { Store.updateSettings { it.copy(shelfLayout = "list") } },
                    selected = layout == "list",
                    size = 34.dp,
                )
                Spacer(Modifier.width(4.dp))
                EInkIconButton(
                    icon = EInkIconType.GRID,
                    onClick = { Store.updateSettings { it.copy(shelfLayout = "grid") } },
                    selected = layout == "grid",
                    size = 34.dp,
                )
                Spacer(Modifier.width(4.dp))
                EInkIconButton(
                    icon = EInkIconType.TEXT,
                    onClick = { Store.updateSettings { it.copy(shelfLayout = "compact") } },
                    selected = layout == "compact",
                    size = 34.dp,
                )
            }
            Spacer(Modifier.height(8.dp))
            EInkDivider()

            if (visible.isEmpty()) {
                if (allCount == 0) {
                    EInkEmpty(
                        icon = EInkIconType.SHELF,
                        title = stringResource(R.string.no_books),
                        hint = stringResource(R.string.hint_import),
                        actionText = stringResource(R.string.import_book),
                        onAction = onImportBooks,
                    )
                } else {
                    EInkEmpty(
                        icon = EInkIconType.SEARCH,
                        title = stringResource(R.string.no_match),
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(visible, key = { _, book -> book.id }) { index, book ->
                        if (layout == "list") {
                            BookListRow(
                                book = book,
                                index = index,
                                onOpen = { onOpenBook(book) },
                                onMenu = { menuBook = book },
                            )
                        } else {
                            BookGridCell(
                                book = book,
                                index = index,
                                compact = layout == "compact",
                                onOpen = { onOpenBook(book) },
                                onMenu = { menuBook = book },
                            )
                        }
                    }
                }
            }
        }
    }

    if (sortOpen) {
        EInkDialog(stringResource(R.string.sort), onDismiss = { sortOpen = false }) {
            val options = listOf(
                "recent" to R.string.sort_recent,
                "added" to R.string.sort_added,
                "title" to R.string.sort_title,
                "progress" to R.string.sort_progress,
            )
            options.forEach { (key, label) ->
                EInkRow(
                    title = stringResource(label),
                    onClick = {
                        Store.updateSettings { it.copy(shelfSort = key) }
                        sortOpen = false
                    },
                    trailing = {
                        if (settings.shelfSort == key) {
                            EInkIcon(EInkIconType.CHECK, iconSize = 16.dp, color = c.fg)
                        }
                    },
                )
            }
        }
    }

    menuBook?.let { book ->
        BookMenuDialog(
            book = book,
            onDismiss = { menuBook = null },
            onOpen = {
                onOpenBook(book)
                menuBook = null
            },
        )
    }
}

private fun progressOf(book: Book): Float =
    if (book.chapters.isEmpty()) 0f
    else ((book.chapterIndex + 1).toFloat() / book.chapters.size).coerceIn(0f, 1f)

@Composable
private fun BookListRow(
    book: Book,
    index: Int,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
) {
    val c = LocalEInkColors.current
    val progress = progressOf(book)
    val percent = (progress * 100).toInt()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .eInkClickable(onOpen)
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EInkCover(
            title = book.title,
            author = book.author,
            source = book.sourceName,
            index = index,
            modifier = Modifier.width(46.dp).height(62.dp),
            compact = true,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = book.title,
                    color = c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (book.finished) {
                    Spacer(Modifier.width(6.dp))
                    EInkTag(stringResource(R.string.group_read), active = false)
                }
                if (book.note.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    EInkTag(stringResource(R.string.note), active = false)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = listOf(book.author, book.sourceName).filter { it.isNotBlank() }.joinToString(" · "),
                color = c.muted,
                style = EInkType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            EInkProgress(progress)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$percent%",
                    color = c.fg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (book.chapters.isEmpty()) "" else "${book.chapterIndex + 1}/${book.chapters.size}",
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        EInkIconButton(icon = EInkIconType.MORE, onClick = onMenu, size = 32.dp)
    }
    EInkHairline()
}

@Composable
private fun BookGridCell(
    book: Book,
    index: Int,
    compact: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
) {
    val c = LocalEInkColors.current
    val progress = progressOf(book)
    Column(
        modifier = Modifier
            .padding(6.dp)
            .eInkClickable(onOpen),
    ) {
        Box {
            EInkCover(
                title = book.title,
                author = book.author,
                source = book.sourceName,
                index = index,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.72f),
                compact = compact,
            )
            if (book.finished) {
                EInkTag(
                    text = stringResource(R.string.group_read),
                    active = true,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = book.title,
                color = c.fg,
                fontSize = if (compact) 12.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            EInkIconButton(icon = EInkIconType.MORE, onClick = onMenu, size = 24.dp)
        }
        if (!compact) {
            Text(
                text = book.author.ifBlank { book.sourceName },
                color = c.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
        } else {
            Spacer(Modifier.height(3.dp))
        }
        EInkProgress(progress)
    }
}

@Composable
private fun BookMenuDialog(
    book: Book,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = LocalEInkColors.current
    var note by remember(book.id) { mutableStateOf(book.note) }
    var confirmDelete by remember(book.id) { mutableStateOf(false) }
    val percent = (progressOf(book) * 100).toInt()

    EInkDialog(title = book.title, onDismiss = onDismiss) {
        if (confirmDelete) {
            Text(
                text = stringResource(R.string.confirm_delete_book),
                color = c.fg,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.delete),
                    onClick = {
                        Store.deleteBook(book.id)
                        onDismiss()
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { confirmDelete = false })
            }
        } else {
            Text(
                text = listOf(book.author, book.sourceName).filter { it.isNotBlank() }.joinToString(" · "),
                color = c.muted,
                style = EInkType.caption,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${stringResource(R.string.progress)} $percent%",
                    color = c.fg,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                if (book.chapters.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.chapters_count, book.chapters.size),
                        color = c.muted,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            EInkProgress(progressOf(book))
            Spacer(Modifier.height(12.dp))
            EInkField(
                value = note,
                onValueChange = { note = it },
                label = stringResource(R.string.note),
                singleLine = false,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                EInkButton(
                    text = stringResource(R.string.save),
                    onClick = {
                        book.note = note
                        Store.updateBook(book)
                        onDismiss()
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(
                    text = stringResource(if (book.finished) R.string.mark_unread else R.string.mark_read),
                    onClick = {
                        book.finished = !book.finished
                        Store.updateBook(book)
                        onDismiss()
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                EInkButton(stringResource(R.string.read), onClick = onOpen)
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.delete), onClick = { confirmDelete = true })
            }
        }
    }
}
