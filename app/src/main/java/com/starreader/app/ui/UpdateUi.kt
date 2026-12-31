package com.starreader.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.starreader.app.BuildConfig
import com.starreader.app.R
import com.starreader.app.core.UpdateInfo
import com.starreader.app.core.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

class UpdateUiState {
    var checking by mutableStateOf(false)
    var info by mutableStateOf<UpdateInfo?>(null)
    var downloading by mutableStateOf(false)
    var progress by mutableIntStateOf(0)
    var error by mutableStateOf("")
    var permissionHint by mutableStateOf(false)
    var pendingRelease by mutableStateOf<UpdateInfo?>(null)
    var pendingApk by mutableStateOf<File?>(null)

    fun check(context: Context, scope: CoroutineScope, upToDate: String, onMessage: (String) -> Unit) {
        if (checking) return
        checking = true
        error = ""
        scope.launch {
            UpdateManager.checkUpdate()
                .onSuccess { release ->
                    if (release == null) onMessage(upToDate) else info = release
                }
                .onFailure { error = it.message ?: context.getString(R.string.update_failed) }
            checking = false
        }
    }

    fun download(context: Context, scope: CoroutineScope, release: UpdateInfo) {
        if (!UpdateManager.canInstall(context)) {
            pendingRelease = release
            permissionHint = true
            return
        }
        pendingRelease = null
        downloading = true
        progress = 0
        error = ""
        info = null
        scope.launch {
            runCatching { UpdateManager.downloadApk(context, release.apkUrl) { progress = it } }
                .onSuccess { apk ->
                    downloading = false
                    pendingApk = apk
                    runCatching { UpdateManager.installApk(context, apk) }
                        .onFailure { error = it.message ?: context.getString(R.string.update_failed) }
                }
                .onFailure {
                    downloading = false
                    error = it.message ?: context.getString(R.string.update_failed)
                }
        }
    }
}

@Composable
fun rememberUpdateUiState(): UpdateUiState = remember { UpdateUiState() }

@Composable
fun UpdateMenuRow(state: UpdateUiState, onMessage: (String) -> Unit) {
    val c = LocalEInkColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val upToDate = stringResource(R.string.update_up_to_date)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .eInkClickable { state.check(context, scope, upToDate, onMessage) }
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EInkIcon(EInkIconType.REFRESH, iconSize = 19.dp, color = c.muted)
        Spacer(Modifier.width(16.dp))
        Text(
            text = stringResource(R.string.check_update),
            color = c.fg,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.version_short, BuildConfig.VERSION_NAME),
            color = c.muted,
            fontSize = 11.sp,
        )
        Spacer(Modifier.width(6.dp))
        EInkIcon(EInkIconType.CHEVRON_RIGHT, iconSize = 14.dp, color = c.muted, strokeWidth = 1.2.dp)
    }
    EInkHairline()
}

@Composable
fun UpdateDialogs(state: UpdateUiState, onMessage: (String) -> Unit) {
    val c = LocalEInkColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val release = state.pendingRelease
        if (release != null && UpdateManager.canInstall(context)) {
            state.pendingRelease = null
            state.download(context, scope, release)
        }
        val apk = state.pendingApk
        if (apk != null && apk.exists() && UpdateManager.canInstall(context)) {
            state.pendingApk = null
            runCatching { UpdateManager.installApk(context, apk) }
                .onFailure { state.error = it.message ?: context.getString(R.string.update_failed) }
        }
    }

    state.info?.let { release ->
        EInkDialog(stringResource(R.string.update_available), onDismiss = { state.info = null }) {
            Text(
                text = "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME} → ${release.versionName}",
                color = c.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            if (release.notes.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = release.notes,
                    color = c.muted,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                    maxLines = 8,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.update_now),
                    onClick = { state.download(context, scope, release) },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.update_later), onClick = { state.info = null })
            }
        }
    }

    if (state.error.isNotBlank()) {
        EInkDialog(stringResource(R.string.update_failed), onDismiss = { state.error = "" }) {
            Text(text = state.error, color = c.fg, fontSize = 13.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.update_open_page),
                    onClick = {
                        state.error = ""
                        UpdateManager.openReleasePage(context)
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(stringResource(R.string.close), onClick = { state.error = "" })
            }
        }
    }

    if (state.permissionHint) {
        EInkDialog(
            stringResource(R.string.update_install_permission),
            onDismiss = {
                state.permissionHint = false
                state.pendingRelease = null
            },
        ) {
            Text(
                text = stringResource(R.string.update_install_permission),
                color = c.fg,
                fontSize = 13.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row {
                EInkButton(
                    text = stringResource(R.string.update_grant_permission),
                    onClick = {
                        state.permissionHint = false
                        UpdateManager.openInstallSettings(context)
                    },
                    filled = true,
                )
                Spacer(Modifier.width(8.dp))
                EInkButton(
                    stringResource(R.string.cancel),
                    onClick = {
                        state.permissionHint = false
                        state.pendingRelease = null
                    },
                )
            }
        }
    }

    if (state.checking || state.downloading) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0x99000000)),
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
                    text = if (state.downloading) {
                        stringResource(R.string.update_download_progress, state.progress)
                    } else {
                        stringResource(R.string.update_checking)
                    },
                    color = c.fg,
                    fontSize = 14.sp,
                )
                if (state.downloading) {
                    Spacer(Modifier.height(10.dp))
                    EInkProgress(state.progress / 100f, height = 3.dp)
                }
            }
        }
    }
}
