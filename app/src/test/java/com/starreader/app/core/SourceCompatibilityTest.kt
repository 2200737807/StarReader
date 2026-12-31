package com.starreader.app.core

import com.starreader.app.model.BookSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 覆盖从原项目对照补齐的 jsLib / @js: 分类 / java 桥接能力。 */
class SourceCompatibilityTest {

    @Test
    fun jsLibIsLoadedForExploreCategories() {
        val source = BookSource(
            url = "https://example.com/",
            jsLib = "function makeTitle() { return '动态分类'; }",
            exploreUrl = "@js: '[{\"title\":\"' + makeTitle() + '\",\"url\":\"https://example.com/list\"}]'",
        )
        val categories = SourceEngine.exploreCategories(source)
        assertEquals(1, categories.size)
        assertEquals("动态分类", categories.first().name)
        assertEquals("https://example.com/list", categories.first().url)
    }

    @Test
    fun javaBridgePutGetWorksInCategoryJs() {
        val source = BookSource(
            url = "https://example.com/",
            exploreUrl = "@js: java.put('k','v'); '现代言情::https://example.com/c?k=' + java.get('k')",
        )
        val categories = SourceEngine.exploreCategories(source)
        assertEquals(1, categories.size)
        assertEquals("现代言情", categories.first().name)
        assertEquals("https://example.com/c?k=v", categories.first().url)
    }

    @Test
    fun staticJsonCategoriesKeepArgs() {
        val source = BookSource(
            url = "https://api-bc.wtzw.com#",
            exploreUrl = "[{\"title\":\"异术超能\",\"url\":\"https://www.baidu.com/category/gender=2&category_id=219&page={{page}}\",\"args\":\"vip\"}]",
        )
        val categories = SourceEngine.exploreCategories(source)
        assertEquals(1, categories.size)
        assertEquals("异术超能", categories.first().name)
        assertEquals("vip", categories.first().args)
        assertTrue(categories.first().url.contains("page={{page}}"))
    }
}
