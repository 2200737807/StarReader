package com.starreader.app.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/** 用真实订阅源验证发现分类与列表解析链路，结果输出到 CI 日志。 */
class RealSourceDiagnosticTest {

    @Test
    fun diagnoseSubscription() = runBlocking {
        val url = "https://www.yck2027.vip/yuedu/shuyuans/json/id/1331.json"
        val text = runCatching { SourceEngine.fetch(url) }.getOrNull() ?: return@runBlocking
        val sources = SourceEngine.importText(text)
        println("DIAG sources=${sources.size}")
        var withCats = 0
        sources.forEach { source ->
            val cats = runCatching { SourceEngine.exploreCategories(source) }.getOrDefault(emptyList())
            if (cats.isNotEmpty()) {
                withCats++
                if (source.exploreUrl.trim().startsWith("@js:") || source.exploreUrl.trim().startsWith("<js>")) {
                    println("DIAG JS_CATS ${source.name} ${source.url} -> ${cats.size} [${cats.first().name}]")
                }
            }
        }
        println("DIAG withCategories=$withCats / ${sources.size}")
        if (sources.size > 100) assertTrue(withCats > 150)

        val qimao = sources.firstOrNull { it.url == "https://api-bc.wtzw.com#" } ?: return@runBlocking
        val cats = SourceEngine.exploreCategories(qimao)
        println("DIAG qimao categories=${cats.size}")
        val target = cats.firstOrNull { it.name == "异术超能" } ?: return@runBlocking
        println("DIAG qimao target=${target.name} url=${target.url}")
        val books = runCatching { SourceEngine.explore(qimao, target, 1) }.getOrElse {
            println("DIAG qimao explore error=${it.message}")
            emptyList()
        }
        println("DIAG qimao books=${books.size}")
        books.take(3).forEach { println("DIAG qimao book ${it.title} | ${it.author} | ${it.url}") }

        val probes = listOf("番茄小说（优+++）", "晋江文学（优+++）", "起点中文（优++）", "得间小说（优+++）", "得奇小说（优+++）")
        for (name in probes) {
            val s = sources.firstOrNull { it.name == name } ?: continue
            val c = runCatching { SourceEngine.exploreCategories(s) }.getOrDefault(emptyList()).firstOrNull() ?: continue
            val r = runCatching { SourceEngine.explore(s, c, 1) }.getOrElse {
                println("DIAG probe $name error=${it.message}")
                it.stackTraceToString().lineSequence().take(3).forEach { line -> println("DIAG stack $line") }
                emptyList()
            }
            println("DIAG probe $name cat=${c.name} books=${r.size}")
            r.take(2).forEach { println("DIAG probe book ${it.title} | ${it.author} | ${it.url}") }
        }
    }
}
