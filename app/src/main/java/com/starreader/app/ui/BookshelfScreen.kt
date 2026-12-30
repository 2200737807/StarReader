package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
    @Suppress("UNUSED_VARIABLE")
    val version = Store.version
    val state = Store.state
    val c = LocalEInkColors.current

    var query by remember { mutableStateOf("") }
    var menuBook by remember { mutableStateOf<Book?>(null) }

    val visible = state.books.filter { book ->
        val groupOk = when (state.settings.group) {
            "unread" -> !book.finished
            "read" -> book.finished
            else -> true
        }
        val queryOk = query.isBlank() || listOf(book.title, book.author, book.note)
            .any { it.contains(query, ignoreCase = true) }
        groupOk && queryOk
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val wide = maxWidth >= 600.dp
        val layout = state.settings.shelfLayout
        val columns = when (layout) {
            "compact" -> if (wide) 4 else 3
            "grid" -> if (wide) 3 else 2
            else -> if (wide) 2 else 1
        }

        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.bookshelf),
                    color = c.fg,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                EInkButton(stringResource(R.string.import_book), onImportBooks)
                Spacer(Modifier.width(6.dp))
                EInkButton(stringResource(R.string.manga), onImportManga)
            }
            EInkDivider()
            EInkField(query, { query = it }, stringResource(R.string.search), modifier = Modifier.padding(8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                val groups = listOf("all" to R.string.group_all, "unread" to R.string.group_unread, "read" to R.string.group_read)
                groups.forEach { (key, label) ->
                    EInkChip(stringResource(label), state.settings.group == key) {
                        Store.updateSettings { it.copy(group = key) }
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.weight(1f))
                val layouts = listOf("list" to R.string.layout_list, "grid" to R.string.layout_grid, "compact" to R.string.layout_compact)
                layouts.forEach { (key, label) ->
                    EInkChip(stringResource(label), layout == key) {
                        Store.updateSettings { it.copy(shelfLayout = key) }
                    }
                    Spacer(Modifier.width(4.dp))
                }
            }
            EInkDivider()

            if (visible.isEmpty()) {
                Text(
                    stringResource(R.string.no_books),
                    color = c.muted,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(visible, key = { it.id }) { book ->
                        BookCell(
                            book = book,
                            compact = layout == "compact",
                            grid = layout != "list",
                            onOpen = { onOpenBook(book) },
                            onMenu = { menuBook = book },
                        )
                    }
                }
            }
        }
    }

    menuBook?.let { book ->
        BookMenuDialog(
            book = book,
            onDismiss = { menuBook = null },
            onOpen = { onOpenBook(book); menuBook = null },
        )
    }
}

@Composable
private fun BookCell(
    book: Book,
    compact: Boolean,
    grid: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
) {
    val c = LocalEInkColors.current
    val percent = if (book.chapters.isEmpty()) 0 else
        ((book.chapterIndex + 1) * 100 / book.chapters.size)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, c.line, RoundedCornerShape(0.dp))
            .eInkClickable(onOpen)
            .padding(if (compact) 6.dp else 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                book.title,
                color = c.fg,
                fontSize = if (compact) 13.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "[...]",
                color = c.fg,
                fontSize = 13.sp,
                modifier = Modifier.eInkClickable(onMenu).padding(start = 6.dp),
            )
        }
        if (!compact) {
            Text(
                "${book.author} · ${book.sourceName}",
                color = c.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${stringResource(R.string.progress)} $percent%${if (book.finished) " [x]" else ""}${if (book.note.isNotBlank()) " [${stringResource(R.string.note)}]" else ""}",
                color = c.muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
        if (!grid) {
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(c.line),
            )
        }
    }
}

@Composable
private fun BookMenuDialog(
    book: Book,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
) {
    var note by remember { mutableStateOf(book.note) }
    EInkDialog(title = book.title, onDismiss = onDismiss) {
        EInkField(note, { note = it }, stringResource(R.string.note), singleLine = false)
        Spacer(Modifier.height(10.dp))
        Row {
            EInkButton(stringResource(R.string.save), onClick = {
                book.note = note
                Store.updateBook(book)
                onDismiss()
            })
            Spacer(Modifier.width(6.dp))
            EInkButton(if (book.finished) stringResource(R.string.group_unread) else stringResource(R.string.group_read), onClick = {
                book.finished = !book.finished
                Store.updateBook(book)
                onDismiss()
            })
        }
        Spacer(Modifier.height(8.dp))
        Row {
            EInkButton(stringResource(R.string.read), onOpen)
            Spacer(Modifier.width(6.dp))
            EInkButton(stringResource(R.string.delete), onClick = {
                Store.deleteBook(book.id)
                onDismiss()
            })
            Spacer(Modifier.weight(1f))
            EInkButton(stringResource(R.string.close), onDismiss)
        }
    }
}
