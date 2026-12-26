package com.termux.app.activities.viewer

/**
 * Pure-JVM 100% offline Markdown-to-HTML renderer.
 * Produces self-contained HTML with zero external CDN scripts, safely escaping raw HTML
 * and rejecting dangerous URL schemes (`javascript:`, `vbscript:`, `data:`).
 */
internal data class MarkdownHtmlTheme(
    val background: String,
    val surface: String,
    val text: String,
    val textMuted: String,
    val heading: String,
    val accent: String,
    val border: String,
    val codeText: String
)

internal fun escapeHtml(text: String): String = buildString(text.length) {
    for (c in text) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(c)
        }
    }
}

internal fun sanitizeUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val compact = trimmed.filterNot { it <= ' ' }
    val lower = compact.lowercase()
    if (lower.startsWith("javascript:") ||
        lower.startsWith("vbscript:") ||
        lower.startsWith("data:") ||
        lower.startsWith("file:")
    ) {
        return null
    }
    val colonIdx = lower.indexOf(':')
    if (colonIdx >= 0) {
        val firstSlash = lower.indexOf('/')
        val firstQuery = lower.indexOf('?')
        val firstHash = lower.indexOf('#')
        val firstDelim = listOf(firstSlash, firstQuery, firstHash)
            .filter { it >= 0 }
            .minOrNull() ?: Int.MAX_VALUE
        if (colonIdx < firstDelim) {
            val scheme = lower.substring(0, colonIdx)
            if (scheme !in setOf("http", "https", "mailto")) return null
        }
    }
    return escapeHtml(trimmed)
}

