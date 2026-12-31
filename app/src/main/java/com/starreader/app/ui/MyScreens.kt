package com.starreader.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.BuildConfig
import com.starreader.app.MainActivity
import com.starreader.app.R
import com.starreader.app.core.ChapterCache
import com.starreader.app.core.SourceEngine
import com.starreader.app.data.Store
import com.starreader.app.model.BookSource
import com.starreader.app.model.ReplaceRule
import com.starreader.app.model.Subscription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun MyScreen(onNavigate: (String) -> Unit) {
    val c = LocalEInkColors.current
    val updateState = rememberUpdateUiState()
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())) {
        EInkMainHeader(
            title = stringResource(R.string.my),
            subtitle = "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME}",
        )
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)) {
            Text(
                text = "Star Reader",
                color = c.fg,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.eink_mode_summary),
                color = c.muted,
                style = EInkType.caption,
            )
        }
        EInkSectionHeader(title = stringResource(R.string.my), index = "01")
        EInkDivider()
        MyMenuRow(EInkIconType.SOURCE, stringResource(R.string.source_manage)) { onNavigate("sources") }
        MyMenuRow(EInkIconType.REPLACE, stringResource(R.string.replace_rules)) { onNavigate("replace") }
        MyMenuRow(EInkIconType.RECORD, stringResource(R.string.record)) { onNavigate("record") }
        MyMenuRow(EInkIconType.SETTINGS, stringResource(R.string.settings)) { onNavigate("settings") }
        MyMenuRow(EInkIconType.INFO, stringResource(R.string.about)) { onNavigate("about") }
        UpdateMenuRow(updateState) { message = it }
        if (message.isNotBlank()) {
            Text(
                text = message,
                color = c.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        EInkLabel(stringResource(R.string.hint_gamepad))
        EInkLabel(stringResource(R.string.license))
        Spacer(Modifier.height(16.dp))
    }
    UpdateDialogs(updateState) { message = it }
}

@Composable
private fun MyMenuRow(icon: EInkIconType, title: String, onClick: () -> Unit) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .eInkClickable(onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EInkIcon(icon, iconSize = 19.dp, color = c.muted)
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            color = c.fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        EInkIcon(EInkIconType.CHEVRON_RIGHT, iconSize = 14.dp, color = c.muted, strokeWidth = 1.2.dp)
    }
    EInkHairline()
}

