package com.starreader.app.ui

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.delay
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
    val version = Store.version
    val settings = Store.state.settings
    var page by remember(book.id) {
        mutableIntStateOf(book.pageProgress.coerceIn(0, book.chapters.lastIndex.coerceAtLeast(0)))
    }
    var dual by remember { mutableStateOf(false) }
    var rtl by remember { mutableStateOf(false) }
    var fill by remember { mutableStateOf(false) }
    val binarize = settings.binarize
    val spreads = remember(book.chapters, dual) {
        if (dual) book.chapters.chunked(2) else book.chapters.map { listOf(it) }
    }
    val filter = if (binarize) ColorFilter.colorMatrix(highContrastMatrix) else null

    fun go(target: Int) {
        page = target.coerceIn(0, spreads.lastIndex.coerceAtLeast(0))
        book.pageProgress = page
        Store.updateBook(book)
    }

    EInkScreen(
        title = book.title,
        onBack = onBack,
        eyebrow = "STAR READER · COMIC",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EInkMiniButton(
                text = stringResource(R.string.manga_dual),
                onClick = {
                    dual = !dual
                    page = 0
                    go(0)
                },
                selected = dual,
            )
            Spacer(Modifier.width(6.dp))
            EInkMiniButton(
                text = stringResource(R.string.manga_binarize),
                onClick = { Store.updateSettings { it.copy(binarize = !it.binarize) } },
                selected = binarize,
            )
            Spacer(Modifier.width(6.dp))
            EInkMiniButton(
                text = stringResource(R.string.manga_rtl),
                onClick = { rtl = !rtl },
                selected = rtl,
            )
            Spacer(Modifier.width(6.dp))
            EInkMiniButton(
                text = stringResource(R.string.manga_fill),
                onClick = { fill = !fill },
                selected = fill,
            )
        }
        EInkDivider()

        if (book.chapters.isEmpty()) {
            EInkEmpty(icon = EInkIconType.GRID, title = stringResource(R.string.no_books))
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(c.bg),
            ) {
                val current = spreads.getOrNull(page).orEmpty().let { if (rtl) it.reversed() else it }
                Row(Modifier.fillMaxSize()) {
                    current.forEach { chapter ->
                        AsyncImage(
                            model = chapter.url,
                            contentDescription = chapter.title,
                            contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
                            colorFilter = filter,
                            modifier = Modifier.weight(1f).fillMaxSize(),
                        )
                    }
                }
                Row(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .eInkClickable { go(if (rtl) page + 1 else page - 1) },
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .eInkClickable { go(if (rtl) page - 1 else page + 1) },
                    )
                }
            }
            EInkDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EInkIconButton(
                    icon = EInkIconType.BACK,
                    onClick = { go(if (rtl) page + 1 else page - 1) },
                    size = 34.dp,
                )
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(
                        text = "${page + 1} / ${spreads.size}",
                        color = c.muted,
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    EInkProgress((page + 1).toFloat() / spreads.size)
                }
                EInkIconButton(
                    icon = EInkIconType.CHEVRON_RIGHT,
                    onClick = { go(if (rtl) page - 1 else page + 1) },
                    size = 34.dp,
                )
            }
        }
    }
}

