package com.starreader.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaginationTest {

    private val sample = (1..40).joinToString("\n") { index ->
        "第${index}段：这是用于验证墨水屏平板分页高度的中文正文内容，句子足够长，会自然折行并跨页，用来检验段距是否按真实像素计算而不是按整行扣减。"
    }

    @Test
    fun tabletSingleColumnFillsPageHeight() {
        val fontSize = 18f
        val lineHeight = fontSize * 1.5f + 8f
        val spacing = 10f
        val height = 650f
        val usable = height - 4f
        val pages = Pagination.paginateLines(sample, 340f, height, fontSize, lineHeight, spacing)

        assertTrue("should span multiple pages, got ${pages.size}", pages.size > 1)
        for ((i, page) in pages.dropLast(1).withIndex()) {
            val used = page.fold(0f) { acc, line -> acc + lineHeight + if (line.withParagraphSpacing) spacing else 0f }
            assertTrue("page $i usage $used / $usable too low", used >= usable * 0.78f)
            assertTrue("page $i overflow $used > $usable", used <= usable)
        }
        assertEquals(sample.replace("\n", ""), pages.flatten().joinToString("") { it.text })
    }

    @Test
    fun tabletDualColumnFillsPageHeight() {
        val fontSize = 18f
        val lineHeight = fontSize * 1.5f + 8f
        val spacing = 10f
        val height = 650f
        val usable = height - 4f
        val pages = Pagination.paginateLines(sample, 310f, height, fontSize, lineHeight, spacing)

        assertTrue("should span multiple pages, got ${pages.size}", pages.size > 1)
        for ((i, page) in pages.dropLast(1).withIndex()) {
            val used = page.fold(0f) { acc, line -> acc + lineHeight + if (line.withParagraphSpacing) spacing else 0f }
            assertTrue("dual page $i usage $used / $usable too low", used >= usable * 0.78f)
            assertTrue("dual page $i overflow $used > $usable", used <= usable)
        }
    }

    @Test
    fun cjkWidthIsWiderThanLatin() {
        assertTrue(Pagination.charWidth('中') >= 0.99f)
        assertTrue(Pagination.charWidth('a') < Pagination.charWidth('中') * 0.7f)
        assertTrue(Pagination.visualWidth("中文") > Pagination.visualWidth("ab"))
    }

    @Test
    fun measuredPaginationFillsPagesWithoutWastingLines() {
        val paraLines = (1..80).map { Pagination.MeasuredLine("实测行 $it", 30f) }
        val paragraphs = paraLines.chunked(3)
        val height = 512f
        val spacing = 10f
        val pages = Pagination.paginateMeasured(paragraphs, height, spacing)

        assertTrue("should span multiple pages, got ${pages.size}", pages.size > 1)
        for ((i, page) in pages.dropLast(1).withIndex()) {
            val used = page.fold(0f) { acc, block -> acc + block.heightPx }
            assertTrue("page $i usage $used / $height too low", used >= height - 30f)
            assertTrue("page $i overflow $used > $height", used <= height + 0.5f)
        }
        val rendered = pages.flatten().flatMap { it.lines }.joinToString("") { it.text }
        assertEquals(paraLines.joinToString("") { it.text }, rendered)
    }

    @Test
    fun paragraphSpacingNeverPushesLastLineToNextPage() {
        val paragraphs = listOf(
            listOf(Pagination.MeasuredLine("第一行", 30f), Pagination.MeasuredLine("第二行", 30f)),
            listOf(Pagination.MeasuredLine("下一段", 30f)),
        )
        // 60px 正文 + 0px 剩余，段距放不下：不应额外增页或丢行
        val pages = Pagination.paginateMeasured(paragraphs, 60f, 10f)
        assertEquals(2, pages.size)
        assertEquals("第一行\n第二行", pages[0].joinToString("\n") { it.text })
        assertEquals(0f, pages[0].fold(0f) { acc, block -> acc + block.paragraphSpacingPx }, 0.01f)
        assertEquals("下一段", pages[1].joinToString("\n") { it.text })
    }
}
