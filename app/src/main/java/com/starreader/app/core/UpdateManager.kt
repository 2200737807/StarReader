package com.starreader.app.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.starreader.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

@Serializable
data class GithubRelease(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val html_url: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = true,
    val assets: List<GithubAsset> = emptyList(),
)

@Serializable
data class GithubAsset(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0L,
)

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val notes: String,
    val apkUrl: String,
    val pageUrl: String,
)

/** 应用内更新：从 GitHub Releases 的 latest 通道检查并下载 APK，再调起系统安装器。 */
object UpdateManager {
    const val RELEASE_PAGE = "https://github.com/2200737807/StarReader/releases/latest"
    private const val API_URL = "https://api.github.com/repos/2200737807/StarReader/releases/latest"
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkUpdate(): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "StarReader/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                val release = json.decodeFromString<GithubRelease>(response.body?.string().orEmpty())
                val asset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: return@use null
                val remoteName = release.tag_name.removePrefix("v").removePrefix("V")
                    .ifBlank { release.name }.ifBlank { "未知版本" }
                val declaredCode = parseVersionCode(release.body)
                val newer = if (declaredCode != null) {
                    declaredCode > BuildConfig.VERSION_CODE
                } else {
                    isNewerVersion(remoteName, BuildConfig.VERSION_NAME)
                }
                if (!newer) return@use null
                UpdateInfo(
                    versionName = remoteName,
                    versionCode = declaredCode ?: BuildConfig.VERSION_CODE,
                    notes = release.body.lineSequence()
                        .filterNot { it.trim().startsWith("versionCode=") }
                        .joinToString("\n")
                        .trim(),
                    apkUrl = asset.browser_download_url,
                    pageUrl = release.html_url.ifBlank { RELEASE_PAGE },
                )
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        url: String,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "starreader-update.apk")
        val tmp = File(dir, "starreader-update.apk.part")
        val request = Request.Builder().url(url).header("User-Agent", "StarReader").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body ?: throw IllegalStateException("Empty response")
            val total = body.contentLength()
            var written = 0L
            var lastPercent = -1
            body.byteStream().use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            val percent = ((written * 100) / total).toInt().coerceIn(0, 99)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
        }
        if (written < 100_000) {
            tmp.delete()
            throw IllegalStateException("APK too small")
        }
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.copyTo(target)
            tmp.delete()
        }
        onProgress(100)
        target
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun installApk(context: Context, apk: File) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openInstallSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openReleasePage(context: Context, url: String = RELEASE_PAGE) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** 从 Release 说明中读取 CI 写入的 versionCode=N。 */
    internal fun parseVersionCode(notes: String): Int? =
        Regex("""(?m)^\s*versionCode\s*=\s*(\d+)\s*$""")
            .find(notes)?.groupValues?.get(1)?.toIntOrNull()

    /** 语义版本号比较，忽略 v 前缀与非数字字符。 */
    internal fun isNewerVersion(remote: String, current: String): Boolean {
        fun parts(value: String): List<Int> {
            val nums = Regex("""\d+""").findAll(value).mapNotNull { it.value.toIntOrNull() }.take(3).toList()
            return (nums + listOf(0, 0, 0)).take(3)
        }
        val r = parts(remote)
        val c = parts(current)
        for (i in 0..2) {
            if (r[i] != c[i]) return r[i] > c[i]
        }
        return false
    }
}
