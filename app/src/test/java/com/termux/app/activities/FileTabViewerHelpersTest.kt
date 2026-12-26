package com.termux.app.activities

import com.termux.app.activities.viewer.FileLoadState
import com.termux.app.activities.viewer.MarkdownHtmlTheme
import com.termux.app.activities.viewer.SyntaxTokenType
import com.termux.app.activities.viewer.buildOfflineMarkdownHtml
import com.termux.app.activities.viewer.canSaveFile
import com.termux.app.activities.viewer.findAllMatches
import com.termux.app.activities.viewer.isWithinRootDirectory
import com.termux.app.activities.viewer.replaceAllMatches
import com.termux.app.activities.viewer.tokenizeSyntax
import com.termux.app.activities.viewer.writeFileAtomically
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FileTabViewerHelpersTest {

    @Test
    fun canSaveFile_blocksLoadingAndReadErrorStates() {
        assertFalse(canSaveFile(FileLoadState.Loading))
        assertFalse(canSaveFile(FileLoadState.ReadError("Permission denied")))
        assertTrue(canSaveFile(FileLoadState.Loaded("hello")))
    }

    @Test
    fun writeFileAtomically_replacesContentWithoutLeavingTempFile() {
        val dir = Files.createTempDirectory("betermux-atomic").toFile()
        try {
            val file = File(dir, "notes.txt")
            file.writeText("old")
            val result = writeFileAtomically(file, "new content\n")
            assertTrue(result.isSuccess)
            assertEquals("new content\n", file.readText())
            assertEquals(listOf("notes.txt"), dir.list()?.toList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun isWithinRootDirectory_enforcesSeparatorBoundary() {
        val parent = Files.createTempDirectory("betermux-root-check").toFile()
        val root = File(parent, "app").apply { mkdirs() }
        val inside = File(root, "src/main.kt")
        val siblingPrefix = File(parent, "app2/secret.kt")
        try {
            assertTrue(isWithinRootDirectory(root, root))
            assertTrue(isWithinRootDirectory(inside, root))
            assertFalse(isWithinRootDirectory(siblingPrefix, root))
        } finally {
            parent.deleteRecursively()
        }
    }

    @Test
    fun tokenizeSyntax_protectsStringsAndCommentsFromKeywordHighlighting() {
        val code = """
            val s = "return fun 123" // class if 456
            /* while true 789 */
            return 42
        """.trimIndent()
        val tokens = tokenizeSyntax(code, "kt")

        val stringStart = code.indexOf("\"return fun 123\"")
        val lineCommentStart = code.indexOf("// class if 456")
        val blockCommentStart = code.indexOf("/* while true 789 */")
        val returnStart = code.lastIndexOf("return")

        assertTrue(tokens.any { it.type == SyntaxTokenType.STRING && it.start == stringStart })
        assertTrue(tokens.any { it.type == SyntaxTokenType.COMMENT && it.start == lineCommentStart })
        assertTrue(tokens.any { it.type == SyntaxTokenType.COMMENT && it.start == blockCommentStart })
        assertTrue(tokens.any { it.type == SyntaxTokenType.KEYWORD && it.start == returnStart })

        // No keyword or number token may overlap inside the string or comment ranges
        val stringRange = stringStart until (stringStart + "\"return fun 123\"".length)
        assertFalse(tokens.any { (it.type == SyntaxTokenType.KEYWORD || it.type == SyntaxTokenType.NUMBER) && it.start in stringRange })
    }

    @Test
    fun offlineMarkdownHtml_hasNoExternalCdnOrScriptsAndEscapesHtml() {
        val theme = MarkdownHtmlTheme(
            background = "#1A1917",
            surface = "#23211E",
            text = "#FAF9F6",
            textMuted = "#8A857C",
            heading = "#FAF9F6",
            accent = "#D97757",
            border = "#35322E",
            codeText = "#C9C5BD",
        )
        val html = buildOfflineMarkdownHtml(
            "# Hello\n\n<script>alert(1)</script>\n\n[ok](https://example.com) [bad](javascript:alert(1))",
            theme,
        )
        assertFalse(html.contains("cdn.jsdelivr.net"))
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("<h1>Hello</h1>"))
        assertFalse(html.contains("href=\"javascript:"))
    }

    @Test
    fun findAndReplaceHelpers_handleCaseInsensitiveMatches() {
        val text = "foo Bar FOO baz foo"
        val matches = findAllMatches(text, "foo", caseSensitive = false)
        assertEquals(3, matches.size)

        val (replaced, count) = replaceAllMatches(text, "foo", "qux", caseSensitive = false)
        assertEquals(3, count)
        assertEquals("qux Bar qux baz qux", replaced)
    }
}
