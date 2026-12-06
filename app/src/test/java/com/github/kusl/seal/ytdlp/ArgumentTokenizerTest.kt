package com.github.kusl.seal.ytdlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ArgumentTokenizerTest {

    @Test
    fun `splits on any whitespace and drops empty input`() {
        assertEquals(listOf("-f", "best", "--no-part"), ArgumentTokenizer.tokenize("  -f\tbest \n --no-part  "))
        assertEquals(emptyList<String>(), ArgumentTokenizer.tokenize("   \n "))
    }

    @Test
    fun `keeps quoted text together`() {
        assertEquals(
            listOf("--extractor-args", "youtube:player_client=web,android", "-o", "%(title)s [%(id)s].%(ext)s"),
            ArgumentTokenizer.tokenize("""--extractor-args "youtube:player_client=web,android" -o '%(title)s [%(id)s].%(ext)s'"""),
        )
    }

    @Test
    fun `handles escapes inside and outside quotes`() {
        assertEquals(listOf("a b", "say \"hi\"", "back\\slash"), ArgumentTokenizer.tokenize("""a\ b "say \"hi\"" 'back\slash'"""))
    }

    @Test
    fun `empty quotes produce an empty argument`() {
        assertEquals(listOf("--referer", ""), ArgumentTokenizer.tokenize("--referer \"\""))
    }

    @Test
    fun `comment lines are ignored`() {
        assertEquals(listOf("-v", "--no-mtime"), ArgumentTokenizer.tokenize("# verbose\n-v\n   # another\n--no-mtime"))
    }

    @Test
    fun `an unclosed quote is reported`() {
        try {
            ArgumentTokenizer.tokenize("--referer \"https://example.com")
            fail("expected an exception")
        } catch (e: ArgumentTokenizer.UnclosedQuoteException) {
            assertTrue(e.quote == '"')
        }
    }
}