@Composable
fun SettingsScreen(activity: MainActivity, onBack: () -> Unit) {
    val c = LocalEInkColors.current
    val context = LocalContext.current
    val version = Store.version
    val settings = Store.state.settings
    var confirmClear by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val cacheStats = remember(version) { ChapterCache.stats() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(Store.exportJson().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess { message = context.getString(R.string.backup_done) }
                .onFailure { message = context.getString(R.string.backup_failed) }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (text != null && Store.importJson(text)) {
                message = context.getString(R.string.backup_restored)
                activity.recreate()
            } else {
                message = context.getString(R.string.backup_failed)
            }
        }
    }

    val fontLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "font.ttf"
            val ok = Store.importCustomFont(context, uri, name)
            message = context.getString(if (ok) R.string.font_import_ok else R.string.font_import_failed)
        }
    }

    EInkScreen(
        title = stringResource(R.string.settings),
        onBack = onBack,
        eyebrow = "STAR READER · SETTINGS",
    ) {
        LazyColumn(Modifier.weight(1f)) {
            if (message.isNotBlank()) {
                item {
                    Text(
                        text = message,
                        color = c.fg,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                item { EInkHairline() }
            }

            item { EInkSectionHeader(stringResource(R.string.appearance), "01") }
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    Text(stringResource(R.string.language), color = c.muted, style = EInkType.caption)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val langs = listOf(
                            "auto" to stringResource(R.string.follow_system),
                            "zh" to "简体中文",
                            "en" to "English",
                        )
                        langs.forEach { (code, label) ->
                            EInkChip(label, settings.language == code) {
                                Store.updateSettings { it.copy(language = code) }
                                activity.recreate()
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val langs = listOf(
                            "ja" to "日本語",
                            "ko" to "한국어",
                        )
                        langs.forEach { (code, label) ->
                            EInkChip(label, settings.language == code) {
                                Store.updateSettings { it.copy(language = code) }
                                activity.recreate()
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.theme), color = c.muted, style = EInkType.caption)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        EInkChip(stringResource(R.string.theme_light), !settings.invert) {
                            Store.updateSettings { it.copy(invert = false) }
                        }
                        Spacer(Modifier.width(6.dp))
                        EInkChip(stringResource(R.string.theme_invert), settings.invert) {
                            Store.updateSettings { it.copy(invert = true) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.eink_mode_summary), color = c.muted, style = EInkType.caption)
                }
            }
            item { EInkDivider() }

            item { EInkSectionHeader(stringResource(R.string.reading_settings), "02") }
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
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
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.font_family), color = c.muted, style = EInkType.caption)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EInkChip(stringResource(R.string.font_sans), settings.fontFamily == "sans") {
                            Store.updateSettings { it.copy(fontFamily = "sans") }
                        }
                        Spacer(Modifier.width(6.dp))
                        EInkChip(stringResource(R.string.font_serif), settings.fontFamily == "serif") {
                            Store.updateSettings { it.copy(fontFamily = "serif") }
                        }
                        if (settings.customFontPath.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            EInkChip(
                                text = settings.customFontName.ifBlank { stringResource(R.string.font_custom) },
                                selected = settings.fontFamily == "custom",
                                onClick = { Store.updateSettings { it.copy(fontFamily = "custom") } },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EInkMiniButton(
                            text = stringResource(R.string.font_import),
                            onClick = { fontLauncher.launch(arrayOf("*/*")) },
                        )
                        if (settings.customFontPath.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            EInkMiniButton(
                                text = stringResource(R.string.font_remove),
                                onClick = {
                                    Store.clearCustomFont()
                                    message = ""
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.auto_turn), color = c.muted, style = EInkType.caption)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        listOf(0, 10, 20, 30).forEach { seconds ->
                            val label = if (seconds == 0) stringResource(R.string.auto_turn_off)
                            else stringResource(R.string.auto_turn_seconds, seconds)
                            EInkChip(label, settings.autoTurnSeconds == seconds) {
                                Store.updateSettings { it.copy(autoTurnSeconds = seconds) }
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.preload_chapters), color = c.muted, style = EInkType.caption)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        listOf(0, 1, 3, 5).forEach { count ->
                            val label = if (count == 0) stringResource(R.string.preload_off)
                            else stringResource(R.string.preload_chapters_count, count)
                            EInkChip(label, settings.preloadChapters == count) {
                                Store.updateSettings { it.copy(preloadChapters = count) }
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                }
            }
            item {
                EInkCheckRow(
                    title = stringResource(R.string.volume_key_turn),
                    checked = settings.volumeKeyTurn,
                    onCheckedChange = { checked -> Store.updateSettings { it.copy(volumeKeyTurn = checked) } },
                )
            }
            item {
                EInkCheckRow(
                    title = stringResource(R.string.keep_screen_on),
                    checked = settings.keepScreenOn,
                    onCheckedChange = { checked -> Store.updateSettings { it.copy(keepScreenOn = checked) } },
                )
            }
            item { EInkDivider() }

            item { EInkSectionHeader(stringResource(R.string.data_settings), "03") }
            item {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    EInkButton(
                        text = stringResource(R.string.backup_export),
                        onClick = { exportLauncher.launch("starreader-backup.json") },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    EInkButton(
                        text = stringResource(R.string.backup_import),
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                EInkRow(
                    title = stringResource(R.string.chapter_cache),
                    subtitle = stringResource(
                        R.string.chapter_cache_hint,
                        cacheStats.first,
                        cacheStats.second / (1024 * 1024),
                    ),
                    onClick = { confirmClearCache = true },
                )
            }
            item {
                EInkRow(
                    title = stringResource(R.string.clear_records),
                    onClick = {
                        Store.clearEvents()
                        message = context.getString(R.string.success)
                    },
                )
            }
            item {
                EInkRow(
                    title = stringResource(R.string.clear_data),
                    subtitle = stringResource(R.string.clear_data_hint),
                    onClick = { confirmClear = true },
                )
            }
            item {
                Text(
                    text = "Star Reader ${BuildConfig.VERSION_NAME} · " + stringResource(R.string.license),
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        }
    }

    if (confirmClearCache) {
        EInkDialog(stringResource(R.string.chapter_cache), onDismiss = { confirmClearCache = false }) {
            Text(
                text = stringResource(R.string.chapter_cache_clear_hint),
                color = c.fg,
                fontSize = 13.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.confirm),
                    onClick = {
                        ChapterCache.clearAll()
                        confirmClearCache = false
                        message = context.getString(R.string.success)
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { confirmClearCache = false })
            }
        }
    }

    if (confirmClear) {
        EInkDialog(stringResource(R.string.clear_data), onDismiss = { confirmClear = false }) {
            Text(
                text = stringResource(R.string.clear_data_hint),
                color = c.fg,
                fontSize = 13.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.confirm),
                    onClick = {
                        Store.clearAll()
                        confirmClear = false
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { confirmClear = false })
            }
        }
    }
}

@Composable
fun SourcesScreen(onBack: () -> Unit) {
    val c = LocalEInkColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version = Store.version
    val sources = Store.state.sources
    val subscriptions = Store.state.subscriptions
    val enabledCount = sources.count { it.enabled }

    var dialog by remember { mutableStateOf<String?>(null) }
    var jsonInput by remember { mutableStateOf("") }
    var subInput by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var testingUrl by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<BookSource?>(null) }
    var query by remember { mutableStateOf("") }
    var groupFilter by remember { mutableStateOf("") }
    var batchMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importHint by remember { mutableStateOf("") }

    val networkError = stringResource(R.string.error_network)
    val noParsed = stringResource(R.string.no_source_parsed)
    val allGroupsLabel = stringResource(R.string.group_all)

    val groups = sources.map { it.group }.filter { it.isNotBlank() }.distinct()
    val filtered = sources.filter { source ->
        val groupOk = groupFilter.isBlank() || source.group == groupFilter
        val queryOk = query.isBlank() || listOf(source.name, source.url, source.group)
            .any { it.contains(query, ignoreCase = true) }
        groupOk && queryOk
    }

    val visibleUrls = filtered.map { it.url }
    val selectedVisible = selected.intersect(visibleUrls.toSet())
    val allVisibleSelected = visibleUrls.isNotEmpty() && selectedVisible.size == visibleUrls.size

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                importing = true
                importHint = context.getString(R.string.importing_hint)
                val text = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }
                }.getOrNull()
                if (text.isNullOrBlank()) {
                    message = noParsed
                } else {
                    val parsed = runCatching { SourceEngine.importText(text) }.getOrDefault(emptyList())
                    if (parsed.isEmpty()) {
                        message = noParsed
                    } else {
                        importHint = context.getString(R.string.importing_count, parsed.size)
                        val added = Store.upsertSources(parsed)
                        message = context.getString(R.string.import_done, added)
                    }
                }
                importing = false
                importHint = ""
            }
        }
    }

    EInkScreen(
        title = stringResource(R.string.source_manage),
        onBack = onBack,
        eyebrow = "STAR READER · SOURCES",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            EInkMiniButton(
                text = stringResource(R.string.import_file),
                onClick = { fileLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            EInkMiniButton(
                text = stringResource(R.string.import_source),
                onClick = {
                    dialogError = ""
                    dialog = "json"
                },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            EInkMiniButton(
                text = stringResource(R.string.add_subscription),
                onClick = {
                    dialogError = ""
                    dialog = "sub"
                },
                modifier = Modifier.weight(1f),
            )
        }
        EInkDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EInkStat(
                label = stringResource(R.string.source_enable),
                value = "$enabledCount / ${sources.size}",
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            EInkMiniButton(
                text = stringResource(if (batchMode) R.string.batch_exit else R.string.batch_manage),
                onClick = {
                    batchMode = !batchMode
                    selected = emptySet()
                    message = ""
                },
                selected = batchMode,
            )
        }

        if (batchMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EInkChip(
                    text = stringResource(if (allVisibleSelected) R.string.unselect_all else R.string.select_all),
                    selected = allVisibleSelected,
                    onClick = {
                        selected = if (allVisibleSelected) {
                            selected - visibleUrls.toSet()
                        } else {
                            selected + visibleUrls
                        }
                    },
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.selected_count, selectedVisible.size),
                    color = c.fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(10.dp))
                EInkMiniButton(
                    text = stringResource(R.string.source_enable),
                    onClick = {
                        Store.setSourcesEnabled(selectedVisible, true)
                        selected = emptySet()
                    },
                )
                Spacer(Modifier.width(6.dp))
                EInkMiniButton(
                    text = stringResource(R.string.source_disable),
                    onClick = {
                        Store.setSourcesEnabled(selectedVisible, false)
                        selected = emptySet()
                    },
                )
                Spacer(Modifier.width(6.dp))
                EInkMiniButton(
                    text = stringResource(R.string.delete),
                    onClick = { if (selectedVisible.isNotEmpty()) confirmBatchDelete = true },
                )
            }
            EInkHairline()
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EInkMiniButton(stringResource(R.string.enable_all), onClick = {
                    Store.setAllSourcesEnabled(true)
                    message = ""
                })
                Spacer(Modifier.width(6.dp))
                EInkMiniButton(stringResource(R.string.disable_all), onClick = {
                    Store.setAllSourcesEnabled(false)
                    message = ""
                })
            }
        }

        EInkField(
            value = query,
            onValueChange = { query = it },
            label = stringResource(R.string.search_sources),
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (groups.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EInkChip(
                    text = allGroupsLabel,
                    selected = groupFilter.isBlank(),
                    onClick = { groupFilter = "" },
                )
                groups.forEach { group ->
                    Spacer(Modifier.width(6.dp))
                    EInkChip(
                        text = group,
                        selected = groupFilter == group,
                        onClick = { groupFilter = group },
                    )
                }
            }
        }
        if (message.isNotBlank()) {
            Text(
                text = message,
                color = c.fg,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        EInkDivider()

        LazyColumn(Modifier.weight(1f)) {
            if (subscriptions.isNotEmpty()) {
                item {
                    EInkSectionHeader(
                        title = stringResource(R.string.source_subscribe),
                        index = "01",
                        trailing = {
                            Text("${subscriptions.size}", color = c.muted, fontSize = 11.sp)
                        },
                    )
                }
                items(subscriptions, key = { "sub:${it.url}" }) { sub ->
                    EInkRow(
                        title = sub.name.ifBlank { sub.url },
                        subtitle = sub.url,
                        trailing = {
                            EInkIconButton(
                                icon = EInkIconType.REFRESH,
                                onClick = {
                                    scope.launch {
                                        importing = true
                                        importHint = context.getString(R.string.importing_hint)
                                        runCatching { SourceEngine.fetchSubscription(sub.url) }
                                            .onSuccess { list ->
                                                importHint = context.getString(R.string.importing_count, list.size)
                                                val added = Store.upsertSources(list)
                                                message = context.getString(R.string.import_done, added)
                                            }
                                            .onFailure { message = it.message ?: networkError }
                                        importing = false
                                        importHint = ""
                                    }
                                },
                                size = 32.dp,
                            )
                            Spacer(Modifier.width(4.dp))
                            EInkIconButton(
                                icon = EInkIconType.DELETE,
                                onClick = {
                                    Store.removeSubscription(sub.url)
                                    message = ""
                                },
                                size = 32.dp,
                            )
                        },
                    )
                }
            }
            item {
                EInkSectionHeader(
                    title = stringResource(R.string.source_manage),
                    index = if (subscriptions.isEmpty()) "01" else "02",
                    trailing = {
                        Text("${filtered.size} / ${sources.size}", color = c.muted, fontSize = 11.sp)
                    },
                )
            }
            if (filtered.isEmpty()) {
                item {
                    EInkEmpty(
                        icon = EInkIconType.SOURCE,
                        title = stringResource(R.string.no_sources),
                        hint = stringResource(R.string.source_import_hint),
                        actionText = stringResource(R.string.import_source),
                        onAction = {
                            dialogError = ""
                            dialog = "json"
                        },
                    )
                }
            } else {
                items(filtered, key = { "src:${it.url}" }) { source ->
                    SourceRow(
                        source = source,
                        testing = testingUrl == source.url,
                        batchMode = batchMode,
                        selected = source.url in selected,
                        onSelect = {
                            selected = if (source.url in selected) selected - source.url else selected + source.url
                        },
                        onToggle = { Store.setSourceEnabled(source.url, !source.enabled) },
                        onTest = {
                            scope.launch {
                                testingUrl = source.url
                                val result = runCatching { SourceEngine.test(source) }
                                    .getOrElse { it.message ?: networkError }
                                testingUrl = ""
                                val stateText = context.getString(
                                    if (source.enabled) R.string.source_enabled_tag else R.string.source_disabled_tag,
                                )
                                val categoryText = context.getString(
                                    R.string.source_categories_count,
                                    SourceEngine.exploreCategories(source).size,
                                )
                                testResult = "${source.name}\n${source.url}\n$stateText · $categoryText\n\n$result"
                            }
                        },
                        onDelete = { pendingDelete = source },
                    )
                }
            }
        }
    }

    if (dialog == "json") {
        EInkDialog(stringResource(R.string.import_source), onDismiss = { dialog = null }) {
            EInkLabel(stringResource(R.string.source_import_hint))
            EInkField(
                value = jsonInput,
                onValueChange = { jsonInput = it },
                label = stringResource(R.string.source_json_input),
                singleLine = false,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (dialogError.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(dialogError, color = c.fg, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.confirm),
                    onClick = {
                        scope.launch {
                            importing = true
                            importHint = context.getString(R.string.importing_hint)
                            val parsed = runCatching { SourceEngine.importText(jsonInput) }
                                .getOrElse { emptyList<BookSource>() }
                            if (parsed.isEmpty()) {
                                dialogError = noParsed
                            } else {
                                importHint = context.getString(R.string.importing_count, parsed.size)
                                val added = Store.upsertSources(parsed)
                                message = context.getString(R.string.import_done, added)
                                jsonInput = ""
                                dialog = null
                            }
                            importing = false
                            importHint = ""
                        }
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { dialog = null })
            }
        }
    }

    if (dialog == "sub") {
        EInkDialog(stringResource(R.string.add_subscription), onDismiss = { dialog = null }) {
            EInkLabel(stringResource(R.string.source_import_hint))
            EInkField(
                value = subInput,
                onValueChange = { subInput = it },
                label = stringResource(R.string.subscribe_url_input),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (dialogError.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(dialogError, color = c.fg, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.confirm),
                    onClick = {
                        val url = subInput.trim()
                        if (url.isNotBlank()) {
                            scope.launch {
                                importing = true
                                importHint = context.getString(R.string.importing_hint)
                                runCatching { SourceEngine.fetchSubscription(url) }
                                    .onSuccess { list ->
                                        if (list.isEmpty()) {
                                            dialogError = noParsed
                                        } else {
                                            importHint = context.getString(R.string.importing_count, list.size)
                                            val added = Store.upsertSources(list)
                                            Store.addSubscription(Subscription(url, list.firstOrNull()?.name.orEmpty()))
                                            message = context.getString(R.string.import_done, added)
                                            subInput = ""
                                            dialog = null
                                        }
                                    }
                                    .onFailure { dialogError = it.message ?: networkError }
                                importing = false
                                importHint = ""
                            }
                        }
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { dialog = null })
            }
        }
    }

    if (importing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x99000000)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .background(c.bg, RoundedCornerShape(6.dp))
                    .border(1.dp, c.hairline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 26.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.importing),
                    color = c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (importHint.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = importHint,
                        color = c.muted,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }

    testResult?.let { result ->
        EInkDialog(stringResource(R.string.source_test_result), onDismiss = { testResult = null }) {
            Text(result, color = c.fg, fontSize = 13.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(12.dp))
            EInkButton(stringResource(R.string.ok), onClick = { testResult = null }, filled = true)
        }
    }

    pendingDelete?.let { target ->
        EInkDialog(stringResource(R.string.confirm_delete_source), onDismiss = { pendingDelete = null }) {
            Text(target.name, color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(target.url, color = c.muted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.delete),
                    onClick = {
                        Store.removeSource(target.url)
                        pendingDelete = null
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { pendingDelete = null })
            }
        }
    }

    if (confirmBatchDelete) {
        EInkDialog(
            title = stringResource(R.string.batch_delete),
            onDismiss = { confirmBatchDelete = false },
        ) {
            Text(
                text = stringResource(R.string.confirm_batch_delete, selectedVisible.size),
                color = c.fg,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.delete),
                    onClick = {
                        val removed = Store.removeSources(selectedVisible)
                        selected = selected - selectedVisible
                        confirmBatchDelete = false
                        batchMode = false
                        message = context.getString(R.string.batch_deleted, removed)
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { confirmBatchDelete = false })
            }
        }
    }
}

@Composable
private fun SourceRow(
    source: BookSource,
    testing: Boolean,
    batchMode: Boolean = false,
    selected: Boolean = false,
    onSelect: () -> Unit = {},
    onToggle: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = LocalEInkColors.current
    val context = LocalContext.current
    val categories = remember(source.url, source.exploreUrl) { SourceEngine.exploreCategories(source) }
    val rowClick = if (batchMode) onSelect else onToggle
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (batchMode && selected) c.faint else c.bg)
            .eInkClickable(rowClick)
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.padding(end = 10.dp),
        ) {
            EInkCheckMark(checked = if (batchMode) selected else source.enabled, size = 22.dp)
        }
        Column(
            modifier = Modifier.weight(1f),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = source.name,
                    color = c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                EInkTag(
                    text = context.getString(
                        if (source.enabled) R.string.source_enabled_tag else R.string.source_disabled_tag,
                    ),
                    active = source.enabled,
                )
                if (source.group.isNotBlank()) {
                    Spacer(Modifier.width(4.dp))
                    EInkTag(text = source.group, active = false)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = buildString {
                    append(source.url)
                    if (categories.isNotEmpty()) {
                        append(" · ")
                        append(context.getString(R.string.source_categories_count, categories.size))
                    }
                },
                color = c.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!batchMode) {
            Spacer(Modifier.width(6.dp))
            EInkMiniButton(
                text = if (testing) stringResource(R.string.source_testing) else stringResource(R.string.source_test),
                onClick = onTest,
            )
            Spacer(Modifier.width(2.dp))
            EInkIconButton(icon = EInkIconType.DELETE, onClick = onDelete, size = 32.dp)
        }
    }
    EInkHairline()
}

