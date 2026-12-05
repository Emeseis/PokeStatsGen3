package com.rgds.pokestatsgen3

/** The native protocol emits flat objects with string, integer and boolean fields. */
internal class FlatJson private constructor(private val fields: Map<String, Any>) {
    fun string(key: String): String? = fields[key] as? String
    fun long(key: String): Long? = fields[key] as? Long
    fun boolean(key: String): Boolean? = fields[key] as? Boolean

    companion object {
        fun parse(source: String): FlatJson? = Parser(source).parse()
    }

    private class Parser(private val source: String) {
        private var position = 0

        fun parse(): FlatJson? {
            if (!consume('{')) return null
            val fields = HashMap<String, Any>(64)
            if (consume('}')) return finish(fields)
            do {
                val key = quoted() ?: return null
                if (!consume(':')) return null
                skipWhitespace()
                val value = if (source.getOrNull(position) == '"') quoted() else literal()
                if (value == null || fields.put(key, value) != null) return null
            } while (consume(','))
            return if (consume('}')) finish(fields) else null
        }

        private fun finish(fields: Map<String, Any>): FlatJson? {
            skipWhitespace()
            return if (position == source.length) FlatJson(fields) else null
        }

        private fun literal(): Any? {
            val start = position
            while (position < source.length &&
                !source[position].isWhitespace() && source[position] != ',' && source[position] != '}'
            ) position++
            return when (val value = source.substring(start, position)) {
                "true" -> true
                "false" -> false
                "null" -> Null
                else -> value.toLongOrNull()
            }
        }

        private fun quoted(): String? {
            if (!consume('"')) return null
            val start = position
            while (position < source.length) {
                when (val ch = source[position++]) {
                    '"' -> return source.substring(start, position - 1)
                    '\\' -> return escapedString(start)
                    else -> if (ch < ' ') return null
                }
            }
            return null
        }

        private fun escapedString(start: Int): String? {
            val value = StringBuilder().append(source, start, position - 1)
            while (position < source.length) {
                when (val escape = source[position++]) {
                    '"', '\\', '/' -> value.append(escape)
                    'b' -> value.append('\b')
                    'f' -> value.append('\u000C')
                    'n' -> value.append('\n')
                    'r' -> value.append('\r')
                    't' -> value.append('\t')
                    'u' -> {
                        if (position + 4 > source.length) return null
                        val code = source.substring(position, position + 4).toIntOrNull(16) ?: return null
                        value.append(code.toChar())
                        position += 4
                    }
                    else -> return null
                }
                while (position < source.length) {
                    when (val ch = source[position++]) {
                        '"' -> return value.toString()
                        '\\' -> break
                        else -> {
                            if (ch < ' ') return null
                            value.append(ch)
                        }
                    }
                }
            }
            return null
        }

        private fun consume(ch: Char): Boolean {
            skipWhitespace()
            if (source.getOrNull(position) != ch) return false
            position++
            return true
        }

        private fun skipWhitespace() {
            while (position < source.length && source[position].isWhitespace()) position++
        }
    }

    private object Null
}
