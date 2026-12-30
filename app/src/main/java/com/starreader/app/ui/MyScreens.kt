package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.MainActivity
import com.starreader.app.R
import com.starreader.app.core.SourceEngine
import com.starreader.app.data.Store
import com.starreader.app.model.BookSource
import com.starreader.app.model.ReplaceRule
import com.starreader.app.model.Subscription
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun MyScreen(onNavigate: (String) -> Unit) {
    val c = LocalEInkColors.current
    EInkScreen(stringResource(R.string.my)) {
        EInkRow(stringResource(R.string.source_manage), onClick = { onNavigate("sources") })
        EInkRow(stringResource(R.string.replace_rules), onClick = { onNavigate("replace") })
        EInkRow(stringResource(R.string.record), onClick = { onNavigate("record") })
        EInkRow(stringResource(R.string.settings), onClick = { onNavigate("settings") })
        EInkRow(stringResource(R.string.about), onClick = { onNavigate("about") })
        Spacer(Modifier.height(16.dp))
        EInkLabel(stringResource(R.string.hint_gamepad))
        EInkLabel(stringResource(R.string.license))
    }
}

@Composable
fun SettingsScreen(activity: MainActivity, onBack: () -> Unit) {
    @Suppress("UNUSED_VARIABLE")
    val version = Store.version
    val c = LocalEInkColors.current
    val settings = Store.state.settings
    var confirmClear by remember { mutableStateOf(false) }
    val networkError = stringResource(R.string.error_network)

    EInkScreen(stringResource(R.string.settings), onBack) {
        LazyColumn(Modifier.weight(1f)) {
            item { EInkLabel(stringResource(R.string.language)) }
            item {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    val langs = listOf(
                        "auto" to stringResource(R.string.follow_system),
                        "zh" to "简体中文",
                        "en" to "English",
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
            }
            item { EInkLabel(stringResource(R.string.theme)) }
            item {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    EInkChip(stringResource(R.string.theme_light), !settings.invert) {
                        Store.updateSettings { it.copy(invert = false) }
                    }
                    Spacer(Modifier.width(6.dp))
                    EInkChip(stringResource(R.string.theme_invert), settings.invert) {
                        Store.updateSettings { it.copy(invert = true) }
                    }
                }
            }
            item { EInkLabel(stringResource(R.string.eink_mode_summary)) }
            item { EInkLabel(stringResource(R.string.font_size) + " ${settings.fontSize}") }
            item {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                    EInkButton("A-", onClick = { Store.updateSettings { it.copy(fontSize = (it.fontSize - 2).coerceIn(12, 34)) } })
                    Spacer(Modifier.width(6.dp))
                    EInkButton("A+", onClick = { Store.updateSettings { it.copy(fontSize = (it.fontSize + 2).coerceIn(12, 34)) } })
                }
            }
            item { EInkLabel(stringResource(R.string.line_spacing) + " ${settings.lineSpacing}") }
            item {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                    EInkButton("-", onClick = { Store.updateSettings { it.copy(lineSpacing = (it.lineSpacing - 2).coerceIn(0, 24)) } })
                    Spacer(Modifier.width(6.dp))
                    EInkButton("+", onClick = { Store.updateSettings { it.copy(lineSpacing = (it.lineSpacing + 2).coerceIn(0, 24)) } })
                }
            }
            item { EInkRow(stringResource(R.string.clear_data), onClick = { confirmClear = true }) }
            item { EInkLabel("Star Reader 2.0.0 · " + stringResource(R.string.license)) }
        }
    }
    if (confirmClear) {
        EInkDialog(stringResource(R.string.clear_data), onDismiss = { confirmClear = false }) {
            Row {
                EInkButton(stringResource(R.string.confirm), onClick = {
                    Store.clearAll()
                    confirmClear = false
                })
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { confirmClear = false })
            }
        }
    }
}