internal fun buildOfflineMarkdownHtml(markdown: String, theme: MarkdownHtmlTheme): String {
    val body = renderMarkdownToBodyHtml(markdown)
    return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=yes">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline';">
        <style>
        body {
            background-color: ${theme.background};
            color: ${theme.text};
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;
            font-size: 15px;
            line-height: 1.6;
            margin: 0;
            padding: 16px;
            word-wrap: break-word;
            overflow-wrap: break-word;
        }
        h1, h2, h3, h4, h5, h6 {
            color: ${theme.heading};
            font-weight: 600;
            margin-top: 22px;
            margin-bottom: 10px;
            line-height: 1.3;
        }
        h1, h2 {
            border-bottom: 1px solid ${theme.border};
            padding-bottom: 6px;
        }
        p {
            margin: 10px 0;
        }
        hr {
            border: 0;
            border-top: 1px solid ${theme.border};
            margin: 18px 0;
        }
        code {
            background-color: ${theme.surface};
            color: ${theme.codeText};
            border: 1px solid ${theme.border};
            padding: 1px 5px;
            border-radius: 4px;
            font-family: monospace;
            font-size: 86%;
        }
        pre {
            background-color: ${theme.surface};
            border: 1px solid ${theme.border};
            border-radius: 8px;
            padding: 12px;
            overflow-x: auto;
            margin: 14px 0;
        }
        pre code {
            background-color: transparent;
            color: ${theme.text};
            border: 0;
            padding: 0;
            font-size: 85%;
        }
        table {
            border-collapse: collapse;
            width: 100%;
            margin: 14px 0;
            display: block;
            overflow-x: auto;
        }
        th, td {
            border: 1px solid ${theme.border};
            padding: 8px 12px;
        }
        th {
            background-color: ${theme.surface};
            color: ${theme.heading};
            font-weight: 600;
        }
        blockquote {
            border-left: 3px solid ${theme.accent};
            color: ${theme.textMuted};
            background-color: ${theme.surface};
            margin: 12px 0;
            padding: 8px 14px;
            border-radius: 0 6px 6px 0;
        }
        blockquote p {
            margin: 4px 0;
        }
        ul, ol {
            padding-left: 22px;
            margin: 10px 0;
        }
        li {
            margin: 4px 0;
        }
        a {
            color: ${theme.accent};
            text-decoration: underline;
        }
        del {
            color: ${theme.textMuted};
        }
        .md-img {
            display: inline-block;
            color: ${theme.textMuted};
            border: 1px dashed ${theme.border};
            padding: 2px 6px;
            border-radius: 4px;
            font-size: 90%;
        }
        .md-task {
            font-family: monospace;
            margin-right: 4px;
            color: ${theme.accent};
        }
        .mermaid-block {
            background-color: ${theme.surface};
            border: 1px solid ${theme.border};
            border-radius: 8px;
            margin: 14px 0;
            overflow: hidden;
        }
        .mermaid-label {
            font-size: 11px;
            font-weight: 600;
            text-transform: uppercase;
            letter-spacing: 0.4px;
            color: ${theme.textMuted};
            padding: 6px 12px;
            border-bottom: 1px solid ${theme.border};
        }
        .mermaid-block pre {
            border: 0;
            border-radius: 0;
            margin: 0;
        }
        </style>
        </head>
        <body>
        $body
        </body>
        </html>
    """.trimIndent()
}

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+?)\\s*#*$")
private val HR_REGEX = Regex("^(\\*{3,}|-{3,}|_{3,})\\s*$")
private val UNORDERED_ITEM_REGEX = Regex("^\\s*[-*+]\\s+(.*)$")
private val ORDERED_ITEM_REGEX = Regex("^\\s*\\d+\\.\\s+(.*)$")
private val TASK_CHECKED_REGEX = Regex("^\\[[xX]]\\s+(.*)$")
private val TASK_UNCHECKED_REGEX = Regex("^\\[\\s]\\s+(.*)$")
private val FENCE_START_REGEX = Regex("^(`{3,}|~{3,})\\s*([A-Za-z0-9_+-]*).*$")
private val TABLE_DELIMITER_CELL_REGEX = Regex("^:?-{3,}:?$")

internal fun renderMarkdownToBodyHtml(markdown: String): String {
    val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val out = StringBuilder(markdown.length * 2)
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // 1. Fenced code blocks (``` or ~~~)
        val fenceMatch = FENCE_START_REGEX.matchEntire(trimmed)
        if (fenceMatch != null) {
            val fence = fenceMatch.groupValues[1]
            val fenceChar = fence[0]
            val lang = fenceMatch.groupValues[2].lowercase()
            val codeLines = ArrayList<String>()
            i++
            while (i < lines.size) {
                val closeTrim = lines[i].trim()
                if (closeTrim.length >= fence.length && closeTrim.all { it == fenceChar }) {
                    i++
                    break
                }
                codeLines.add(lines[i])
                i++
            }
            val escapedCode = escapeHtml(codeLines.joinToString("\n"))
            if (lang == "mermaid") {
                out.append("<div class=\"mermaid-block\"><div class=\"mermaid-label\">Mermaid diagram (offline)</div><pre><code>")
                    .append(escapedCode)
                    .append("</code></pre></div>\n")
            } else {
                val cls = if (lang.isNotEmpty()) " class=\"language-${escapeHtml(lang)}\"" else ""
                out.append("<pre><code").append(cls).append(">")
                    .append(escapedCode)
                    .append("</code></pre>\n")
            }
            continue
        }

        // 2. Headings (# .. ######)
        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            val text = renderInlineMarkdown(headingMatch.groupValues[2])
            out.append("<h").append(level).append(">").append(text).append("</h").append(level).append(">\n")
            i++
            continue
        }

        // 3. Horizontal rule
        if (HR_REGEX.matches(trimmed)) {
            out.append("<hr/>\n")
            i++
            continue
        }

        // 4. Table (header row followed by delimiter row)
        if (i + 1 < lines.size && isTableDelimiterRow(lines[i + 1]) && line.contains('|')) {
            val headerCells = splitTableRow(line)
            val alignments = parseTableAlignments(lines[i + 1])
            out.append("<table><thead><tr>")
            headerCells.forEachIndexed { col, cell ->
                val alignAttr = alignments.getOrNull(col)?.let { " style=\"text-align:$it\"" } ?: ""
                out.append("<th").append(alignAttr).append(">")
                    .append(renderInlineMarkdown(cell))
                    .append("</th>")
            }
            out.append("</tr></thead><tbody>")
            i += 2
            while (i < lines.size && lines[i].trim().isNotEmpty() && lines[i].contains('|')) {
                val rowCells = splitTableRow(lines[i])
                out.append("<tr>")
                val cols = maxOf(headerCells.size, rowCells.size)
                for (col in 0 until cols) {
                    val alignAttr = alignments.getOrNull(col)?.let { " style=\"text-align:$it\"" } ?: ""
                    val cellText = rowCells.getOrNull(col) ?: ""
                    out.append("<td").append(alignAttr).append(">")
                        .append(renderInlineMarkdown(cellText))
                        .append("</td>")
                }
                out.append("</tr>")
                i++
            }
            out.append("</tbody></table>\n")
            continue
        }

        // 5. Blockquote
        if (trimmed.startsWith(">")) {
            val quoteLines = ArrayList<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").removePrefix(" "))
                i++
            }
            out.append("<blockquote>")
                .append(renderMarkdownToBodyHtml(quoteLines.joinToString("\n")))
                .append("</blockquote>\n")
            continue
        }

        // 6. Unordered list
        if (UNORDERED_ITEM_REGEX.matches(line)) {
            out.append("<ul>\n")
            while (i < lines.size) {
                val m = UNORDERED_ITEM_REGEX.matchEntire(lines[i]) ?: break
                val itemText = m.groupValues[1]
                val checked = TASK_CHECKED_REGEX.matchEntire(itemText)
                val unchecked = TASK_UNCHECKED_REGEX.matchEntire(itemText)
                out.append("<li>")
                when {
                    checked != null -> out.append("<span class=\"md-task\">[x]</span>")
                        .append(renderInlineMarkdown(checked.groupValues[1]))
                    unchecked != null -> out.append("<span class=\"md-task\">[ ]</span>")
                        .append(renderInlineMarkdown(unchecked.groupValues[1]))
                    else -> out.append(renderInlineMarkdown(itemText))
                }
                out.append("</li>\n")
                i++
            }
            out.append("</ul>\n")
            continue
        }

        // 7. Ordered list
        if (ORDERED_ITEM_REGEX.matches(line)) {
            out.append("<ol>\n")
            while (i < lines.size) {
                val m = ORDERED_ITEM_REGEX.matchEntire(lines[i]) ?: break
                out.append("<li>").append(renderInlineMarkdown(m.groupValues[1])).append("</li>\n")
                i++
            }
            out.append("</ol>\n")
            continue
        }

        // 8. Paragraph
        val paraLines = ArrayList<String>()
        while (i < lines.size) {
            val cur = lines[i]
            val curTrim = cur.trim()
            if (curTrim.isEmpty() ||
                FENCE_START_REGEX.matches(curTrim) ||
                HEADING_REGEX.matches(curTrim) ||
                HR_REGEX.matches(curTrim) ||
                curTrim.startsWith(">") ||
                UNORDERED_ITEM_REGEX.matches(cur) ||
                ORDERED_ITEM_REGEX.matches(cur) ||
                (i + 1 < lines.size && isTableDelimiterRow(lines[i + 1]) && cur.contains('|'))
            ) {
                break
            }
            paraLines.add(curTrim)
            i++
        }
        if (paraLines.isNotEmpty()) {
            out.append("<p>")
                .append(paraLines.joinToString("<br/>\n") { renderInlineMarkdown(it) })
                .append("</p>\n")
        }
    }

    return out.toString()
}

private fun splitTableRow(line: String): List<String> {
    var trimmed = line.trim()
    if (trimmed.startsWith("|")) trimmed = trimmed.substring(1)
    if (trimmed.endsWith("|")) trimmed = trimmed.substring(0, trimmed.length - 1)
    return trimmed.split('|').map { it.trim() }
}

private fun isTableDelimiterRow(line: String): Boolean {
    if (!line.contains('|') && !line.contains('-')) return false
    val cells = splitTableRow(line)
    return cells.isNotEmpty() && cells.all { TABLE_DELIMITER_CELL_REGEX.matches(it) }
}

private fun parseTableAlignments(delimiterLine: String): List<String?> {
    return splitTableRow(delimiterLine).map { cell ->
        val left = cell.startsWith(":")
        val right = cell.endsWith(":")
        when {
            left && right -> "center"
            right -> "right"
            left -> "left"
            else -> null
        }
    }
}

private val INLINE_IMAGE_REGEX = Regex("!\\[([^\\]]*)]\\(([^)]+)\\)")
private val INLINE_LINK_REGEX = Regex("\\[([^\\]]+)]\\(([^)]+)\\)")
private val BOLD_ITALIC_STAR_REGEX = Regex("\\*\\*\\*(.+?)\\*\\*\\*")
private val BOLD_ITALIC_UNDER_REGEX = Regex("___(.+?)___")
private val BOLD_STAR_REGEX = Regex("\\*\\*(.+?)\\*\\*")
private val BOLD_UNDER_REGEX = Regex("__(.+?)__")
private val ITALIC_STAR_REGEX = Regex("(?<!\\*)\\*(?!\\s)(.+?)(?<!\\s)\\*(?!\\*)")
private val ITALIC_UNDER_REGEX = Regex("(?<![A-Za-z0-9_])_(?!\\s)(.+?)(?<!\\s)_(?![A-Za-z0-9_])")
private val STRIKE_REGEX = Regex("~~(.+?)~~")

/**
 * Renders inline Markdown safely: extracts inline code spans first so raw HTML
 * and Markdown markers inside backticks are preserved verbatim and escaped.
 */
internal fun renderInlineMarkdown(raw: String): String {
    val placeholders = ArrayList<String>()
    fun stash(html: String): String {
        val token = "\u0000MD${placeholders.size}\u0000"
        placeholders.add(html)
        return token
    }

    // 1. Stash inline code spans (`...`) verbatim
    val codeBuf = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        if (raw[i] == '`') {
            var tickCount = 0
            while (i + tickCount < raw.length && raw[i + tickCount] == '`') tickCount++
            val delim = raw.substring(i, i + tickCount)
            val closeIdx = raw.indexOf(delim, i + tickCount)
            if (closeIdx >= 0) {
                val inner = raw.substring(i + tickCount, closeIdx).trim()
                codeBuf.append(stash("<code>${escapeHtml(inner)}</code>"))
                i = closeIdx + tickCount
                continue
            }
        }
        codeBuf.append(raw[i])
        i++
    }

    // 2. Escape all remaining raw HTML before applying inline Markdown replacements
    var text = escapeHtml(codeBuf.toString())

    // 3. Images -> offline-safe badge (avoids remote loads)
    text = INLINE_IMAGE_REGEX.replace(text) { m ->
        val alt = m.groupValues[1].ifBlank { "image" }
        stash("<span class=\"md-img\">[Image: $alt]</span>")
    }

    // 4. Links -> sanitize scheme before rendering <a>
    text = INLINE_LINK_REGEX.replace(text) { m ->
        val label = m.groupValues[1]
        val rawUrl = m.groupValues[2]
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        val safeUrl = sanitizeUrl(rawUrl)
        if (safeUrl != null) {
            stash("<a href=\"$safeUrl\">$label</a>")
        } else {
            label
        }
    }

    // 5. Bold / italic / strikethrough
    text = BOLD_ITALIC_STAR_REGEX.replace(text, "<strong><em>$1</em></strong>")
    text = BOLD_ITALIC_UNDER_REGEX.replace(text, "<strong><em>$1</em></strong>")
    text = BOLD_STAR_REGEX.replace(text, "<strong>$1</strong>")
    text = BOLD_UNDER_REGEX.replace(text, "<strong>$1</strong>")
    text = STRIKE_REGEX.replace(text, "<del>$1</del>")
    text = ITALIC_STAR_REGEX.replace(text, "<em>$1</em>")
    text = ITALIC_UNDER_REGEX.replace(text, "<em>$1</em>")

    // 6. Restore stashed fragments
    var result = text
    for (idx in placeholders.indices.reversed()) {
        result = result.replace("\u0000MD$idx\u0000", placeholders[idx])
    }
    return result
}
