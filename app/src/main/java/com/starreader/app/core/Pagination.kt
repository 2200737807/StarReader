package com.starreader.app.core

/**
 * 按真实容器尺寸与段落间距分页。
 * 所有尺寸以 dp 为单位，字宽以 em 为单位（1em = fontSize）。
 * 段距按真实 paragraphSpacingDp 计入高度，避免旧实现按「一整行」扣减造成平板半页留白。
 */
object Pagination {

    private fun isWide(ch: Char): Boolean {
        val code = ch.code
        return code in 0x1100..0x115F ||
            code in 0x2E80..0xA4CF ||
            code in 0xAC00..0xD7A3 ||
            code in 0xF900..0xFAFF ||
            code in 0xFE10..0xFE6F ||
            code in 0xFF00..0xFF60 ||
            code in 0xFFE0..0xFFE6 ||
            code in 0x20000..0x3FFFD
    }

    /** 估算单个字符宽度（em）：CJK 全角约 1em，拉丁字符约 0.55em。 */
    fun charWidth(ch: Char): Float = when {
        ch == ' ' -> 0.32f
        ch == '\t' -> 1.0f
        ch in ".,;:!|'`iIl1" -> 0.32f
        ch in "mwMW@" -> 0.85f
        isWide(ch) -> 1.0f
        ch.isUpperCase() -> 0.68f
        else -> 0.54f
    }

    fun visualWidth(text: String): Float {
        var sum = 0f
        for (ch in text) sum += charWidth(ch)
        return sum
    }

    private val noLineStart = setOf('，', '。', '、', '；', '：', '！', '？', '）', '】', '》', '」', '』', '”', '’',
        ',', '.', ';', ':', '!', '?', ')', ']', '}')

