package com.starreader.app.ui

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.starreader.app.R
import com.starreader.app.core.BookParser
import com.starreader.app.core.SourceEngine
import com.starreader.app.data.Store
import com.starreader.app.model.Book
import com.starreader.app.model.BookType
import kotlinx.coroutines.launch
import java.util.Locale

private val highContrastMatrix = ColorMatrix(
    floatArrayOf(
        1.5f, 0f, 0f, 0f, -0.25f,
        0f, 1.5f, 0f, 0f, -0.25f,
        0f, 0f, 1.5f, 0f, -0.25f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

@Composable
fun MangaScreen(book: Book, onBack: () -> Unit) {
    val c = LocalEInkColors.current
    var page by remember(book.id) { mutableIntStateOf(book.pageProgress) }
    var dual by remember { mutableStateOf(false) }
    var binarize by remember(book.id) { mutableStateOf(Store.state.settings.binarize) }
    val spreads = remember(book.chapters, dual) {
        if (dual) book.chapters.chunked(2) else book.chapters.map { listOf(it) }
    }
    val filter = if (binarize) ColorFilter.colorMatrix(highContrastMatrix) else null

    EInkScreen(book.title, onBack, actions = {
        Text(stringResource(R.string.manga_dual), color = c.fg, fontSize = 12.sp,
            modifier = Modifier.eInkClickable { dual = !dual }.padding(horizontal = 4.dp))
        Text(stringResource(R.string.manga_binarize), color = c.fg, fontSize = 12.sp,
            modifier = Modifier.eInkClickable { binarize = !binarize }.padding(horizontal = 4.dp))
    }) {
        Row(
            Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.prev_page), color = c.fg, fontSize = 13.sp,
                modifier = Modifier.eInkClickable {
                    if (page > 0) page--
                    book.pageProgress = page
                    Store.updateBook(book)
                }.padding(end = 10.dp))
            Text("${page + 1}/${spreads.size}", color = c.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.next_page), color = c.fg, fontSize = 13.sp,
                modifier = Modifier.eInkClickable {
                    if (page + 1 < spreads.size) page++
                    book.pageProgress = page
                    Store.updateBook(book)
                })
        }
        EInkDivider()
        Box(Modifier.fillMaxSize().background(c.bg)) {
            val current = spreads.getOrNull(page).orEmpty()
            Row(Modifier.fillMaxSize()) {
                current.forEach { chapter ->
                    AsyncImage(
                        model = chapter.url,
                        contentDescription = chapter.title,
                        contentScale = ContentScale.Fit,
                        colorFilter = filter,
                        modifier = Modifier.weight(1f).fillMaxSize(),
                    )
                }
            }
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxSize().eInkClickable {
                    if (page > 0) page--
                    book.pageProgress = page
                    Store.updateBook(book)
                })
                Box(Modifier.weight(1f).fillMaxSize().eInkClickable {
                    if (page + 1 < spreads.size) page++
                    book.pageProgress = page
                    Store.updateBook(book)
                })
            }
        }
    }
}

@Composable
fun AudioScreen(book: Book, onBack: () -> Unit) {
    val context = LocalContext.current
    val c = LocalEInkColors.current
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ready by remember { mutableStateOf(false) }
    var chapterIndex by remember(book.id) { mutableIntStateOf(book.chapterIndex) }
    var text by remember { mutableStateOf("") }
    var speaking by remember { mutableStateOf(false) }
    var rate by remember { mutableFloatStateOf(1.0f) }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status -> ready = status == TextToSpeech.SUCCESS }
        engine.setLanguage(Locale.CHINESE)
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
        }
    }

    LaunchedEffect(book.id, chapterIndex) {
        val chapter = book.chapters.getOrNull(chapterIndex)
        text = if (chapter == null) "" else runCatching {
            if (book.type == BookType.ONLINE) {
                val source = Store.state.sources.firstOrNull { it.url == book.sourceUrl }
                if (source != null) SourceEngine.chapterContent(source, chapter.url) else ""
            } else {
                BookParser.chapterText(book, chapterIndex)
            }
        }.getOrDefault("")
    }

    fun speak() {
        val engine = tts ?: return
        if (text.isBlank()) return
        engine.setSpeechRate(rate)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "starreader")
        speaking = true
        book.chapterIndex = chapterIndex
        Store.updateBook(book)
    }

    EInkScreen(book.title, onBack) {
        Text(
            book.chapters.getOrNull(chapterIndex)?.title.orEmpty(),
            color = c.fg,
            fontSize = 15.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp),
        )
        EInkDivider()
        Text(
            text.take(400),
            color = c.muted,
            fontSize = 13.sp,
            modifier = Modifier.padding(12.dp),
        )
        EInkDivider()
        Row(Modifier.padding(12.dp)) {
            EInkButton(stringResource(R.string.prev_page), onClick =  {
                if (chapterIndex > 0) {
                    chapterIndex--
                    speaking = false
                    tts?.stop()
                }
            }
            Spacer(Modifier.width(6.dp))
            EInkButton(stringResource(R.string.audio_play), onClick =  { speak() }
            Spacer(Modifier.width(6.dp))
            EInkButton(stringResource(R.string.audio_pause), onClick =  {
                tts?.stop()
                speaking = false
            }
            Spacer(Modifier.width(6.dp))
            EInkButton(stringResource(R.string.next_page), onClick =  {
                if (chapterIndex + 1 < book.chapters.size) {
                    chapterIndex++
                    speaking = false
                    tts?.stop()
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp)) {
            EInkLabel(stringResource(R.string.audio_rate))
            listOf(0.8f, 1.0f, 1.2f, 1.5f).forEach { value ->
                EInkChip(value.toString(), rate == value) { rate = value }
                Spacer(Modifier.width(4.dp))
            }
        }
        if (!ready) {
            EInkLabel(stringResource(R.string.error_load))
        }
    }
}
