package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starreader.app.MainActivity
import com.starreader.app.R
import com.starreader.app.core.SourceEngine
import com.starreader.app.data.Store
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
    val scope = rememberCoroutineScope()
    var jsonInput by remember { mutableStateOf("") }
    var subInput by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val networkError = stringResource(R.string.error_network)

    EInkScreen(stringResource(R.string.source_manage), onBack) {
        LazyColumn(Modifier.weight(1f)) {
            item { EInkLabel(stringResource(R.string.source_import_hint)) }
            item { EInkField(jsonInput, { jsonInput = it }, stringResource(R.string.source_json_input),
                singleLine = false, modifier = Modifier.padding(horizontal = 8.dp)) }
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    EInkButton(stringResource(R.string.import_source), onClick = {
                        scope.launch {
                            val added = Store.upsertSources(SourceEngine.importText(jsonInput))
                            message = "$added"
                            jsonInput = ""
                        }
                    })
                }
            }
            item { EInkField(subInput, { subInput = it }, stringResource(R.string.subscribe_url_input),
                modifier = Modifier.padding(horizontal = 8.dp)) }
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    EInkButton(stringResource(R.string.add_subscription), onClick = {
                        scope.launch {
                            runCatching { SourceEngine.fetchSubscription(subInput.trim()) }
                                .onSuccess { sources ->
                                    val added = Store.upsertSources(sources)
                                    Store.addSubscription(Subscription(subInput.trim()))
                                    message = "$added"
                                    subInput = ""
                                }
                                .onFailure { message = it.message ?: networkError }
                        }
                    })
                }
            }
            if (message.isNotBlank()) item { EInkLabel(message) }
            item { EInkLabel(stringResource(R.string.source_subscribe) + " (${Store.state.subscriptions.size})") }
            items(Store.state.subscriptions, key = { it.url }) { sub ->
                EInkRow(sub.name.ifBlank { sub.url }, sub.url, onClick = { Store.removeSubscription(sub.url) },
                    trailing = { Text("x", color = c.fg, fontSize = 13.sp) })
            }
            item { EInkLabel(stringResource(R.string.source_manage) + " (${Store.state.sources.size})") }
            items(Store.state.sources, key = { it.url }) { source ->
                EInkRow(
                    title = source.name,
                    subtitle = source.url,
                    trailing = {
                        Text(if (source.enabled) "[x]" else "[ ]", color = c.fg, fontSize = 13.sp,
                            modifier = Modifier.eInkClickable { Store.setSourceEnabled(source.url, !source.enabled) }
                                .padding(end = 6.dp))
                        Text("del", color = c.fg, fontSize = 12.sp,
                            modifier = Modifier.eInkClickable { Store.removeSource(source.url) })
                    },
                )
            }
        }
    }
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
