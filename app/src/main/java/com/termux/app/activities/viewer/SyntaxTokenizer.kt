package com.termux.app.activities.viewer

/**
 * Pure-JVM single-pass syntax tokenizer that protects comments and string literals
 * from being re-colored as keywords, types, numbers, annotations, or function calls.
 */
internal enum class SyntaxTokenType {
    KEYWORD,
    TYPE,
    FUNCTION,
    STRING,
    NUMBER,
    COMMENT,
    ANNOTATION
}

internal data class SyntaxToken(
    val type: SyntaxTokenType,
    val start: Int,
    val end: Int
)

private const val MAX_HIGHLIGHT_LENGTH = 80_000

private val HASH_COMMENT_EXTS = setOf(
    "py", "sh", "bash", "zsh", "yaml", "yml", "toml", "conf", "ini", "env", "properties", "rb", "r", "pl"
)

private val XML_COMMENT_EXTS = setOf("xml", "html", "htm", "xhtml", "svg", "md", "markdown")

private val SQL_COMMENT_EXTS = setOf("sql")

private val KEYWORDS = setOf(
    "const", "let", "var", "function", "def", "class", "import", "export", "from", "return",
    "if", "else", "elif", "for", "while", "do", "try", "catch", "finally", "async", "await",
    "pub", "fn", "val", "fun", "struct", "impl", "type", "interface", "enum", "object",
    "public", "private", "protected", "internal", "static", "final", "override", "suspend",
    "void", "package", "switch", "when", "case", "break", "continue", "new", "this", "super",
    "throw", "throws", "yield", "match", "select", "where", "in", "is", "as",
    "true", "false", "null", "undefined", "None", "True", "False", "nil", "self"
)

private val TYPES = setOf(
    "String", "Int", "Long", "Short", "Byte", "Char", "Boolean", "Float", "Double", "Unit",
    "Any", "Nothing", "Array", "List", "MutableList", "Map", "MutableMap", "Set", "MutableSet",
    "Promise", "Record", "Result", "Option", "Vec", "number", "string", "boolean", "any",
    "never", "unknown"
)

/**
 * Tokenizes [code] in a single forward pass based on file extension [ext].
 * Comments and string literals are consumed atomically so tokens inside them
 * are never emitted separately.
 */
