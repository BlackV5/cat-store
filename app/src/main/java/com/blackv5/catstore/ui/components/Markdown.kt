package com.blackv5.catstore.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Release 说明的轻量 markdown 渲染。
 *
 * GitHub 的 release body 基本就是 GitHub Flavored Markdown；这里实现最常用的子集：
 * 标题、段落、有序/无序/任务列表、行内代码与代码块、引用、分隔线、表格、加粗/斜体/删除线/链接。
 *
 * 排版约定（之前每块都是同一种 bodyMedium + 全局 7dp 间距，标题和正文糊在一起、列表还容易
 * 错位，读起来很乱）：
 * - 统一的纵向节奏：块间 8dp；标题比正文大一号并加粗，一级标题上方再多留 6dp 分组；
 * - 正文统一 21sp 行高，列表项悬挂缩进 22dp、内容列 `weight(1f)` 保证换行对齐；
 * - 代码块等宽 12sp 且可横向滚动（长命令不再被硬折行）；
 * - 表格按列对齐渲染成浅底卡片，表头加粗并带分隔线；
 * - 折叠预览用 [markdownPreview] 输出纯文本，不再露出 `##` / `**` 这类标记。
 */
@Composable
fun CatMarkdown(
    text: String,
    modifier: Modifier = Modifier,
) {
    val blocks = rememberMarkdown(text)
    val schemes = MaterialTheme.colorScheme
    val linkColor = schemes.primary
    val codeBackground = schemes.surfaceVariant.copy(alpha = 0.7f)
    val body = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = inline(block.text, linkColor, codeBackground, schemes.onSurface),
                        style = style.copy(fontWeight = FontWeight.SemiBold, lineHeight = style.fontSize * 1.35f),
                        color = schemes.onSurface,
                        modifier = Modifier.padding(
                            top = when {
                                index == 0 -> 0.dp
                                block.level <= 2 -> 6.dp
                                else -> 2.dp
                            },
                        ),
                    )
                }

                is MdBlock.Paragraph -> Text(
                    text = inline(block.text, linkColor, codeBackground, schemes.onSurface),
                    style = body,
                    color = schemes.onSurfaceVariant,
                )

                is MdBlock.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.items.forEachIndexed { itemIndex, item ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (block.ordered) "${block.start + itemIndex}." else "•",
                                style = body,
                                color = schemes.onSurfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.width(22.dp),
                            )
                            Text(
                                text = inline(item, linkColor, codeBackground, schemes.onSurface),
                                style = body,
                                color = schemes.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                is MdBlock.Code -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(codeBackground)
                    .padding(PaddingValues(horizontal = 12.dp, vertical = 10.dp)),
                ) {
                    Text(
                        text = block.code,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        ),
                        color = schemes.onSurface,
                        softWrap = false,
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }

                is MdBlock.Quote -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(schemes.outlineVariant, RoundedCornerShape(2.dp)),
                    )
                    Text(
                        text = inline(block.text, linkColor, codeBackground, schemes.onSurface),
                        style = body,
                        color = schemes.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    )
                }

                is MdBlock.Table -> MarkdownTable(
                    rows = block.rows,
                    linkColor = linkColor,
                    codeBackground = codeBackground,
                )

                MdBlock.Rule -> HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = schemes.outlineVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    rows: List<List<String>>,
    linkColor: Color,
    codeBackground: Color,
) {
    val schemes = MaterialTheme.colorScheme
    val columns = rows.maxOfOrNull { it.size } ?: 0
    if (columns == 0) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(schemes.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEachIndexed { rowIndex, cells ->
            val header = rowIndex == 0 && rows.size > 1
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (column in 0 until columns) {
                    Text(
                        text = inline(
                            cells.getOrNull(column).orEmpty(),
                            linkColor,
                            codeBackground,
                            schemes.onSurface,
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal,
                            lineHeight = 17.sp,
                        ),
                        color = if (header) schemes.onSurface else schemes.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (header) {
                HorizontalDivider(color = schemes.outlineVariant.copy(alpha = 0.6f))
            }
        }
    }
}

/**
 * 折叠状态用的一行纯文本预览：先解析成块再拼文字，markdown 记号（`##`、`**`、反引号、
 * 链接地址）全部去掉，只留内容。
 */
fun markdownPreview(text: String, limit: Int): String {
    val blocks = parseMarkdown(text)
    val builder = StringBuilder()
    fun add(part: String) {
        val clean = part.trim()
        if (clean.isEmpty()) return
        if (builder.isNotEmpty()) builder.append(' ')
        builder.append(clean)
    }
    blocks.forEach { block ->
        when (block) {
            is MdBlock.Heading -> add(block.text)
            is MdBlock.Paragraph -> add(block.text)
            is MdBlock.ListBlock -> block.items.forEach { add(it) }
            is MdBlock.Code -> add(block.code.replace('\n', ' '))
            is MdBlock.Quote -> add(block.text)
            is MdBlock.Table -> block.rows.forEach { row -> add(row.joinToString(" · ")) }
            MdBlock.Rule -> Unit
        }
    }
    val plain = stripInline(builder.toString())
    return if (plain.length > limit) plain.take(limit).trimEnd() + "…" else plain
}

@Composable
private fun rememberMarkdown(text: String): List<MdBlock> =
    remember(text) { parseMarkdown(text) }

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class ListBlock(val items: List<String>, val ordered: Boolean, val start: Int) : MdBlock
    data class Code(val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

private val HEADING = Regex("""^(#{1,6})\s+(.*)$""")
private val ORDERED = Regex("""^(\d{1,2})[.)]\s+(.*)$""")
private val BULLET = Regex("""^[-*+]\s+(.*)$""")
private val TASK = Regex("""^\[( |x|X)\]\s+(.*)$""")
private val TABLE_SEPARATOR = Regex("""^\|?[\s:|-]+\|?$""")
private val INLINE_LINK = Regex("""\[([^\]]+)]\((https?://[^)]+)\)""")
private val MARKUP_CHARS = Regex("""[*_~`>#]+""")
private val SPACES = Regex("""\s+""")

private fun parseMarkdown(source: String): List<MdBlock> {
    val lines = source.replace("\r\n", "\n").replace("\r", "\n").lines()
    val blocks = mutableListOf<MdBlock>()
    val paragraph = StringBuilder()
    var index = 0

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks += MdBlock.Paragraph(deEmoji(paragraph.toString().trim()))
            paragraph.setLength(0)
        }
    }

    while (index < lines.size) {
        val raw = lines[index]
        val line = raw.trimEnd()
        val trimmed = line.trim()

        when {
            trimmed.startsWith("```") -> {
                flushParagraph()
                val code = StringBuilder()
                index++
                while (index < lines.size && !lines[index].trim().startsWith("```")) {
                    code.appendLine(lines[index].trimEnd())
                    index++
                }
                blocks += MdBlock.Code(code.toString().trimEnd())
                index++
            }

            trimmed.isEmpty() -> {
                flushParagraph()
                index++
            }

            HEADING.matches(trimmed) -> {
                flushParagraph()
                val match = HEADING.matchEntire(trimmed)!!
                blocks += MdBlock.Heading(match.groupValues[1].length, deEmoji(match.groupValues[2].trim()))
                index++
            }

            trimmed == "---" || trimmed == "***" || trimmed == "___" -> {
                flushParagraph()
                blocks += MdBlock.Rule
                index++
            }

            trimmed.startsWith(">") -> {
                flushParagraph()
                val quote = StringBuilder(trimmed.removePrefix(">").trim())
                index++
                while (index < lines.size && lines[index].trim().startsWith(">")) {
                    quote.append(' ').append(lines[index].trim().removePrefix(">").trim())
                    index++
                }
                blocks += MdBlock.Quote(deEmoji(quote.toString()))
            }

            BULLET.matches(trimmed) || ORDERED.matches(trimmed) -> {
                flushParagraph()
                val items = mutableListOf<String>()
                var ordered = false
                var start = 1
                while (index < lines.size) {
                    val current = lines[index].trim()
                    val orderedMatch = ORDERED.matchEntire(current)
                    val bulletMatch = BULLET.matchEntire(current)
                    if (orderedMatch != null) {
                        if (items.isEmpty()) {
                            ordered = true
                            start = orderedMatch.groupValues[1].toIntOrNull() ?: 1
                        }
                        items += deEmoji(orderedMatch.groupValues[2])
                        index++
                    } else if (bulletMatch != null) {
                        var content = bulletMatch.groupValues[1]
                        val task = TASK.matchEntire(content.trim())
                        if (task != null) {
                            content = if (task.groupValues[1].isBlank()) "☐ ${task.groupValues[2]}" else "☑ ${task.groupValues[2]}"
                        }
                        items += deEmoji(content)
                        index++
                    } else if (current.isEmpty()) {
                        index++
                        if (index < lines.size) {
                            val next = lines[index].trim()
                            if (!ORDERED.matches(next) && !BULLET.matches(next)) break
                        } else {
                            break
                        }
                    } else if (current.startsWith("  ") || current.startsWith("\t")) {
                        // 续行：并到上一条
                        if (items.isNotEmpty()) items[items.lastIndex] = items.last().trimEnd() + " " + current
                        index++
                    } else {
                        break
                    }
                }
                if (items.isNotEmpty()) blocks += MdBlock.ListBlock(items, ordered, start)
            }

            trimmed.startsWith("|") -> {
                flushParagraph()
                val rows = mutableListOf<List<String>>()
                while (index < lines.size && lines[index].trim().startsWith("|")) {
                    val row = lines[index].trim()
                    index++
                    if (TABLE_SEPARATOR.matches(row)) continue
                    val cells = row.trim('|').split('|').map { deEmoji(it.trim()) }
                    if (cells.any { it.isNotEmpty() }) rows += cells
                }
                if (rows.isNotEmpty()) blocks += MdBlock.Table(rows)
            }

            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(trimmed)
                index++
            }
        }
    }
    flushParagraph()
    return blocks
}

