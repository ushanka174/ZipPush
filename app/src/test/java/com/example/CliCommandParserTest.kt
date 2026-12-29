package com.example

import com.example.domain.CliCommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CliCommandParserTest {

    @Test
    fun tokenize_handlesQuotesAndEscapes() {
        val result = CliCommandParser.tokenize("""git commit -m "feat: add \"zip\" support" 'single quoted'""").getOrThrow()
        assertEquals(
            listOf("git", "commit", "-m", """feat: add "zip" support""", "single quoted"),
            result,
        )
    }

    @Test
    fun tokenize_failsOnUnclosedQuoteOrTrailingEscape() {
        assertTrue(CliCommandParser.tokenize("""git commit -m "unclosed""").isFailure)
        assertTrue(CliCommandParser.tokenize("""echo hello\""").isFailure)
    }

    @Test
    fun parseEchoRedirection_supportsOverwriteAndAppend() {
        val overwrite = CliCommandParser.parseEchoRedirection("""echo "hello world" > docs/hi.txt""")
        assertEquals("hello world", overwrite?.content)
        assertEquals("docs/hi.txt", overwrite?.targetPath)
        assertFalse(overwrite?.append ?: true)

        val append = CliCommandParser.parseEchoRedirection("""echo line two >> notes.md""")
        assertEquals("line two", append?.content)
        assertEquals("notes.md", append?.targetPath)
        assertTrue(append?.append ?: false)

        assertNull(CliCommandParser.parseEchoRedirection("""echo "a > b""""))
        assertNull(CliCommandParser.parseEchoRedirection("ls -la"))
    }

    @Test
    fun resolveRepoPath_handlesRelativeParentAndRoot() {
        assertEquals("src/ui", CliCommandParser.resolveRepoPath("src", "ui"))
        assertEquals("src/Main.kt", CliCommandParser.resolveRepoPath("src/ui", "../Main.kt"))
        assertEquals("README.md", CliCommandParser.resolveRepoPath("src/ui", "/README.md"))
        assertEquals("", CliCommandParser.resolveRepoPath("src", ".."))
        assertNull(CliCommandParser.resolveRepoPath("", ".."))
    }
}
