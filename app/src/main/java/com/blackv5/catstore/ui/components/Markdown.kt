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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Release 说明的轻量 markdown 渲染。
 *
 * GitHub 的 release body 就是 GitHub Flavored Markdown 拼 HTML，这里实现常用子集：
 * 标题（ATX / Setext）、段落、有序 / 无序 / 任务列表（含嵌套缩进）、行内代码与代码块、
 * 引用、分隔线、表格（含列对齐）、加粗 / 斜体 / 删除线 / 链接 / 图片 alt / 自动链接、
 * 引用式链接 `[text][id]` + `[id]: url`；HTML 注释（FlClash 把整份 changelog JSON 放在
 * `<!-- flclash:changelog:json ... -->` 里）、`<br>` / `<details>` / `<summary>` / `<img>`
 * 等标签和实体会被清洗成可读文本。
 *
 * 排版约定：
 * - 统一的纵向节奏：块间 8dp；标题比正文大一号并加粗，一级标题上方再多留 6dp 分组；
 * - 正文统一 21sp 行高，列表项悬挂缩进 22dp、内容列 `weight(1f)` 保证换行对齐，嵌套按层缩进；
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
                    block.items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (item.depth * 14).dp),
                        ) {
                            Text(
                                text = item.marker,
                                style = body,
                                color = schemes.onSurfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.width(22.dp),
                            )
                            Text(
                                text = inline(item.text, linkColor, codeBackground, schemes.onSurface),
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
                    alignments = block.alignments,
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
    alignments: List<TableAlign>,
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
                    val align = when (alignments.getOrNull(column)) {
                        TableAlign.Center -> TextAlign.Center
                        TableAlign.End -> TextAlign.End
                        else -> TextAlign.Start
                    }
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
                        textAlign = align,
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
 * 链接地址、图片、HTML 注释）全部去掉，只留内容。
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
            is MdBlock.ListBlock -> block.items.forEach { add(it.text) }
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

private enum class TableAlign { Start, Center, End }

private data class MdListItem(
    val text: String,
    val marker: String,
    val depth: Int,
)

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class ListBlock(val items: List<MdListItem>) : MdBlock
    data class Code(val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Table(val rows: List<List<String>>, val alignments: List<TableAlign>) : MdBlock
    data object Rule : MdBlock
}

private val CI = RegexOption.IGNORE_CASE

private val HEADING = Regex("""^(#{1,6})\s+(.*?)(?:\s+#+)?\s*$""")
private val ORDERED = Regex("""^(\d{1,3})[.)]\s+(.*)$""")
private val BULLET = Regex("""^[-*+]\s+(.*)$""")
private val TASK = Regex("""^\[( |x|X)]\s+(.*)$""")
private val RULE = Regex("""^(?:-{3,}|\*{3,}|_{3,}|(?:-\s+){2,}-?|\*\s+\*\s+\*.*)$""")
private val SETEXT = Regex("""^(?:={2,}|-{2,})$""")
private val TABLE_SEPARATOR = Regex("""^\|?[\s:|-]+\|?$""")
private val INLINE_LINK = Regex("""\[([^\]]+)]\((https?://[^)]+)\)""")
private val MARKUP_CHARS = Regex("""[*_~`>#]+""")
private val SPACES = Regex("""\s+""")

/** HTML 注释整段删掉：FlClash 把 changelog JSON 塞在 `<!-- flclash:changelog:json ... -->` 里。 */
private val HTML_COMMENT = Regex("""<!--[\s\S]*?-->""")
private val AUTOLINK = Regex("""<((?:https?://|mailto:)[^>\s]+)>""", CI)
private val HTML_HR = Regex("""<hr\b[^>]*>""", CI)
private val HTML_BR = Regex("""<br\s*/?>""", CI)
private val HTML_IMG = Regex("""<img\b[^>]*\balt\s*=\s*["']([^"']*)["'][^>]*>""", CI)
private val HTML_BLOCK_TAG = Regex(
    """</?(?:p|div|details|summary|section|article|ul|ol|li|h[1-6]|table|thead|tbody|tr|th|td|blockquote|pre)\b[^>]*>""",
    CI,
)
private val HTML_ANY_TAG = Regex("""<[^>]+>""")
private val NUMERIC_ENTITY = Regex("""&#(x[0-9a-fA-F]+|\d+);""")
private val LINK_DEFINITION = Regex("""^\s{0,3}\[([^\]]+)]:\s*(\S+)(?:\s+["'(].*)?$""")
private val REFERENCE_LINK = Regex("""\[([^\]]+)]\[([^\]]*)]""")
private val EMOJI_CODE = Regex(""":([a-z0-9_+-]*[a-z][a-z0-9_+-]*):""", CI)

private fun parseMarkdown(source: String): List<MdBlock> {
    val lines = resolveReferences(sanitize(source)).lines()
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
            trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                flushParagraph()
                val fence = if (trimmed.startsWith("~~~")) "~~~" else "```"
                val code = StringBuilder()
                index++
                while (index < lines.size && !lines[index].trim().startsWith(fence)) {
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

            SETEXT.matches(trimmed) -> {
                if (paragraph.isNotEmpty()) {
                    val level = if (trimmed.startsWith("=")) 1 else 2
                    val heading = deEmoji(paragraph.toString().trim())
                    paragraph.setLength(0)
                    blocks += MdBlock.Heading(level, heading)
                } else if (RULE.matches(trimmed)) {
                    blocks += MdBlock.Rule
                }
                index++
            }

            RULE.matches(trimmed) -> {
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
                val items = mutableListOf<MdListItem>()
                val counters = mutableMapOf<Int, Int>()
                while (index < lines.size) {
                    val rawLine = lines[index]
                    val current = rawLine.trim()
                    if (current.isEmpty()) {
                        // 空行后若还是列表项，视为同一个列表（松散列表）。
                        var probe = index + 1
                        while (probe < lines.size && lines[probe].isBlank()) probe++
                        if (probe < lines.size &&
                            (BULLET.matches(lines[probe].trim()) || ORDERED.matches(lines[probe].trim()))
                        ) {
                            index = probe
                            continue
                        }
                        break
                    }
                    val indent = indentWidth(rawLine)
                    val depth = when {
                        indent >= 4 -> 2
                        indent >= 1 -> 1
                        else -> 0
                    }
                    val orderedMatch = ORDERED.matchEntire(current)
                    val bulletMatch = BULLET.matchEntire(current)
                    if (orderedMatch != null) {
                        val number = orderedMatch.groupValues[1].toIntOrNull() ?: 1
                        counters.keys.filter { it > depth }.forEach { counters.remove(it) }
                        val expected = (counters[depth] ?: (number - 1)) + 1
                        counters[depth] = expected
                        items += MdListItem(deEmoji(orderedMatch.groupValues[2]), "$expected.", depth)
                        index++
                    } else if (bulletMatch != null) {
                        counters.keys.filter { it >= depth }.forEach { counters.remove(it) }
                        var content = bulletMatch.groupValues[1]
                        var marker = if (depth == 0) "•" else if (depth == 1) "◦" else "▪"
                        val task = TASK.matchEntire(content.trim())
                        if (task != null) {
                            marker = if (task.groupValues[1].isBlank()) "☐" else "☑"
                            content = task.groupValues[2]
                        }
                        items += MdListItem(deEmoji(content), marker, depth)
                        index++
                    } else if (indent >= 1 && items.isNotEmpty()) {
                        // 续行：并到上一条。
                        val last = items.last()
                        items[items.lastIndex] = last.copy(text = last.text.trimEnd() + " " + current)
                        index++
                    } else {
                        break
                    }
                }
                if (items.isNotEmpty()) blocks += MdBlock.ListBlock(items)
            }

            trimmed.startsWith("|") -> {
                flushParagraph()
                val rows = mutableListOf<List<String>>()
                var alignments = emptyList<TableAlign>()
                while (index < lines.size && lines[index].trim().startsWith("|")) {
                    val row = lines[index].trim()
                    index++
                    if (TABLE_SEPARATOR.matches(row)) {
                        alignments = parseAlignments(row)
                        continue
                    }
                    val cells = splitRow(row).map { deEmoji(it) }
                    if (cells.any { it.isNotEmpty() }) rows += cells
                }
                if (rows.isNotEmpty()) blocks += MdBlock.Table(rows, alignments)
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

private fun indentWidth(rawLine: String): Int {
    var width = 0
    for (ch in rawLine) {
        when (ch) {
            ' ' -> width++
            '\t' -> width += 4
            else -> return width
        }
    }
    return width
}

/** 表格行按未转义的 `|` 切分，`\|` 还原成普通竖线。 */
private fun splitRow(row: String): List<String> {
    val body = row.trim().removePrefix("|").removeSuffix("|")
    val cells = mutableListOf<String>()
    val cell = StringBuilder()
    var escaped = false
    for (ch in body) {
        when {
            escaped -> {
                cell.append(ch)
                escaped = false
            }
            ch == '\\' -> escaped = true
            ch == '|' -> {
                cells += cell.toString().trim()
                cell.setLength(0)
            }
            else -> cell.append(ch)
        }
    }
    cells += cell.toString().trim()
    return cells
}

private fun parseAlignments(separator: String): List<TableAlign> =
    splitRow(separator).map { cell ->
        val left = cell.startsWith(":")
        val right = cell.endsWith(":")
        when {
            left && right -> TableAlign.Center
            right -> TableAlign.End
            else -> TableAlign.Start
        }
    }

/**
 * 去掉 release 里混进来的 HTML：
 * - 注释整段删掉（FlClash 的 changelog JSON 就在注释里）；
 * - `<https://...>` 自动链接先剥掉尖括号，避免被当标签删掉；
 * - `<br>` 变换行，`<hr>` 变分隔线，`<summary>` / `<p>` / `<li>` 等块标签变独立行；
 * - 其余标签去掉只留文字，最后还原 `&amp;` `&#39;` 这类实体。
 */
private fun sanitize(source: String): String {
    var value = source.replace("\r\n", "\n").replace("\r", "\n")
    value = value.replace(HTML_COMMENT, "")
    value = value.replace(AUTOLINK, "$1")
    value = value.replace(HTML_HR, "\n---\n")
    value = value.replace(HTML_BR, "\n")
    value = value.replace(HTML_IMG, "$1")
    value = value.replace(HTML_BLOCK_TAG, "\n")
    value = value.replace(HTML_ANY_TAG, "")
    return decodeEntities(value)
}

private fun decodeEntities(text: String): String {
    var value = text
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
    value = NUMERIC_ENTITY.replace(value) { match ->
        val raw = match.groupValues[1]
        val code = if (raw.startsWith("x", ignoreCase = true)) {
            raw.substring(1).toIntOrNull(16)
        } else {
            raw.toIntOrNull()
        }
        if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
    }
    return value
}

/**
 * 引用式链接：收集 `[id]: url` 定义（同时删掉定义行），把 `[text][id]` 改写成行内形式。
 * GitHub release 里不少长说明用这种写法，不处理的话会原样露出 `[text][1]`。
 */
private fun resolveReferences(source: String): String {
    val lines = source.lines()
    val definitions = mutableMapOf<String, String>()
    val kept = mutableListOf<String>()
    for (line in lines) {
        val match = LINK_DEFINITION.matchEntire(line)
        if (match != null) {
            definitions[match.groupValues[1].trim().lowercase()] = match.groupValues[2].trim().trim('<', '>')
        } else {
            kept += line
        }
    }
    if (definitions.isEmpty()) return source
    return REFERENCE_LINK.replace(kept.joinToString("\n")) { match ->
        val label = match.groupValues[1]
        val id = match.groupValues[2].ifBlank { label }.lowercase()
        val url = definitions[id] ?: return@replace match.value
        "[$label]($url)"
    }
}

/** 常见 emoji shortcode 直接去掉，避免 release 里出现 `:rocket:` 这种原文。至少要含一个字母，别伤到 `12:30:45`。 */
private fun deEmoji(text: String): String = EMOJI_CODE.replace(text, "").trim()

/** 折叠预览用：把行内标记与裸链接压掉。 */
private fun stripInline(text: String): String {
    var value = text.replace(Regex("""!\[([^\]]*)]\([^)]*\)"""), "$1")
    value = value.replace(INLINE_LINK, "$1")
    value = value.replace(Regex("""https?://\S+"""), "")
    value = value.replace(MARKUP_CHARS, "")
    value = value.replace(SPACES, " ").trim()
    return value
}

private class InlineStyle(
    val linkColor: Color,
    val codeBackground: Color,
    val emphasisColor: Color,
)

private fun inline(
    text: String,
    linkColor: Color,
    codeBackground: Color,
    emphasisColor: Color,
): AnnotatedString {
    val style = InlineStyle(linkColor, codeBackground, emphasisColor)
    return buildAnnotatedString { appendInline(text, style) }
}

private fun AnnotatedString.Builder.appendInline(text: String, ctx: InlineStyle) {
    var index = 0
    // 加粗同时换成正文主色：正文是 onSurfaceVariant，粗体只加粗细不够显眼。
    val bold = SpanStyle(fontWeight = FontWeight.Bold, color = ctx.emphasisColor)
    val italic = SpanStyle(fontStyle = FontStyle.Italic)
    val strike = SpanStyle(textDecoration = TextDecoration.LineThrough)
    val code = SpanStyle(
        fontFamily = FontFamily.Monospace,
        background = ctx.codeBackground,
        fontSize = 12.sp,
        color = ctx.emphasisColor,
    )

    fun styled(style: SpanStyle, body: String) {
        withStyle(style) { appendInline(body, ctx) }
    }

    while (index < text.length) {
        val rest = text.substring(index)
        when {
            rest.startsWith("***") || rest.startsWith("___") -> {
                val marker = rest.take(3)
                val end = rest.indexOf(marker, 3)
                if (end > 0) {
                    styled(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            color = ctx.emphasisColor,
                        ),
                        rest.substring(3, end),
                    )
                    index += end + 3
                } else {
                    append(rest.first())
                    index++
                }
            }

            rest.startsWith("**") || rest.startsWith("__") -> {
                val marker = rest.take(2)
                val end = rest.indexOf(marker, 2)
                if (end > 0) {
                    styled(bold, rest.substring(2, end))
                    index += end + 2
                } else {
                    append(rest.first())
                    index++
                }
            }

            rest.startsWith("~~") -> {
                val end = rest.indexOf("~~", 2)
                if (end > 0) {
                    styled(strike, rest.substring(2, end))
                    index += end + 2
                } else {
                    append(rest.first())
                    index++
                }
            }

            rest.first() == '`' -> {
                val end = rest.indexOf('`', 1)
                if (end > 0) {
                    withStyle(code) { append(rest.substring(1, end)) }
                    index += end + 1
                } else {
                    append('`')
                    index++
                }
            }

            rest.startsWith("![") -> {
                val link = parseLink(rest, 1)
                if (link != null) {
                    // 没有图片加载：只保留 alt 文本，空 alt 的徽章直接不显示。
                    if (link.first.isNotBlank()) append(link.first.trim())
                    index += link.third
                } else {
                    append('!')
                    index++
                }
            }

            rest.first() == '[' -> {
                val link = parseLink(rest, 0)
                if (link != null) {
                    val (label, url, length) = link
                    if (url.startsWith("http", ignoreCase = true) || url.startsWith("mailto:", ignoreCase = true)) {
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = ctx.linkColor,
                                        textDecoration = TextDecoration.None,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                ),
                            ),
                        ) { appendInline(label, ctx) }
                    } else {
                        appendInline(label, ctx)
                    }
                    index += length
                } else {
                    append('[')
                    index++
                }
            }

            rest.first() == '*' || rest.first() == '_' -> {
                val marker = rest.first()
                val end = rest.indexOf(marker, 1)
                if (end > 1) {
                    styled(italic, rest.substring(1, end))
                    index += end + 1
                } else {
                    append(marker)
                    index++
                }
            }

            rest.startsWith("http://") || rest.startsWith("https://") -> {
                val raw = rest.takeWhile {
                    !it.isWhitespace() && it != ')' && it != '>' && it != '，' && it != '。'
                }
                val url = raw.trimEnd('.', ',', ';', ':', '!', '?', '、', '；', '，', '：')
                if (url.isEmpty()) {
                    append(rest.first())
                    index++
                } else {
                    withLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(color = ctx.linkColor, textDecoration = TextDecoration.None),
                            ),
                        ),
                    ) { append(url) }
                    index += url.length
                }
            }

            else -> {
                append(rest.first())
                index++
            }
        }
    }
}

/** 从 `rest[start]`（应为 `[`）解析 `[label](url)`，返回 (label, url, 消耗长度)。 */
private fun parseLink(rest: String, start: Int): Triple<String, String, Int>? {
    if (rest.getOrNull(start) != '[') return null
    val close = matching(rest, start, '[', ']')
    if (close <= start) return null
    if (rest.getOrNull(close + 1) != '(') return null
    val end = matching(rest, close + 1, '(', ')')
    if (end <= close + 1) return null
    val label = rest.substring(start + 1, close)
    val rawUrl = rest.substring(close + 2, end).trim()
    val url = rawUrl.substringBefore(' ').trim('<', '>')
    return Triple(label, url, end + 1)
}

private fun matching(text: String, open: Int, left: Char, right: Char): Int {
    var depth = 0
    for (index in open until text.length) {
        when (text[index]) {
            left -> depth++
            right -> {
                depth--
                if (depth == 0) return index
            }
        }
    }
    return -1
}