    /** 按视觉宽度折行，并处理常见标点避头。 */
    fun splitByWidth(text: String, maxEm: Float): List<String> {
        if (maxEm <= 0.5f) return listOf(text)
        val lines = mutableListOf<String>()
        val sb = StringBuilder()
        var width = 0f
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val w = charWidth(ch)
            if (width + w > maxEm && sb.isNotEmpty()) {
                if (ch in noLineStart && sb.length > 1) {
                    val last = sb[sb.length - 1]
                    sb.deleteCharAt(sb.length - 1)
                    lines.add(sb.toString())
                    sb.setLength(0)
                    sb.append(last).append(ch)
                    width = charWidth(last) + w
                    i++
                    continue
                }
                lines.add(sb.toString())
                sb.setLength(0)
                width = 0f
            }
            sb.append(ch)
            width += w
            i++
        }
        if (sb.isNotEmpty()) lines.add(sb.toString())
        return lines.ifEmpty { listOf("") }
    }

    /**
     * 将章节正文按一栏可视尺寸分页。
     *
     * @param content 章节正文
     * @param columnWidthDp 单栏可用宽度（已扣除左右边距与中缝）
     * @param heightDp 正文区可用高度（已扣除上下边距）
     * @param fontSizeSp 字号
     * @param lineHeightDp 行高（fontSize * 1.5 + lineSpacing）
     * @param paragraphSpacingDp 段距
     */
    fun paginateLines(
        content: String,
        columnWidthDp: Float,
        heightDp: Float,
        fontSizeSp: Float,
        lineHeightDp: Float,
        paragraphSpacingDp: Float,
    ): List<List<PageLine>> {
        val usableHeight = (heightDp - 4f).coerceAtLeast(lineHeightDp)
        val maxEm = ((columnWidthDp - 4f) / fontSizeSp.coerceAtLeast(8f)).coerceAtLeast(6f)
        val paras = content.split(Regex("\\r?\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        if (paras.isEmpty()) return listOf(listOf(PageLine("", false)))

        val pages = mutableListOf<MutableList<PageLine>>()
        var page = mutableListOf<PageLine>()
        var used = 0f

        fun flush() {
            if (page.isNotEmpty()) {
                pages.add(page)
                page = mutableListOf()
                used = 0f
            }
        }

        for ((pIndex, para) in paras.withIndex()) {
            val lines = splitByWidth(para, maxEm)
            for ((lIndex, line) in lines.withIndex()) {
                val lastOfPara = lIndex == lines.lastIndex
                val spacing = if (lastOfPara && pIndex != paras.lastIndex) paragraphSpacingDp else 0f
                val needed = lineHeightDp + spacing
                if (page.isNotEmpty() && used + needed > usableHeight) flush()
                page.add(PageLine(line, spacing > 0f))
                used += needed
            }
        }
        flush()
        return pages.ifEmpty { listOf(listOf(PageLine("", false))) }
    }

    data class PageLine(val text: String, val withParagraphSpacing: Boolean)

    /** 经真实文本测量得到的单行。heightPx 来自 TextMeasurer 的实测行高。 */
    data class MeasuredLine(val text: String, val heightPx: Float)

    /** 一页中的一个正文块：同一段落的连续若干行 + 段后间距。 */
    data class PageBlock(
        val lines: List<MeasuredLine>,
        val paragraphSpacingPx: Float = 0f,
    ) {
        val text: String get() = lines.joinToString("\n") { it.text }
        val heightPx: Float get() = lines.fold(0f) { acc, line -> acc + line.heightPx } + paragraphSpacingPx
    }

    /**
     * 按实测行高精确分页，彻底消除估算误差导致的底部空白。
     *
     * 关键规则：段距不足时省略段距而不是把整行推到下一页；段落可跨页并在页内合并为单个块，
     * 渲染与测量使用同一 TextStyle，页高利用率由实现保证。
     */
    fun paginateMeasured(
        paragraphs: List<List<MeasuredLine>>,
        heightPx: Float,
        paragraphSpacingPx: Float,
    ): List<List<PageBlock>> {
        val limit = heightPx.coerceAtLeast(1f)
        if (paragraphs.isEmpty()) {
            return listOf(listOf(PageBlock(listOf(MeasuredLine("", limit)))))
        }
        val pages = mutableListOf<MutableList<PageBlock>>()
        var page = mutableListOf<PageBlock>()
        var used = 0f

        fun flush() {
            if (page.isNotEmpty()) {
                pages.add(page)
                page = mutableListOf()
                used = 0f
            }
        }

        for ((pIndex, para) in paragraphs.withIndex()) {
            if (para.isEmpty()) continue
            val isLastPara = pIndex == paragraphs.lastIndex
            var lineIndex = 0
            while (lineIndex < para.size) {
                val start = lineIndex
                var blockHeight = 0f
                while (lineIndex < para.size) {
                    val lineHeight = para[lineIndex].heightPx.coerceAtLeast(1f)
                    if (used + blockHeight + lineHeight > limit + 0.5f) break
                    if (page.isEmpty() && blockHeight == 0f && lineHeight > limit) {
                        // 单行高于整页时强制放入，避免死循环
                        blockHeight += lineHeight
                        lineIndex++
                        break
                    }
                    blockHeight += lineHeight
                    lineIndex++
                }
                if (blockHeight == 0f) {
                    flush()
                    continue
                }
                val isParaEnd = lineIndex == para.size
                val wantedSpacing = if (isParaEnd && !isLastPara) paragraphSpacingPx else 0f
                // 空间不足以容纳段距时仅省略段距，不把已经放得下的正文行推向下一页
                val spacing = if (used + blockHeight + wantedSpacing <= limit + 0.5f) wantedSpacing else 0f
                page.add(PageBlock(para.subList(start, lineIndex), spacing))
                used += blockHeight + spacing
                if (!isParaEnd) flush()
            }
        }
        flush()
        return pages.ifEmpty { listOf(listOf(PageBlock(listOf(MeasuredLine("", limit))))) }
    }
}
