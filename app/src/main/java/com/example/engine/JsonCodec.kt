package com.example.engine

/**
 * Pure-Kotlin JSON parser and pretty-printer so conversion works identically
 * on Android devices and pure JVM tests without Android stub limitations.
 */
object JsonCodec {

    fun parseObject(raw: String): Map<String, Any?>? {
        val parsed = runCatching { Parser(raw).parseValue() }.getOrNull()
        @Suppress("UNCHECKED_CAST")
        return parsed as? Map<String, Any?>
    }

    fun parseArray(raw: String): List<Any?>? {
        val parsed = runCatching { Parser(raw).parseValue() }.getOrNull()
        @Suppress("UNCHECKED_CAST")
        return parsed as? List<Any?>
    }

    fun parseAny(raw: String): Any? {
        return runCatching { Parser(raw).parseValue() }.getOrNull()
    }

    fun stringify(value: Any?, indent: Int = 2): String {
        val sb = StringBuilder()
        writeValue(sb, value, indent, 0)
        return sb.toString()
    }

    private fun writeValue(sb: StringBuilder, value: Any?, indent: Int, depth: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Number -> sb.append(value.toString())
            is String -> writeEscapedString(sb, value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    sb.append("{}")
                    return
                }
                sb.append("{\n")
                val pad = " ".repeat((depth + 1) * indent)
                val closePad = " ".repeat(depth * indent)
                val entries = value.entries.toList()
                entries.forEachIndexed { idx, (k, v) ->
                    sb.append(pad)
                    writeEscapedString(sb, k.toString())
                    sb.append(": ")
                    writeValue(sb, v, indent, depth + 1)
                    if (idx < entries.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                sb.append(closePad).append('}')
            }
            is Iterable<*> -> {
                val list = value.toList()
                if (list.isEmpty()) {
                    sb.append("[]")
                    return
                }
                sb.append("[\n")
                val pad = " ".repeat((depth + 1) * indent)
                val closePad = " ".repeat(depth * indent)
                list.forEachIndexed { idx, item ->
                    sb.append(pad)
                    writeValue(sb, item, indent, depth + 1)
                    if (idx < list.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                sb.append(closePad).append(']')
            }
            else -> writeEscapedString(sb, value.toString())
        }
    }

    private fun writeEscapedString(sb: StringBuilder, str: String) {
        sb.append('"')
        for (ch in str) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) error("Unexpected EOF")
            return when (src[pos]) {
                '{' -> parseObj()
                '[' -> parseArr()
                '"' -> parseStr()
                't', 'f' -> parseBool()
                'n' -> parseNull()
                else -> parseNumber()
            }
        }

        private fun parseObj(): Map<String, Any?> {
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseStr()
                skipWhitespace()
                require(pos < src.length && src[pos] == ':')
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == '}') {
                    pos++
                    break
                } else {
                    error("Expected ',' or '}' at $pos")
                }
            }
            return map
        }

        private fun parseArr(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == ']') {
                    pos++
                    break
                } else {
                    error("Expected ',' or ']' at $pos")
                }
            }
            return list
        }

        private fun parseStr(): String {
            require(src[pos] == '"')
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun parseBool(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                error("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            error("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "0123456789+-.eE") {
                pos++
            }
            val token = src.substring(start, pos)
            return if ('.' in token || 'e' in token || 'E' in token) {
                token.toDouble()
            } else {
                val l = token.toLong()
                if (l in Int.MIN_VALUE..Int.MAX_VALUE) l.toInt() else l
            }
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.str(key: String): String? = this[key] as? String

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.obj(key: String): Map<String, Any?>? = this[key] as? Map<String, Any?>

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.arr(key: String): List<Any?>? = this[key] as? List<Any?>

fun Map<String, Any?>.num(key: String): Number? = this[key] as? Number
