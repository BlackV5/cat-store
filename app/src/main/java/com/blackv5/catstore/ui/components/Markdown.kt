package com.blackv5.catstore.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
 * GitHub 的 release body 基本就是 GitHub Flavored Markdown；这里只实现它最常用的子集：
 * 标题、段落、有序/无序/任务列表、行内代码与代码块、引用、分隔线、表格行、加粗/斜体/删除线/链接。
 * 目标是「读起来和 GitHub 页面一样」，而不是完整的 markdown 解析器 —— 未知语法原样按段落显示。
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

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> Text(
                    text = inline(block.text, linkColor, codeBackground),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp)
                    },
                    color = schemes.onSurface,
                    modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 0.dp),
                )

                is MdBlock.Paragraph -> Text(
                    text = inline(block.text, linkColor, codeBackground),
                    style = MaterialTheme.typography.bodyMedium,
                    color = schemes.onSurfaceVariant,
                )

                is MdBlock.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    block.items.forEachIndexed { index, item ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (block.ordered) "${block.start + index}." else "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = schemes.onSurfaceVariant,
                                modifier = Modifier.width(20.dp),
                            )
                            Text(
                                text = inline(item, linkColor, codeBackground),
                                style = MaterialTheme.typography.bodyMedium,
                                color = schemes.onSurfaceVariant,
                            )
                        }
                    }
                }

                is MdBlock.Code -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(codeBackground, RoundedCornerShape(10.dp))
                        .padding(PaddingValues(horizontal = 10.dp, vertical = 8.dp)),
                ) {
                    Text(
                        text = block.code,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        ),
                        color = schemes.onSurface,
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
                        text = inline(block.text, linkColor, codeBackground),
                        style = MaterialTheme.typography.bodyMedium,
                        color = schemes.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                MdBlock.Rule -> HorizontalDivider(
                    modifier = Modifier.padding(vertical = 2.dp),
                    color = schemes.outlineVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun rememberMarkdown(text: String): List<MdBlock> =
    androidx.compose.runtime.remember(text) { parseMarkdown(text) }

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class ListBlock(val items: List<String>, val ordered: Boolean, val start: Int) : MdBlock
    data class Code(val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data object Rule : MdBlock
}

private val HEADING = Regex("""^(#{1,6})\s+(.*)$""")
private val ORDERED = Regex("""^(\d{1,2})[.)]\s+(.*)$""")
private val BULLET = Regex("""^[-*+]\s+(.*)$""")
private val TASK = Regex("""^\[( |x|X)\]\s+(.*)$""")

private fun parseMarkdown(source: String): List<MdBlock> {
    val lines = source.replace("\r\n", "\n").replace("\r", "\n").lines()
    val blocks = mutableListOf<MdBlock>()
    val paragraph = StringBuilder()
    var index = 0

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks += MdBlock.Paragraph(paragraph.toString().trim())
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
                blocks += MdBlock.Quote(quote.toString())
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
                        items += orderedMatch.groupValues[2]
                        index++
                    } else if (bulletMatch != null) {
                        var content = bulletMatch.groupValues[1]
                        val task = TASK.matchEntire(content.trim())
                        if (task != null) {
                            content = if (task.groupValues[1].isBlank()) "☐ ${task.groupValues[2]}" else "☑ ${task.groupValues[2]}"
                        }
                        items += content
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
                        if (items.isNotEmpty()) items[items.lastIndex] = items.last() + " " + current
                        index++
                    } else {
                        break
                    }
                }
                if (items.isNotEmpty()) blocks += MdBlock.ListBlock(items, ordered, start)
            }

            trimmed.startsWith("|") -> {
                flushParagraph()
                while (index < lines.size && lines[index].trim().startsWith("|")) {
                    val row = lines[index].trim()
                    index++
                    if (row.matches(Regex("""^\|[\s:|-]+\|?$"""))) continue
                    val cells = row.trim('|').split('|').map { it.trim() }.filter { it.isNotEmpty() }
                    if (cells.isNotEmpty()) blocks += MdBlock.Paragraph(cells.joinToString("  ·  "))
                }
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

private fun inline(text: String, linkColor: Color, codeBackground: Color): AnnotatedString =
    buildAnnotatedString {
        var index = 0
        val bold = SpanStyle(fontWeight = FontWeight.Bold)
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
