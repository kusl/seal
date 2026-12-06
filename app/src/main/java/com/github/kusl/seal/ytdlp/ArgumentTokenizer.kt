package com.github.kusl.seal.ytdlp

/**
 * Splits the "extra yt-dlp arguments" text into separate arguments the way a POSIX shell would:
 * whitespace separates arguments, single quotes keep everything literally, double quotes allow
 * `\"` and `\\`, and a backslash outside quotes escapes the next character. Nothing is expanded.
 *
 * Lines whose first non-blank character is `#` are comments, like in a yt-dlp config file.
 */
object ArgumentTokenizer {

    class UnclosedQuoteException(val quote: Char) : IllegalArgumentException("Unclosed $quote quote")

    fun tokenize(input: String): List<String> {
        val text = input.lineSequence()
            .filterNot { it.trimStart().startsWith("#") }
            .joinToString("\n")
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inToken = false
        var quote: Char? = null
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quote == '\'' -> if (c == '\'') quote = null else current.append(c)
                quote == '"' -> when {
                    c == '"' -> quote = null
                    c == '\\' && i + 1 < text.length && text[i + 1] in "\"\\" -> {
                        current.append(text[i + 1])
                        i++
                    }
                    else -> current.append(c)
                }
                c == '\'' || c == '"' -> {
                    quote = c
                    inToken = true
                }
                c == '\\' && i + 1 < text.length -> {
                    current.append(text[i + 1])
                    inToken = true
                    i++
                }
                c.isWhitespace() -> if (inToken) {
                    result += current.toString()
                    current.clear()
                    inToken = false
                }
                else -> {
                    current.append(c)
                    inToken = true
                }
            }
            i++
        }
        if (quote != null) throw UnclosedQuoteException(quote)
        if (inToken) result += current.toString()
        return result
    }
}