@Composable
fun AudioScreen(book: Book, onBack: () -> Unit) {
    val context = LocalContext.current
    val c = LocalEInkColors.current
    val settings = Store.state.settings
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ready by remember { mutableStateOf(false) }
    var chapterIndex by remember(book.id) {
        mutableIntStateOf(book.chapterIndex.coerceIn(0, book.chapters.lastIndex.coerceAtLeast(0)))
    }
    var text by remember { mutableStateOf("") }
    var textChapter by remember { mutableIntStateOf(-1) }
    var speaking by remember { mutableStateOf(false) }
    var rate by remember { mutableFloatStateOf(1.0f) }
    var autoNext by remember { mutableStateOf(true) }
    var sleepUntil by remember { mutableLongStateOf(0L) }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status -> ready = status == TextToSpeech.SUCCESS }
        val locale = when (settings.language) {
            "zh" -> Locale.SIMPLIFIED_CHINESE
            "ja" -> Locale.JAPANESE
            "ko" -> Locale.KOREAN
            "en" -> Locale.ENGLISH
            else -> Locale.getDefault()
        }
        engine.setLanguage(locale)
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
        }
    }

    LaunchedEffect(book.id, chapterIndex) {
        textChapter = -1
        val chapter = book.chapters.getOrNull(chapterIndex)
        text = if (chapter == null) "" else runCatching {
            if (book.type == BookType.ONLINE) {
                val source = Store.state.sources.firstOrNull { it.url == book.sourceUrl }
                if (source != null) SourceEngine.chapterContent(source, chapter.url) else ""
            } else {
                BookParser.chapterText(book, chapterIndex)
            }
        }.getOrDefault("")
        textChapter = chapterIndex
    }

    LaunchedEffect(ready, chapterIndex, text, textChapter, speaking) {
        if (ready && speaking && text.isNotBlank() && textChapter == chapterIndex) {
            val engine = tts ?: return@LaunchedEffect
            engine.setSpeechRate(rate)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "starreader-$chapterIndex")
            book.chapterIndex = chapterIndex
            Store.updateBook(book)
        }
    }

    LaunchedEffect(speaking, ready, autoNext, chapterIndex, textChapter) {
        if (!speaking || !ready) return@LaunchedEffect
        delay(1200)
        while (speaking) {
            val engine = tts
            if (engine != null && !engine.isSpeaking && text.isNotBlank() && textChapter == chapterIndex) {
                if (autoNext && chapterIndex + 1 < book.chapters.size) {
                    chapterIndex++
                } else {
                    speaking = false
                }
                return@LaunchedEffect
            }
            delay(600)
        }
    }

    LaunchedEffect(sleepUntil) {
        if (sleepUntil > 0L) {
            while (System.currentTimeMillis() < sleepUntil) {
                delay(500)
            }
            tts?.stop()
            speaking = false
            sleepUntil = 0L
        }
    }

    EInkScreen(
        title = book.title,
        onBack = onBack,
        eyebrow = "STAR READER · AUDIO",
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = book.chapters.getOrNull(chapterIndex)?.title.orEmpty(),
                color = c.fg,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${chapterIndex + 1} / ${book.chapters.size.coerceAtLeast(1)}",
                color = c.muted,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, c.hairline, RoundedCornerShape(0.dp))
                    .padding(12.dp),
            ) {
                Text(
                    text = text.take(1200),
                    color = c.muted,
                    fontSize = 13.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                EInkIconButton(
                    icon = EInkIconType.BACK,
                    onClick = {
                        if (chapterIndex > 0) {
                            chapterIndex--
                            tts?.stop()
                        }
                    },
                    size = 44.dp,
                )
                Spacer(Modifier.width(18.dp))
                EInkIconButton(
                    icon = if (speaking) EInkIconType.PAUSE else EInkIconType.PLAY,
                    onClick = {
                        if (speaking) {
                            speaking = false
                            tts?.stop()
                        } else if (text.isNotBlank()) {
                            speaking = true
                        }
                    },
                    filled = true,
                    size = 56.dp,
                )
                Spacer(Modifier.width(18.dp))
                EInkIconButton(
                    icon = EInkIconType.CHEVRON_RIGHT,
                    onClick = {
                        if (chapterIndex + 1 < book.chapters.size) {
                            chapterIndex++
                            tts?.stop()
                        }
                    },
                    size = 44.dp,
                )
            }
            Spacer(Modifier.height(12.dp))
            EInkHairline()
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.audio_rate),
                    color = c.muted,
                    style = EInkType.caption,
                    modifier = Modifier.width(52.dp),
                )
                listOf(0.8f, 1.0f, 1.2f, 1.5f).forEach { value ->
                    EInkChip(value.toString(), rate == value) { rate = value }
                    Spacer(Modifier.width(6.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.audio_sleep),
                    color = c.muted,
                    style = EInkType.caption,
                    modifier = Modifier.width(52.dp),
                )
                EInkChip(stringResource(R.string.audio_sleep_off), sleepUntil == 0L) { sleepUntil = 0L }
                Spacer(Modifier.width(6.dp))
                listOf(5, 15, 30).forEach { minutes ->
                    val active = sleepUntil > 0L && sleepUntil - System.currentTimeMillis() in 1..(minutes * 60_000L + 1500L)
                    EInkChip(
                        text = stringResource(R.string.audio_minutes, minutes),
                        selected = active,
                        onClick = { sleepUntil = System.currentTimeMillis() + minutes * 60_000L },
                    )
                    Spacer(Modifier.width(6.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            EInkCheckRow(
                title = stringResource(R.string.audio_auto_next),
                checked = autoNext,
                onCheckedChange = { autoNext = it },
            )
            if (!ready) {
                EInkLabel(stringResource(R.string.error_load))
            }
        }
    }
}