@Composable
fun SourcesScreen(onBack: () -> Unit) {
    @Suppress("UNUSED_VARIABLE")
    val version = Store.version
    val c = LocalEInkColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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

    val networkError = stringResource(R.string.error_network)
    val noParsed = stringResource(R.string.no_source_parsed)

    EInkScreen(
        title = stringResource(R.string.source_manage),
        onBack = onBack,
        actions = {
            EInkMiniButton(stringResource(R.string.import_source), onClick = {
                dialogError = ""
                dialog = "json"
            })
            Spacer(Modifier.width(6.dp))
            EInkMiniButton(stringResource(R.string.add_subscription), onClick = {
                dialogError = ""
                dialog = "sub"
            })
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.source_summary, enabledCount, sources.size),
                color = c.fg,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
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
        EInkDivider()
        if (message.isNotBlank()) {
            Text(
                text = message,
                color = c.fg,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
            EInkDivider()
        }
        LazyColumn(Modifier.weight(1f)) {
            if (subscriptions.isNotEmpty()) {
                item { EInkLabel("${stringResource(R.string.source_subscribe)} (${subscriptions.size})") }
                items(subscriptions, key = { "sub:${it.url}" }) { sub ->
                    EInkRow(
                        title = sub.name.ifBlank { sub.url },
                        subtitle = sub.url,
                        trailing = {
                            EInkMiniButton(stringResource(R.string.refresh), onClick = {
                                scope.launch {
                                    runCatching { SourceEngine.fetchSubscription(sub.url) }
                                        .onSuccess { list ->
                                            val added = Store.upsertSources(list)
                                            message = context.getString(R.string.import_done, added)
                                        }
                                        .onFailure { message = it.message ?: networkError }
                                }
                            })
                            Spacer(Modifier.width(4.dp))
                            EInkMiniButton(stringResource(R.string.delete), onClick = {
                                Store.removeSubscription(sub.url)
                                message = ""
                            })
                        },
                    )
                }
            }
            item { EInkLabel("${stringResource(R.string.source_manage)} (${sources.size})") }
            if (sources.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.no_sources),
                        color = c.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
            items(sources, key = { "src:${it.url}" }) { source ->
                SourceRow(
                    source = source,
                    testing = testingUrl == source.url,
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
                EInkButton(stringResource(R.string.confirm), onClick = {
                    scope.launch {
                        val parsed = runCatching { SourceEngine.importText(jsonInput) }
                            .getOrElse { emptyList<BookSource>() }
                        if (parsed.isEmpty()) {
                            dialogError = noParsed
                        } else {
                            val added = Store.upsertSources(parsed)
                            message = context.getString(R.string.import_done, added)
                            jsonInput = ""
                            dialog = null
                        }
                    }
                })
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
                EInkButton(stringResource(R.string.confirm), onClick = {
                    val url = subInput.trim()
                    if (url.isNotBlank()) {
                        scope.launch {
                            runCatching { SourceEngine.fetchSubscription(url) }
                                .onSuccess { list ->
                                    if (list.isEmpty()) {
                                        dialogError = noParsed
                                    } else {
                                        val added = Store.upsertSources(list)
                                        Store.addSubscription(Subscription(url, list.firstOrNull()?.name.orEmpty()))
                                        message = context.getString(R.string.import_done, added)
                                        subInput = ""
                                        dialog = null
                                    }
                                }
                                .onFailure { dialogError = it.message ?: networkError }
                        }
                    }
                })
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { dialog = null })
            }
        }
    }

    testResult?.let { result ->
        EInkDialog(stringResource(R.string.source_test_result), onDismiss = { testResult = null }) {
            Text(result, color = c.fg, fontSize = 13.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(12.dp))
            EInkButton(stringResource(R.string.ok), onClick = { testResult = null })
        }
    }

    pendingDelete?.let { target ->
        EInkDialog(stringResource(R.string.confirm_delete_source), onDismiss = { pendingDelete = null }) {
            Text(target.name, color = c.fg, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text(target.url, color = c.muted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(stringResource(R.string.delete), onClick = {
                    Store.removeSource(target.url)
                    pendingDelete = null
                })
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.cancel), onClick = { pendingDelete = null })
            }
        }
    }
}

