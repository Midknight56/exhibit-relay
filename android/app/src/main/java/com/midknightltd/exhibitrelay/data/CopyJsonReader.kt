package com.midknightltd.exhibitrelay.data

import java.io.Reader

/**
 * A small pull reader for strict JSON (RFC 8259), so a saved copy is read a value at a time. It needs no Android
 * class, so plain unit tests run it too. Numbers come back as their text.
 */
internal class CopyJsonReader(private val input: Reader) {
    enum class Token { BEGIN_OBJECT, END_OBJECT, BEGIN_ARRAY, END_ARRAY, NAME, STRING, NUMBER, BOOLEAN, NULL, END_DOCUMENT }

    private val buffer = CharArray(8192)
    private var pos = 0
    private var limit = 0
    private var peeked: Token? = null

    // One frame per open object or array: in an object, whether a name is due next; whether a comma is due.
    private class Frame(val isObject: Boolean) { var expectName = isObject; var needComma = false }
    private val stack = ArrayDeque<Frame>()
    private var started = false

    private fun fail(): Nothing = throw IllegalArgumentException("bad copy json")

    private fun fill(): Boolean {
        if (pos < limit) return true
        limit = input.read(buffer, 0, buffer.size)
        pos = 0
        return limit > 0
    }

    private fun nextChar(): Char = if (fill()) buffer[pos++] else fail()

    private fun skipSpace(): Char? {
        while (fill()) {
            val c = buffer[pos]
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') pos++ else return c
        }
        return null
    }

    fun peek(): Token {
        peeked?.let { return it }
        val frame = stack.lastOrNull()
        var c = skipSpace()
        if (frame == null) {
            if (started) { if (c != null) fail(); return Token.END_DOCUMENT.also { peeked = it } }
            started = true
            c ?: fail()
        } else {
            c ?: fail()
            val close = if (frame.isObject) '}' else ']'
            if (c == close) {
                if (frame.isObject && !frame.expectName) fail()
                return (if (frame.isObject) Token.END_OBJECT else Token.END_ARRAY).also { peeked = it }
            }
            if (frame.needComma && (!frame.isObject || frame.expectName)) {
                if (c != ',') fail()
                pos++
                c = skipSpace() ?: fail()
                frame.needComma = false
            }
            if (frame.isObject && frame.expectName) {
                if (c != '"') fail()
                return Token.NAME.also { peeked = it }
            }
        }
        val token = when (c) {
            '{' -> Token.BEGIN_OBJECT
            '[' -> Token.BEGIN_ARRAY
            '"' -> Token.STRING
            't', 'f' -> Token.BOOLEAN
            'n' -> Token.NULL
            '-', in '0'..'9' -> Token.NUMBER
            else -> fail()
        }
        return token.also { peeked = it }
    }

    private fun expect(token: Token) { if (peek() != token) fail(); peeked = null }

    /** After a value: an object wants a name next, and either container wants a comma before more. */
    private fun valueDone() {
        val frame = stack.lastOrNull() ?: return
        frame.needComma = true
        if (frame.isObject) frame.expectName = true
    }

    fun beginObject() { expect(Token.BEGIN_OBJECT); pos++; stack.addLast(Frame(true)) }
    fun beginArray() { expect(Token.BEGIN_ARRAY); pos++; stack.addLast(Frame(false)) }
    fun endObject() { expect(Token.END_OBJECT); pos++; stack.removeLast(); valueDone() }
    fun endArray() { expect(Token.END_ARRAY); pos++; stack.removeLast(); valueDone() }

    fun hasNext(): Boolean = peek().let { it != Token.END_OBJECT && it != Token.END_ARRAY && it != Token.END_DOCUMENT }

    fun nextName(): String {
        expect(Token.NAME)
        val name = readString()
        if (skipSpace() != ':') fail()
        pos++
        val frame = stack.last()
        frame.expectName = false
        frame.needComma = false
        return name
    }

    fun nextString(): String = when (peek()) {
        Token.STRING -> { peeked = null; readString().also { valueDone() } }
        Token.NUMBER -> { peeked = null; readNumber().also { valueDone() } }
        else -> fail()
    }

    fun nextBoolean(): Boolean {
        expect(Token.BOOLEAN)
        val value = when (nextChar()) { 't' -> { word("rue"); true } else -> { word("alse"); false } }
        valueDone()
        return value
    }

    fun nextNull() { expect(Token.NULL); nextChar(); word("ull"); valueDone() }

    private fun word(rest: String) { for (c in rest) if (nextChar() != c) fail() }

    private fun readString(): String {
        if (nextChar() != '"') fail()
        val out = StringBuilder()
        while (true) {
            // Copy a run of plain characters at once; a picture's text is long.
            if (!fill()) fail()
            var end = pos
            while (end < limit && buffer[end] != '"' && buffer[end] != '\\' && buffer[end] >= ' ') end++
            out.appendRange(buffer, pos, end)
            pos = end
            if (pos == limit) continue
            when (val c = nextChar()) {
                '"' -> return out.toString()
                '\\' -> out.append(when (nextChar()) {
                    '"' -> '"'; '\\' -> '\\'; '/' -> '/'; 'b' -> '\b'; 'f' -> '\u000c'; 'n' -> '\n'; 'r' -> '\r'; 't' -> '\t'
                    'u' -> String(CharArray(4) { nextChar() }).toIntOrNull(16)?.toChar() ?: fail()
                    else -> fail()
                })
                else -> if (c < ' ') fail()
            }
        }
    }

    private fun readNumber(): String {
        val out = StringBuilder()
        while (fill()) {
            val c = buffer[pos]
            if (c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E' || c in '0'..'9') { out.append(c); pos++ } else break
        }
        val text = out.toString()
        if (!Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?").matches(text)) fail()
        return text
    }
}