@Composable
fun ReplaceRulesScreen(onBack: () -> Unit) {
    val c = LocalEInkColors.current
    val version = Store.version
    val rules = Store.state.rules
    var formOpen by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var pattern by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf("") }
    val invalidRegex = stringResource(R.string.invalid_regex)

    fun openForm(rule: ReplaceRule?) {
        editingId = rule?.id
        pattern = rule?.pattern.orEmpty()
        replacement = rule?.replacement.orEmpty()
        formError = ""
        formOpen = true
    }

    EInkScreen(
        title = stringResource(R.string.replace_rules),
        onBack = onBack,
        eyebrow = "STAR READER · PURIFY",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.replace_hint),
                    color = c.muted,
                    style = EInkType.caption,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.rule_count, rules.size),
                    color = c.fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            EInkButton(
                text = stringResource(R.string.add),
                onClick = { openForm(null) },
                filled = true,
            )
        }
        EInkDivider()
        if (rules.isEmpty()) {
            EInkEmpty(
                icon = EInkIconType.REPLACE,
                title = stringResource(R.string.replace_rules),
                hint = stringResource(R.string.replace_hint),
                actionText = stringResource(R.string.add),
                onAction = { openForm(null) },
            )
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(rules, key = { it.id }) { rule ->
                    EInkRow(
                        title = rule.pattern,
                        subtitle = "→ ${rule.replacement}",
                        leading = {
                            Box(
                                modifier = Modifier.eInkClickable {
                                    Store.updateRule(rule.copy(enabled = !rule.enabled))
                                },
                            ) {
                                EInkCheckMark(checked = rule.enabled, size = 20.dp)
                            }
                        },
                        trailing = {
                            EInkIconButton(
                                icon = EInkIconType.EDIT,
                                onClick = { openForm(rule) },
                                size = 32.dp,
                            )
                            Spacer(Modifier.width(2.dp))
                            EInkIconButton(
                                icon = EInkIconType.DELETE,
                                onClick = { Store.removeRule(rule.id) },
                                size = 32.dp,
                            )
                        },
                    )
                }
            }
        }
    }

    if (formOpen) {
        EInkDialog(
            title = stringResource(if (editingId == null) R.string.add else R.string.edit_rule),
            onDismiss = { formOpen = false },
        ) {
            EInkField(
                value = pattern,
                onValueChange = { pattern = it },
                label = stringResource(R.string.replace_pattern),
            )
            Spacer(Modifier.height(8.dp))
            EInkField(
                value = replacement,
                onValueChange = { replacement = it },
                label = stringResource(R.string.replace_with),
            )
            if (formError.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(formError, color = c.fg, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.save),
                    onClick = {
                        if (pattern.isBlank()) return@EInkButton
                        val valid = runCatching { Regex(pattern) }.isSuccess
                        if (!valid) {
                            formError = invalidRegex
                        } else {
                            val id = editingId
                            if (id == null) {
                                Store.addRule(ReplaceRule(UUID.randomUUID().toString(), pattern, replacement))
                            } else {
                                val old = rules.firstOrNull { it.id == id }
                                if (old != null) {
                                    Store.updateRule(old.copy(pattern = pattern, replacement = replacement))
                                }
                            }
                            formOpen = false
                        }
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { formOpen = false })
            }
        }
    }
}