@Composable
private fun SourceRow(
    source: BookSource,
    testing: Boolean,
    onToggle: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = LocalEInkColors.current
    val context = LocalContext.current
    val categories = remember(source.url, source.exploreUrl) { SourceEngine.exploreCategories(source) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(22.dp)
                .height(22.dp)
                .border(1.dp, c.line, RoundedCornerShape(0.dp))
                .background(if (source.enabled) c.fg else c.bg)
                .eInkClickable(onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (source.enabled) {
                Text("x", color = c.bg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .eInkClickable(onToggle),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = source.name,
                    color = c.fg,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (source.enabled) {
                        stringResource(R.string.source_enabled_tag)
                    } else {
                        stringResource(R.string.source_disabled_tag)
                    },
                    color = if (source.enabled) c.fg else c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .border(1.dp, c.line, RoundedCornerShape(0.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = buildString {
                    if (source.group.isNotBlank()) append("[${source.group}] ")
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
        Spacer(Modifier.width(8.dp))
        EInkMiniButton(
            text = if (testing) stringResource(R.string.source_testing) else stringResource(R.string.source_test),
            onClick = onTest,
        )
        Spacer(Modifier.width(4.dp))
        EInkMiniButton(text = stringResource(R.string.delete), onClick = onDelete)
    }
    EInkDivider()
}

@Composable
fun ReplaceRulesScreen(onBack: () -> Unit) {
    @Suppress("UNUSED_VARIABLE")
    val version = Store.version
    val c = LocalEInkColors.current
    var pattern by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }

    EInkScreen(stringResource(R.string.replace_rules), onBack) {
        LazyColumn(Modifier.weight(1f)) {
            item { EInkLabel(stringResource(R.string.replace_hint)) }
            item { EInkField(pattern, { pattern = it }, stringResource(R.string.replace_pattern),
                modifier = Modifier.padding(horizontal = 8.dp)) }
            item { EInkField(replacement, { replacement = it }, stringResource(R.string.replace_with),
                modifier = Modifier.padding(horizontal = 8.dp)) }
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    EInkButton(stringResource(R.string.add), onClick = {
                        if (pattern.isNotBlank()) {
                            Store.addRule(ReplaceRule(UUID.randomUUID().toString(), pattern, replacement))
                            pattern = ""
                            replacement = ""
                        }
                    })
                }
            }
            items(Store.state.rules, key = { it.id }) { rule ->
                EInkRow(
                    title = rule.pattern,
                    subtitle = "-> ${rule.replacement}",
                    trailing = {
                        Text(if (rule.enabled) "[x]" else "[ ]", color = c.fg, fontSize = 13.sp,
                            modifier = Modifier.eInkClickable {
                                Store.updateRule(rule.copy(enabled = !rule.enabled))
                            }.padding(end = 6.dp))
                        Text("del", color = c.fg, fontSize = 12.sp,
                            modifier = Modifier.eInkClickable { Store.removeRule(rule.id) })
                    },
                )
            }
        }
    }
}

@Composable
fun RecordScreen(onBack: () -> Unit) {
    val c = LocalEInkColors.current
    val events = Store.state.events
    var mode by remember { mutableStateOf("timeline") }
    val startOfToday = remember {
        val calendar = java.util.Calendar.getInstance()
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.timeInMillis
    }
    val todayMs = events.filter { it.timestamp >= startOfToday }.sumOf { it.durationMs }
    val totalMs = events.sumOf { it.durationMs }
    val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    val byChapter = events.groupBy { "${it.bookTitle} | ${it.chapterTitle}" }
        .mapValues { (_, list) -> Pair(list.size, list.sumOf { it.durationMs }) }
        .toList()
        .sortedByDescending { it.second.second }

    EInkScreen(stringResource(R.string.record), onBack) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            EInkChip(stringResource(R.string.record_timeline), mode == "timeline") { mode = "timeline" }
            Spacer(Modifier.width(6.dp))
            EInkChip(stringResource(R.string.record_chapters), mode == "chapters") { mode = "chapters" }
        }
        EInkDivider()
        Text(
            "${stringResource(R.string.record_today)} ${formatDuration(todayMs)}   " +
                "${stringResource(R.string.record_total)} ${formatDuration(totalMs)}",
            color = c.fg,
            fontSize = 14.sp,
            modifier = Modifier.padding(12.dp),
        )
        EInkDivider()
        if (events.isEmpty()) {
            Text(stringResource(R.string.record_empty), color = c.muted, fontSize = 13.sp,
                modifier = Modifier.padding(12.dp))
        } else if (mode == "timeline") {
            LazyColumn(Modifier.weight(1f)) {
                items(events.asReversed()) { event ->
                    EInkRow(
                        title = "${event.bookTitle} · ${event.chapterTitle}",
                        subtitle = "${fmt.format(Date(event.timestamp))} · ${formatDuration(event.durationMs)}",
                    )
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(byChapter) { (key, stat) ->
                    EInkRow(
                        title = key,
                        subtitle = "${stat.first} · ${formatDuration(stat.second)}",
                    )
                }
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
    EInkScreen(stringResource(R.string.about), onBack) {
        Column(Modifier.padding(16.dp)) {
            Text("Star Reader", color = c.fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("${stringResource(R.string.version)} 2.0.0", color = c.fg, fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            EInkDivider()
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.eink_mode_summary), color = c.muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.license), color = c.muted, fontSize = 13.sp)
        }
    }
}
