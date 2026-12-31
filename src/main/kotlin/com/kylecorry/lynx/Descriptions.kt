package com.kylecorry.lynx

/**
 * A value as it appears in a failure message. Strings and chars are quoted, and characters which would
 * be invisible or reorder the text are escaped.
 */
internal fun describe(value: Any?, depth: Int = 0): String {
    fun next(item: Any?) = describe(item, depth + 1)
    // Deeper values may contain themselves
    if (depth >= MAX_DEPTH) return escape(value.toString())
    return when (value) {
        is String -> "\"${escape(value, "\"\\")}\""
        is Char -> "'${escape(value.toString(), "'\\")}'"
        is Pair<*, *> -> "(${next(value.first)}, ${next(value.second)})"
        is Triple<*, *, *> -> "(${next(value.first)}, ${next(value.second)}, ${next(value.third)})"
        is Map<*, *> -> value.entries.joinToString(prefix = "{", postfix = "}") { "${next(it.key)}=${next(it.value)}" }
        // Only collections, since other iterables such as paths can be endless or contain themselves
        is Collection<*> -> value.joinToString(prefix = "[", postfix = "]") { next(it) }
        is Array<*> -> value.joinToString(prefix = "[", postfix = "]") { next(it) }
        else -> escape(value.toString())
    }
}

private const val MAX_DEPTH = 10

private fun escape(text: String, quoted: String = ""): String {
    return buildString {
        text.codePoints().forEach { codePoint ->
            when {
                codePoint == '\n'.code -> append("\\n")
                codePoint == '\r'.code -> append("\\r")
                codePoint == '\t'.code -> append("\\t")
                quoted.any { it.code == codePoint } -> append('\\').appendCodePoint(codePoint)
                isHidden(codePoint) -> Character.toChars(codePoint).forEach {
                    append("\\u").append(it.code.toString(16).padStart(4, '0'))
                }

                else -> appendCodePoint(codePoint)
            }
        }
    }
}

private fun isHidden(codePoint: Int): Boolean {
    if (codePoint == ' '.code) return false
    return when (Character.getType(codePoint).toByte()) {
        Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
        Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
        Character.NON_SPACING_MARK -> true

        else -> false
    }
}
