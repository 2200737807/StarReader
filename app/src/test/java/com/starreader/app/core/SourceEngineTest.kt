package com.starreader.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceEngineTest {

    @Test
    fun jsBlockThenJsonPath() {
        val rule = "<js>JSON.stringify({data:{books:[{title:'A',id:7},{title:'B',id:8}]}})</js>\n\$.data.books"
        val items = SourceEngine.debugEvalList(rule, "", "https://example.com/")
        assertEquals(2, items.size)
        assertTrue(items[0].contains("\"title\":\"A\""))
    }

    @Test
    fun jsonPathScalar() {
        val json = "{\"data\":{\"books\":[{\"title\":\"第一本\",\"author\":\"张三\"}]}}"
        val item = SourceEngine.debugEvalList("\$.data.books", json, "https://example.com/").first()
        assertEquals("第一本", SourceEngine.debugEvalString("\$.title", item, "https://example.com/"))
        assertEquals("张三", SourceEngine.debugEvalString("author", item, "https://example.com/"))
    }

    @Test
    fun templateInsideJsRule() {
        val json = "{\"id\":12345,\"title\":\"书\"}"
        val out = SourceEngine.debugEvalString("@js: 'https://api.example.com/detail?id=' + {{$.id}}", json, "https://example.com/")
        assertEquals("https://api.example.com/detail?id=12345", out)
    }

    @Test
    fun pageExpressionInTemplate() {
        assertEquals("https://a.com/list?page=2", SourceEngine.debugTemplate("https://a.com/list?page={{page -1}}", page = 3))
        assertEquals("https://a.com/list?page=3", SourceEngine.debugTemplate("https://a.com/list?page={{page}}", page = 3))
    }

    @Test
    fun cssListAndText() {
        val html = "<html><body><div class='book'><a href='/b/1'>书名一</a><span class='author'>作者甲</span></div></body></html>"
        val items = SourceEngine.debugEvalList("class.book", html, "https://example.com/")
        assertEquals(1, items.size)
        assertEquals("书名一", SourceEngine.debugEvalString("tag.a@text", items[0], "https://example.com/"))
        assertEquals("作者甲", SourceEngine.debugEvalString("class.author@text", items[0], "https://example.com/"))
    }
}
