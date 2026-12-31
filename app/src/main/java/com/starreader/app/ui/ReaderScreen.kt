package com.starreader.app.ui

import android.graphics.Typeface
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.MainActivity
import com.starreader.app.R
import com.starreader.app.core.BookParser
import com.starreader.app.core.ChapterCache
import com.starreader.app.core.Pagination
import com.starreader.app.core.SourceEngine
import com.starreader.app.data.Store
import com.starreader.app.model.Book
import com.starreader.app.model.BookType
import com.starreader.app.model.Chapter
import com.starreader.app.model.ReadEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ReaderScreen(
    activity: MainActivity,
    book: Book,
    onBack: () -> Unit,
    onOpenAudio: (Book) -> Unit,
) {
    val version = Store.version
    val c = LocalEInkColors.current
    val settings = Store.state.settings
    val rulesKey = Store.state.rules.joinToString("|") { "${it.enabled}:${it.pattern}=>${it.replacement}" }
    val view = LocalView.current

    var chapterIndex by remember(book.id) {
        mutableIntStateOf(book.chapterIndex.coerceIn(0, book.chapters.lastIndex.coerceAtLeast(0)))
    }
    var page by remember(book.id) { mutableIntStateOf(book.pageProgress) }
    var content by remember(book.id) { mutableStateOf("") }
    var error by remember(book.id) { mutableStateOf("") }
    var loading by remember(book.id) { mutableStateOf(true) }
    var tocOpen by remember { mutableStateOf(false) }
    var tocTab by remember { mutableStateOf("toc") }
    var controlsOpen by remember { mutableStateOf(true) }
    var optionsOpen by remember { mutableStateOf(false) }
    var lastTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val loadError = stringResource(R.string.error_load)
    val loadingText = stringResource(R.string.loading)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val fontLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "font.ttf"
            Store.importCustomFont(context, uri, name)
        }
    }

    suspend fun resolveChapter(chapter: Chapter): String = withContext(Dispatchers.IO) {
        if (book.type == BookType.ONLINE) {
            val cached = ChapterCache.get(book.id, chapter.url, rulesKey)
            if (cached != null) return@withContext cached
            val source = Store.state.sources.firstOrNull { it.url == book.sourceUrl }
                ?: throw IllegalStateException("Source missing")
            val text = SourceEngine.chapterContent(source, chapter.url)
            ChapterCache.put(book.id, chapter.url, rulesKey, text)
            text
        } else {
            BookParser.chapterText(book, chapter.index)
        }
    }

    suspend fun loadChapter() {
        val chapter = book.chapters.getOrNull(chapterIndex)
        if (chapter == null) {
            content = ""
            error = ""
            loading = false
            return
        }
        val cached = withContext(Dispatchers.IO) {
            if (book.type == BookType.ONLINE) ChapterCache.get(book.id, chapter.url, rulesKey) else null
        }
        if (cached != null) {
            content = cached
            error = ""
            loading = false
            return
        }
        loading = true
        error = ""
        try {
            content = resolveChapter(chapter)
        } catch (e: Exception) {
            content = ""
            error = e.message ?: loadError
        }
        loading = false
    }

    LaunchedEffect(book.id, chapterIndex, rulesKey) {
        loadChapter()
    }

    // 后台预加载：当前章前 1 章 + 后 N 章，翻页时直接命中磁盘缓存
    LaunchedEffect(book.id, chapterIndex, rulesKey, settings.preloadChapters) {
        val count = settings.preloadChapters
        if (book.type != BookType.ONLINE || count <= 0) return@LaunchedEffect
        val source = Store.state.sources.firstOrNull { it.url == book.sourceUrl } ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val targets = mutableListOf<Int>()
            if (chapterIndex > 0) targets.add(chapterIndex - 1)
            for (i in (chapterIndex + 1)..(chapterIndex + count)) {
                if (i < book.chapters.size) targets.add(i)
            }
            for (i in targets) {
                if (!isActive) break
                val chapter = book.chapters.getOrNull(i) ?: continue
                if (ChapterCache.get(book.id, chapter.url, rulesKey) != null) continue
                runCatching {
                    val text = SourceEngine.chapterContent(source, chapter.url)
                    if (text.isNotBlank()) ChapterCache.put(book.id, chapter.url, rulesKey, text)
                }
            }
        }
    }

    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val density = LocalDensity.current
        val textMeasurer = rememberTextMeasurer()
        val fontSize = settings.fontSize
        val lineSpacing = settings.lineSpacing
        val paragraphSpacing = settings.paragraphSpacing
        val adaptive = settings.adaptiveLayout
        val family = remember(settings.fontFamily, settings.customFontPath) {
            when {
                settings.fontFamily == "custom" && settings.customFontPath.isNotBlank() ->
                    runCatching { FontFamily(Typeface.createFromFile(File(settings.customFontPath))) }
                        .getOrNull() ?: FontFamily.Serif
                settings.fontFamily == "sans" -> FontFamily.SansSerif
                else -> FontFamily.Serif
            }
        }
        // 宽屏默认双页铺满；可在阅读器设置中强制单页或双页
        val dual = when (settings.readMode) {
            "dual" -> true
            "single" -> false
            else -> maxWidth >= 720.dp
        }
        val step = if (dual) 2 else 1
        val lineHeightDp = fontSize * 1.5f + lineSpacing
        val effectiveParagraphSpacing = paragraphSpacing * (fontSize / 18f)
        val bodyHeightDp = (maxHeight.value - (if (controlsOpen) 54f else 0f) - 46f - 2f)
            .coerceAtLeast(120f)
        val horizontalPaddingDp = if (adaptive) {
            if (dual) (maxWidth.value * 0.025f).coerceIn(14f, 32f)
            else (maxWidth.value * 0.055f).coerceIn(20f, 56f)
        } else {
            if (dual) 20f else 24f
        }
        val verticalPaddingDp = if (adaptive) {
            (bodyHeightDp * 0.02f).coerceIn(12f, 30f)
        } else {
            14f
        }
        val textHeightDp = (bodyHeightDp - 2f * verticalPaddingDp).coerceAtLeast(48f)
        val columnWidthDp = if (adaptive) {
            if (dual) (maxWidth.value - 1f) / 2f - 2f * horizontalPaddingDp
            else maxWidth.value - 2f * horizontalPaddingDp
        } else if (dual) {
            (maxWidth.value - 1f) / 2f - 40f
        } else {
            maxWidth.value.coerceAtMost(680f) - 48f
        }.coerceAtLeast(120f)

        val bodyStyle = remember(family, fontSize, lineHeightDp) {
            TextStyle(
                fontSize = fontSize.sp,
                lineHeight = lineHeightDp.sp,
                fontFamily = family,
                textAlign = TextAlign.Justify,
            )
        }

        // 用真实字体度量与容器像素分页，测量与渲染共用同一 TextStyle
        val pages = remember(
            content, columnWidthDp, textHeightDp, bodyStyle,
            effectiveParagraphSpacing, textMeasurer, density,
        ) {
            val widthPx = with(density) { columnWidthDp.dp.toPx() }.toInt().coerceAtLeast(1)
            val heightPx = with(density) { textHeightDp.dp.toPx() }.coerceAtLeast(1f)
            val spacingPx = with(density) { effectiveParagraphSpacing.dp.toPx() }
            val paragraphs = content.split(Regex("\\r?\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
                .map { para ->
                    val layout = textMeasurer.measure(
                        text = para,
                        style = bodyStyle,
                        constraints = Constraints(maxWidth = widthPx),
                    )
                    (0 until layout.lineCount).map { i ->
                        Pagination.MeasuredLine(
                            text = para.substring(
                                layout.getLineStart(i),
                                layout.getLineEnd(i, visibleEnd = true),
                            ).trimEnd(),
                            heightPx = (layout.getLineBottom(i) - layout.getLineTop(i)).coerceAtLeast(1f),
                        )
                    }
                }
            Pagination.paginateMeasured(paragraphs, heightPx, spacingPx)
        }

        LaunchedEffect(pages.size, step) {
            val aligned = (page / step * step).coerceIn(0, pages.lastIndex.coerceAtLeast(0))
            if (page != aligned) page = aligned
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
            if (page + step < pages.size) {
                page += step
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
                page = ((page - 1) / step * step).coerceAtLeast(0)
            } else if (chapterIndex > 0) {
                chapterIndex--
                page = 0
            } else {
                return
            }
            logRead()
        }

        DisposableEffect(activity, settings.volumeKeyTurn, pages.size, chapterIndex, book.id) {
            activity.setPageKeyHandler { event ->
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_PAGE_UP,
                    KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_1, KeyEvent.KEYCODE_BUTTON_3,
                    -> { prevPage(); true }

                    KeyEvent.KEYCODE_VOLUME_UP -> {
                        if (settings.volumeKeyTurn) { prevPage(); true } else false
                    }

                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_PAGE_DOWN,
                    KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_2, KeyEvent.KEYCODE_BUTTON_4,
                    -> { nextPage(); true }

                    KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        if (settings.volumeKeyTurn) { nextPage(); true } else false
                    }

                    else -> false
                }
            }
            onDispose { activity.setPageKeyHandler(null) }
        }

        LaunchedEffect(book.id) { logRead() }

        LaunchedEffect(settings.autoTurnSeconds, page, chapterIndex) {
            if (settings.autoTurnSeconds > 0) {
                delay(settings.autoTurnSeconds * 1000L)
                nextPage()
            }
        }

        Column(Modifier.fillMaxSize()) {
            if (controlsOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(start = 6.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EInkIconButton(EInkIconType.BACK, onClick = onBack, size = 36.dp)
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = book.title,
                            color = c.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = book.chapters.getOrNull(chapterIndex)?.title.orEmpty(),
                            color = c.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    EInkIconButton(
                        icon = EInkIconType.BOOKMARK,
                        onClick = {
                            if (chapterIndex in book.bookmarks) book.bookmarks.remove(chapterIndex)
                            else book.bookmarks.add(chapterIndex)
                            Store.updateBook(book)
                        },
                        selected = chapterIndex in book.bookmarks,
                        size = 36.dp,
                    )
                    EInkIconButton(
                        icon = EInkIconType.TEXT,
                        onClick = { optionsOpen = true },
                        size = 36.dp,
                    )
                    EInkIconButton(
                        icon = EInkIconType.TOC,
                        onClick = { tocOpen = true },
                        size = 36.dp,
                    )
                    EInkIconButton(
                        icon = EInkIconType.AUDIO,
                        onClick = { onOpenAudio(book) },
                        size = 36.dp,
                    )
                }
                EInkDivider()
            }

            Box(Modifier.fillMaxWidth().weight(1f)) {
                val pageArgs = PageRenderArgs(
                    error = error,
                    loading = loading,
                    loadingText = loadingText,
                    bodyStyle = bodyStyle,
                    onRetry = { scope.launch { loadChapter() } },
                )
                val pagePadding = Modifier.padding(
                    horizontal = horizontalPaddingDp.dp,
                    vertical = verticalPaddingDp.dp,
                )
                if (dual) {
                    Row(Modifier.fillMaxSize()) {
                        PageColumn(
                            lines = pages.getOrNull(page),
                            args = pageArgs,
                            showStatus = true,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(pagePadding),
                        )
                        Box(Modifier.width(1.dp).fillMaxHeight().background(c.hairline))
                        PageColumn(
                            lines = pages.getOrNull(page + 1),
                            args = pageArgs,
                            showStatus = false,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(pagePadding),
                        )
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        PageColumn(
                            lines = pages.getOrNull(page),
                            args = pageArgs,
                            showStatus = true,
                            modifier = Modifier
                                .fillMaxHeight()
                                .then(if (adaptive) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().widthIn(max = 680.dp))
                                .then(pagePadding),
                        )
                    }
                }

                if (error.isBlank() && !loading) {
                    Row(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .eInkClickable { prevPage() },
                        )
                        Box(
                            Modifier
                                .weight(0.8f)
                                .fillMaxSize()
                                .eInkClickable { controlsOpen = !controlsOpen },
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .eInkClickable { nextPage() },
                        )
                    }
                }
            }

            EInkDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EInkIconButton(icon = EInkIconType.BACK, onClick = { prevPage() }, size = 34.dp)
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    val progress = if (book.chapters.isEmpty()) 0f else {
                        val inChapter = if (pages.size <= 1) 0f else page.toFloat() / (pages.size - 1)
                        ((chapterIndex + inChapter) / book.chapters.size).coerceIn(0f, 1f)
                    }
                    val range = if (dual && pages.getOrNull(page + 1) != null) {
                        "${page + 1}-${page + 2}"
                    } else {
                        "${page + 1}"
                    }
                    Text(
                        text = "${chapterIndex + 1}/${book.chapters.size.coerceAtLeast(1)} · $range/${pages.size}",
                        color = c.muted,
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    EInkProgress(progress)
                }
                EInkIconButton(icon = EInkIconType.CHEVRON_RIGHT, onClick = { nextPage() }, size = 34.dp)
            }
        }

        if (tocOpen) {
            EInkDialog(title = stringResource(R.string.toc), onDismiss = { tocOpen = false }) {
                Row(Modifier.padding(bottom = 8.dp)) {
                    EInkChip(
                        text = "${stringResource(R.string.toc)} ${book.chapters.size}",
                        selected = tocTab == "toc",
                        onClick = { tocTab = "toc" },
                    )
                    Spacer(Modifier.width(6.dp))
                    EInkChip(
                        text = "${stringResource(R.string.bookmarks)} ${book.bookmarks.size}",
                        selected = tocTab == "bookmarks",
                        onClick = { tocTab = "bookmarks" },
                    )
                }
                EInkDivider()
                if (tocTab == "toc") {
                    LazyColumn(Modifier.height(400.dp)) {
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
                                leading = {
                                    Text(
                                        text = (index + 1).toString().padStart(2, '0'),
                                        color = c.muted,
                                        fontSize = 11.sp,
                                        modifier = Modifier.width(24.dp),
                                    )
                                },
                                trailing = {
                                    if (index in book.bookmarks) {
                                        EInkIcon(EInkIconType.BOOKMARK, iconSize = 14.dp, color = c.fg)
                                    }
                                },
                            )
                        }
                    }
                } else {
                    val marks = book.bookmarks.distinct().sorted()
                    if (marks.isEmpty()) {
                        EInkEmpty(
                            icon = EInkIconType.BOOKMARK,
                            title = stringResource(R.string.no_bookmarks),
                        )
                    } else {
                        LazyColumn(Modifier.height(400.dp)) {
                            itemsIndexed(marks) { _, index ->
                                val chapter = book.chapters.getOrNull(index)
                                EInkRow(
                                    title = chapter?.title ?: "#${index + 1}",
                                    subtitle = "${stringResource(R.string.chapter)} ${index + 1}",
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

        if (optionsOpen) {
            EInkDialog(title = stringResource(R.string.reader_settings), onDismiss = { optionsOpen = false }) {
                Column {
                    StepperLine(
                        label = stringResource(R.string.font_size),
                        value = settings.fontSize.toString(),
                        onMinus = { Store.updateSettings { it.copy(fontSize = (it.fontSize - 2).coerceIn(12, 34)) } },
                        onPlus = { Store.updateSettings { it.copy(fontSize = (it.fontSize + 2).coerceIn(12, 34)) } },
                    )
                    StepperLine(
                        label = stringResource(R.string.line_spacing),
                        value = settings.lineSpacing.toString(),
                        onMinus = { Store.updateSettings { it.copy(lineSpacing = (it.lineSpacing - 2).coerceIn(0, 24)) } },
                        onPlus = { Store.updateSettings { it.copy(lineSpacing = (it.lineSpacing + 2).coerceIn(0, 24)) } },
                    )
                    StepperLine(
                        label = stringResource(R.string.paragraph_spacing),
                        value = settings.paragraphSpacing.toString(),
                        onMinus = { Store.updateSettings { it.copy(paragraphSpacing = (it.paragraphSpacing - 2).coerceIn(0, 32)) } },
                        onPlus = { Store.updateSettings { it.copy(paragraphSpacing = (it.paragraphSpacing + 2).coerceIn(0, 32)) } },
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.font_family), color = c.muted, style = EInkType.caption)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EInkChip(
                            text = stringResource(R.string.font_sans),
                            selected = settings.fontFamily == "sans",
                            onClick = { Store.updateSettings { it.copy(fontFamily = "sans") } },
                        )
                        Spacer(Modifier.width(6.dp))
                        EInkChip(
                            text = stringResource(R.string.font_serif),
                            selected = settings.fontFamily == "serif",
                            onClick = { Store.updateSettings { it.copy(fontFamily = "serif") } },
                        )
                        if (settings.customFontPath.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            EInkChip(
                                text = settings.customFontName.ifBlank { stringResource(R.string.font_custom) },
                                selected = settings.fontFamily == "custom",
                                onClick = { Store.updateSettings { it.copy(fontFamily = "custom") } },
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        EInkMiniButton(
                            text = stringResource(R.string.font_import),
                            onClick = { fontLauncher.launch(arrayOf("*/*")) },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.read_mode), color = c.muted, style = EInkType.caption)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        listOf(
                            "auto" to R.string.read_mode_auto,
                            "single" to R.string.read_mode_single,
                            "dual" to R.string.read_mode_dual,
                        ).forEach { (mode, label) ->
                            EInkChip(
                                text = stringResource(label),
                                selected = settings.readMode == mode,
                                onClick = { Store.updateSettings { it.copy(readMode = mode) } },
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    EInkCheckRow(
                        title = stringResource(R.string.adaptive_layout),
                        checked = settings.adaptiveLayout,
                        onCheckedChange = { checked -> Store.updateSettings { it.copy(adaptiveLayout = checked) } },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.auto_turn), color = c.muted, style = EInkType.caption)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        listOf(0, 10, 20, 30).forEach { seconds ->
                            val label = if (seconds == 0) stringResource(R.string.auto_turn_off)
                            else stringResource(R.string.auto_turn_seconds, seconds)
                            EInkChip(
                                text = label,
                                selected = settings.autoTurnSeconds == seconds,
                                onClick = { Store.updateSettings { it.copy(autoTurnSeconds = seconds) } },
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    EInkCheckRow(
                        title = stringResource(R.string.volume_key_turn),
                        checked = settings.volumeKeyTurn,
                        onCheckedChange = { checked -> Store.updateSettings { it.copy(volumeKeyTurn = checked) } },
                    )
                    EInkCheckRow(
                        title = stringResource(R.string.keep_screen_on),
                        checked = settings.keepScreenOn,
                        onCheckedChange = { checked -> Store.updateSettings { it.copy(keepScreenOn = checked) } },
                    )
                    Spacer(Modifier.height(8.dp))
                    EInkButton(stringResource(R.string.close), onClick = { optionsOpen = false }, filled = true)
                }
            }
        }
    }
}

private data class PageRenderArgs(
    val error: String,
    val loading: Boolean,
    val loadingText: String,
    val bodyStyle: TextStyle,
    val onRetry: () -> Unit,
)

@Composable
private fun PageColumn(
    lines: List<Pagination.PageBlock>?,
    args: PageRenderArgs,
    showStatus: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = LocalEInkColors.current
    val density = LocalDensity.current
    val retryText = stringResource(R.string.retry)
    Column(modifier) {
        if (showStatus && args.error.isNotBlank()) {
            Text(args.error, color = c.fg, fontSize = 14.sp, lineHeight = 21.sp)
            Spacer(Modifier.height(12.dp))
            EInkButton(retryText, onClick = args.onRetry, filled = true)
        } else if (showStatus && args.loading) {
            Text(args.loadingText, color = c.muted, fontSize = 13.sp)
        } else {
            lines?.forEach { block ->
                Text(
                    text = block.text,
                    color = c.fg,
                    style = args.bodyStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (block.paragraphSpacingPx > 0.5f) {
                    Spacer(Modifier.height(with(density) { block.paragraphSpacingPx.toDp() }))
                }
            }
        }
    }
}

@Composable
fun StepperLine(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = c.fg, fontSize = 13.sp, modifier = Modifier.weight(1f))
        EInkMiniButton("-", onClick = onMinus)
        Text(
            text = value,
            color = c.fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(38.dp),
        )
        EInkMiniButton("+", onClick = onPlus)
    }
}