internal fun tokenizeSyntax(code: String, ext: String): List<SyntaxToken> {
    if (code.isEmpty() || code.length > MAX_HIGHLIGHT_LENGTH) return emptyList()

    val normalizedExt = ext.lowercase()
    val useHashComment = normalizedExt in HASH_COMMENT_EXTS
    val useXmlComment = normalizedExt in XML_COMMENT_EXTS
    val useSqlComment = normalizedExt in SQL_COMMENT_EXTS
    val tokens = ArrayList<SyntaxToken>()
    val len = code.length
    var i = 0

    while (i < len) {
        val c = code[i]
        val next = if (i + 1 < len) code[i + 1] else '\u0000'

        // 1. Line & block comments
        when {
            useHashComment && c == '#' -> {
                val start = i
                i = advanceToNewline(code, i)
                tokens.add(SyntaxToken(SyntaxTokenType.COMMENT, start, i))
                continue
            }
            useSqlComment && c == '-' && next == '-' -> {
                val start = i
                i = advanceToNewline(code, i)
                tokens.add(SyntaxToken(SyntaxTokenType.COMMENT, start, i))
                continue
            }
            useXmlComment && c == '<' && code.startsWith("<!--", i) -> {
                val start = i
                val close = code.indexOf("-->", i + 4)
                i = if (close >= 0) close + 3 else len
                tokens.add(SyntaxToken(SyntaxTokenType.COMMENT, start, i))
                continue
            }
            !useHashComment && c == '/' && next == '/' -> {
                val start = i
                i = advanceToNewline(code, i)
                tokens.add(SyntaxToken(SyntaxTokenType.COMMENT, start, i))
                continue
            }
            !useHashComment && c == '/' && next == '*' -> {
                val start = i
                val close = code.indexOf("*/", i + 2)
                i = if (close >= 0) close + 2 else len
                tokens.add(SyntaxToken(SyntaxTokenType.COMMENT, start, i))
                continue
            }
        }

        // 2. String literals (triple-quoted first, then single/double/backtick with escapes)
        if (c == '"' && code.startsWith("\"\"\"", i)) {
            val start = i
            val close = code.indexOf("\"\"\"", i + 3)
            i = if (close >= 0) close + 3 else len
            tokens.add(SyntaxToken(SyntaxTokenType.STRING, start, i))
            continue
        }
        if (c == '\'' && code.startsWith("'''", i)) {
            val start = i
            val close = code.indexOf("'''", i + 3)
            i = if (close >= 0) close + 3 else len
            tokens.add(SyntaxToken(SyntaxTokenType.STRING, start, i))
            continue
        }
        if (c == '"' || c == '\'' || c == '`') {
            val start = i
            i = advanceQuotedLiteral(code, i, c)
            tokens.add(SyntaxToken(SyntaxTokenType.STRING, start, i))
            continue
        }

        // 3. Annotations / decorators (@Override, @Composable, @dataclass)
        if (c == '@' && i + 1 < len && isIdentStart(code[i + 1])) {
            val start = i
            i += 2
            while (i < len && isIdentPart(code[i])) i++
            tokens.add(SyntaxToken(SyntaxTokenType.ANNOTATION, start, i))
            continue
        }

        // 4. Numbers (hex, binary, octal, decimal, floats, exponents)
        if (c.isDigit()) {
            val start = i
            i = advanceNumber(code, i)
            tokens.add(SyntaxToken(SyntaxTokenType.NUMBER, start, i))
            continue
        }

        // 5. Identifiers: keywords, built-in types, and function calls
        if (isIdentStart(c)) {
            val start = i
            i++
            while (i < len && isIdentPart(code[i])) i++
            val word = code.substring(start, i)
            when {
                word in KEYWORDS -> tokens.add(SyntaxToken(SyntaxTokenType.KEYWORD, start, i))
                word in TYPES -> tokens.add(SyntaxToken(SyntaxTokenType.TYPE, start, i))
                isFollowedByOpenParen(code, i) -> tokens.add(SyntaxToken(SyntaxTokenType.FUNCTION, start, i))
            }
            continue
        }

        i++
    }

    return tokens
}

private fun advanceToNewline(code: String, start: Int): Int {
    val nl = code.indexOf('\n', start)
    return if (nl >= 0) nl else code.length
}

private fun advanceQuotedLiteral(code: String, start: Int, quote: Char): Int {
    val len = code.length
    var i = start + 1
    while (i < len) {
        val ch = code[i]
        if (ch == '\\' && i + 1 < len) {
            i += 2
            continue
        }
        if (ch == quote) {
            return i + 1
        }
        i++
    }
    return len
}

private fun advanceNumber(code: String, start: Int): Int {
    val len = code.length
    var i = start
    if (code[i] == '0' && i + 1 < len) {
        when (code[i + 1]) {
            'x', 'X' -> {
                i += 2
                while (i < len && (code[i].isHexDigit() || code[i] == '_')) i++
                return i
            }
            'b', 'B' -> {
                i += 2
                while (i < len && (code[i] == '0' || code[i] == '1' || code[i] == '_')) i++
                return i
            }
            'o', 'O' -> {
                i += 2
                while (i < len && (code[i] in '0'..'7' || code[i] == '_')) i++
                return i
            }
        }
    }
    while (i < len && (code[i].isDigit() || code[i] == '_')) i++
    if (i < len && code[i] == '.' && i + 1 < len && code[i + 1].isDigit()) {
        i++
        while (i < len && (code[i].isDigit() || code[i] == '_')) i++
    }
    if (i < len && (code[i] == 'e' || code[i] == 'E')) {
        var exp = i + 1
        if (exp < len && (code[exp] == '+' || code[exp] == '-')) exp++
        if (exp < len && code[exp].isDigit()) {
            i = exp
            while (i < len && code[i].isDigit()) i++
        }
    }
    if (i < len && code[i] in "fFdDlLuU") {
        i++
    }
    return i
}

private fun isFollowedByOpenParen(code: String, from: Int): Boolean {
    var i = from
    while (i < code.length && (code[i] == ' ' || code[i] == '\t')) i++
    return i < code.length && code[i] == '('
}

private fun isIdentStart(c: Char): Boolean = c.isLetter() || c == '_'

private fun isIdentPart(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