@Composable
fun RecordScreen(onBack: () -> Unit) {
    val c = LocalEInkColors.current
    val version = Store.version
    val events = Store.state.events
    var mode by remember { mutableStateOf("timeline") }
    var confirmClear by remember { mutableStateOf(false) }

    val startOfToday = remember {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        calendar.timeInMillis
    }
    val todayMs = events.filter { it.timestamp >= startOfToday }.sumOf { it.durationMs }
    val totalMs = events.sumOf { it.durationMs }
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    val days = events.map { dayFmt.format(Date(it.timestamp)) }.distinct().size
    val bookCount = events.map { it.bookId }.distinct().size

    val byDay = events.groupBy { dayFmt.format(Date(it.timestamp)) }
        .toList()
        .sortedByDescending { it.first }

    val byChapter = events.groupBy { "${it.bookTitle} | ${it.chapterTitle}" }
        .mapValues { (_, list) -> Pair(list.size, list.sumOf { it.durationMs }) }
        .toList()
        .sortedByDescending { it.second.second }
    val maxDuration = byChapter.maxOfOrNull { it.second.second }?.coerceAtLeast(1L) ?: 1L

    EInkScreen(
        title = stringResource(R.string.record),
        onBack = onBack,
        eyebrow = "STAR READER · RECORD",
        actions = {
            if (events.isNotEmpty()) {
                EInkMiniButton(stringResource(R.string.clear), onClick = { confirmClear = true })
                Spacer(Modifier.width(6.dp))
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            EInkStat(
                label = stringResource(R.string.record_today),
                value = formatDuration(todayMs),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            EInkStat(
                label = stringResource(R.string.record_total),
                value = formatDuration(totalMs),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            EInkStat(
                label = stringResource(R.string.stat_days),
                value = days.toString(),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            EInkStat(
                label = stringResource(R.string.stat_books),
                value = bookCount.toString(),
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EInkChip(stringResource(R.string.record_timeline), mode == "timeline") { mode = "timeline" }
            Spacer(Modifier.width(6.dp))
            EInkChip(stringResource(R.string.record_chapters), mode == "chapters") { mode = "chapters" }
        }
        Spacer(Modifier.height(10.dp))
        EInkDivider()

        if (events.isEmpty()) {
            EInkEmpty(
                icon = EInkIconType.RECORD,
                title = stringResource(R.string.record_empty),
            )
        } else if (mode == "timeline") {
            LazyColumn(Modifier.weight(1f)) {
                byDay.forEach { (day, dayEvents) ->
                    item(key = "day:$day") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.faint)
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = day,
                                color = c.fg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatDuration(dayEvents.sumOf { it.durationMs }),
                                color = c.muted,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    items(dayEvents.sortedByDescending { it.timestamp }) { event ->
                        EInkRow(
                            title = event.bookTitle.ifBlank { "-" },
                            subtitle = event.chapterTitle,
                            leading = {
                                Text(
                                    text = timeFmt.format(Date(event.timestamp)),
                                    color = c.muted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.width(40.dp),
                                )
                            },
                            trailing = {
                                Text(
                                    text = formatDuration(event.durationMs),
                                    color = c.fg,
                                    fontSize = 11.sp,
                                )
                            },
                        )
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(byChapter) { (key, stat) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = key,
                            color = c.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        EInkProgress(stat.second.toFloat() / maxDuration.toFloat())
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${stat.first} · ${formatDuration(stat.second)}",
                            color = c.muted,
                            fontSize = 11.sp,
                        )
                    }
                    EInkHairline()
                }
            }
        }
    }

    if (confirmClear) {
        EInkDialog(stringResource(R.string.clear_records), onDismiss = { confirmClear = false }) {
            Text(
                text = stringResource(R.string.clear_records),
                color = c.fg,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.confirm),
                    onClick = {
                        Store.clearEvents()
                        confirmClear = false
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { confirmClear = false })
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val c = LocalEInkColors.current
    EInkScreen(
        title = stringResource(R.string.about),
        onBack = onBack,
        eyebrow = "STAR READER",
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, c.line, RoundedCornerShape(0.dp))
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(54.dp)
                        .height(54.dp)
                        .background(c.fg),
                    contentAlignment = Alignment.Center,
                ) {
                    EInkIcon(EInkIconType.STAR, iconSize = 28.dp, color = c.bg)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("STAR READER", color = c.muted, style = EInkType.eyebrow)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Star Reader",
                        color = c.fg,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME}",
                        color = c.muted,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            EInkSectionHeader(title = stringResource(R.string.eink_mode), index = "01")
            EInkLabel(stringResource(R.string.eink_mode_summary))
            EInkLabel(stringResource(R.string.hint_import))
            EInkLabel(stringResource(R.string.hint_gamepad))
            Spacer(Modifier.height(12.dp))
            EInkSectionHeader(title = stringResource(R.string.about), index = "02")
            EInkLabel("GPL-3.0 · Legado with MD3 · CrossPoint Reader")
            EInkLabel(stringResource(R.string.license))
        }
    }
}
