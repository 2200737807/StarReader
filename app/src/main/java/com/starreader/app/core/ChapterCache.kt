package com.starreader.app.core

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * 在线章节正文磁盘缓存。缓存键包含书籍 ID、章节地址与净化规则指纹，
 * 规则变更后旧缓存自动失效；按修改时间淘汰最旧章节，控制空间占用。
 */
object ChapterCache {
    private const val MAX_FILES = 400
    private const val MAX_BYTES = 64L * 1024 * 1024
    private lateinit var root: File

    fun init(context: Context) {
        root = File(context.filesDir, "chapter-cache").apply { mkdirs() }
        trim()
    }

    private fun sha(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun rootOrInit(): File {
        if (!::root.isInitialized) {
            throw IllegalStateException("ChapterCache not initialized")
        }
        return root
    }

    private fun file(bookId: String, chapterUrl: String, rulesKey: String): File {
        val dir = File(rootOrInit(), sha(bookId))
        return File(dir, "${sha("$chapterUrl|$rulesKey")}.txt")
    }

    fun get(bookId: String, chapterUrl: String, rulesKey: String): String? =
        runCatching { file(bookId, chapterUrl, rulesKey).takeIf { it.exists() }?.readText(Charsets.UTF_8) }
            .getOrNull()

    fun put(bookId: String, chapterUrl: String, rulesKey: String, text: String) {
        if (text.isBlank()) return
        runCatching {
            val target = file(bookId, chapterUrl, rulesKey)
            target.parentFile?.mkdirs()
            val tmp = File(target.path + ".tmp")
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
            target.setLastModified(System.currentTimeMillis())
            trim()
        }
    }

    fun has(bookId: String, chapterUrl: String, rulesKey: String): Boolean =
        file(bookId, chapterUrl, rulesKey).exists()

    fun clearBook(bookId: String) {
        runCatching { File(rootOrInit(), sha(bookId)).deleteRecursively() }
    }

    fun clearAll() {
        runCatching { rootOrInit().deleteRecursively() }
        runCatching { rootOrInit().mkdirs() }
    }

    fun stats(): Pair<Int, Long> {
        val files = rootOrInit().listFiles()?.flatMap { it.listFiles()?.toList().orEmpty() }.orEmpty()
        return files.size to files.sumOf { it.length() }
    }

    /** 超过章节数或总容量上限时，删除最早写入的缓存文件。 */
    private fun trim() {
        val files = root.listFiles()?.flatMap { it.listFiles()?.toList().orEmpty() }.orEmpty()
        var count = files.size
        var bytes = files.sumOf { it.length() }
        if (count <= MAX_FILES && bytes <= MAX_BYTES) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (count <= MAX_FILES && bytes <= MAX_BYTES) break
            val size = file.length()
            if (file.delete()) {
                count--
                bytes -= size
            }
        }
        root.listFiles()?.filter { it.listFiles().isNullOrEmpty() }?.forEach { it.delete() }
    }
}