/** 常见 emoji shortcode 直接去掉，避免 release 里出现 `:rocket:` 这种原文。 */
private fun deEmoji(text: String): String =
    text.replace(Regex(""":[\w+-]{2,30}:"""), "").trim()

/** 折叠预览用：把行内标记与裸链接压掉。 */
private fun stripInline(text: String): String {
    var value = text.replace(INLINE_LINK, "$1")
    value = value.replace(Regex("""https?://\S+"""), "")
    value = value.replace(MARKUP_CHARS, "")
    value = value.replace(SPACES, " ").trim()
    return value
}

private fun inline(
    text: String,
    linkColor: Color,
    codeBackground: Color,
    emphasisColor: Color,
): AnnotatedString =
    buildAnnotatedString {
        var index = 0
        // 加粗同时换成正文主色：正文是 onSurfaceVariant，粗体只加粗细不够显眼。
        val bold = SpanStyle(fontWeight = FontWeight.Bold, color = emphasisColor)
        val italic = SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        val strike = SpanStyle(textDecoration = TextDecoration.LineThrough)
        val code = SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground, fontSize = 12.sp)

        fun appendStyled(style: SpanStyle, body: String) {
            withStyle(style) { append(body) }
        }

        while (index < text.length) {
            val rest = text.substring(index)
            when {
                rest.startsWith("**") || rest.startsWith("__") -> {
                    val marker = rest.take(2)
                    val end = rest.indexOf(marker, 2)
                    if (end > 0) {
                        appendStyled(bold, rest.substring(2, end))
                        index += end + 2
                    } else {
                        append(rest.first())
                        index++
                    }
                }

                rest.startsWith("~~") -> {
                    val end = rest.indexOf("~~", 2)
                    if (end > 0) {
                        appendStyled(strike, rest.substring(2, end))
                        index += end + 2
                    } else {
                        append(rest.first())
                        index++
                    }
                }

                rest.first() == '`' -> {
                    val end = rest.indexOf('`', 1)
                    if (end > 0) {
                        appendStyled(code, rest.substring(1, end))
                        index += end + 1
                    } else {
                        append('`')
                        index++
                    }
                }

                rest.first() == '*' || rest.first() == '_' -> {
                    val marker = rest.first()
                    val end = rest.indexOf(marker, 1)
                    if (end > 1) {
                        appendStyled(italic, rest.substring(1, end))
                        index += end + 1
                    } else {
                        append(marker)
                        index++
                    }
                }

                rest.first() == '[' -> {
                    val close = rest.indexOf(']')
                    val open = if (close > 0 && rest.getOrNull(close + 1) == '(') rest.indexOf(')', close + 1) else -1
                    if (close > 0 && open > close) {
                        val label = rest.substring(1, close)
                        val url = rest.substring(close + 2, open).trim()
                        if (url.startsWith("http", ignoreCase = true)) {
                            withLink(
                                LinkAnnotation.Url(
                                    url = url,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = linkColor,
                                            textDecoration = TextDecoration.None,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    ),
                                ),
                            ) { append(label) }
                            index += open + 1
                        } else {
                            append(label)
                            index += open + 1
                        }
                    } else {
                        append('[')
                        index++
                    }
                }

                rest.startsWith("http://") || rest.startsWith("https://") -> {
                    val url = rest.takeWhile { !it.isWhitespace() && it != ')' && it != '>' }
                    withLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(color = linkColor, textDecoration = TextDecoration.None),
                            ),
                        ),
                    ) { append(url.trimEnd('.', ',', ';', '。', '，')) }
                    index += url.length
                }

                else -> {
                    append(rest.first())
                    index++
                }
            }
        }
    }
