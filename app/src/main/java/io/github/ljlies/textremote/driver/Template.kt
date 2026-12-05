// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.driver

/**
 * A settings message of the kind some alarm panels send, meant to be edited and sent back:
 *
 * ```
 * Entry and exit delay time(0-300 sec.):     TEL:             Zone1 name: Front door
 * 30                                         1.0039333...
 *                                            2.
 * ```
 *
 * Its values ("slots") are, in order: numbered lines ("1." and what follows), the text after
 * a label on the same line ("name: Front door"), and lines following a label that ends with a
 * colon. The wording depends on the panel's language, which is why the panel's own message is
 * edited rather than one written here.
 */
class Template(text: String) {
    private sealed interface Line
    private class Fixed(val text: String) : Line
    private class Numbered(val prefix: String, val value: String) : Line
    private class Inline(val label: String, val value: String) : Line
    private class Value(val value: String) : Line

    private val lines: List<Line>

    init {
        val raw = text.replace("\r\n", "\n").replace('\r', '\n').trimEnd().split('\n')
        val out = mutableListOf<Line>()
        var i = 0
        while (i < raw.size) {
            val line = raw[i]
            val numbered = NUMBERED.matchEntire(line)
            val colon = line.indexOfLast { isColon(it) }
            when {
                numbered != null -> out += Numbered(numbered.groupValues[1], numbered.groupValues[2].trim())
                colon >= 0 && line.substring(colon + 1).isNotBlank() ->
                    out += Inline(line.substring(0, colon + 1), line.substring(colon + 1).trim())
                colon >= 0 -> {
                    out += Fixed(line)
                    val next = raw.getOrNull(i + 1)
                    if (next == null) {
                        // A label with nothing after it: a single-line message is "label: value",
                        // otherwise the value goes on the line below
                        if (raw.size == 1) {
                            out.removeAt(out.lastIndex)
                            out += Inline(line, "")
                        } else out += Value("")
                    } else if (NUMBERED.matchEntire(next) == null && next.none { isColon(it) }) {
                        out += Value(next.trim())
                        i++
                    }
                }
                else -> out += Fixed(line)
            }
            i++
        }
        lines = out
    }

    /** The values, in order. */
    val slots: List<String>
        get() = lines.mapNotNull {
            when (it) {
                is Numbered -> it.value
                is Inline -> it.value
                is Value -> it.value
                is Fixed -> null
            }
        }

    /** The message with the slots replaced by [values] (missing ones stay as they are). */
    fun fill(values: List<String>): String {
        var n = 0
        return lines.joinToString("\n") {
            when (it) {
                is Fixed -> it.text
                is Numbered -> {
                    val v = values.getOrNull(n++) ?: it.value
                    if (v.isEmpty()) it.prefix else "${it.prefix}$v"
                }
                is Inline -> {
                    val v = values.getOrNull(n++) ?: it.value
                    if (v.isEmpty()) it.label else "${it.label} $v"
                }
                is Value -> values.getOrNull(n++) ?: it.value
            }
        }
    }

    /** The first line, label only (for a single-line "label: value" message). */
    val firstLabel: String
        get() = when (val l = lines.firstOrNull()) {
            is Inline -> l.label
            is Fixed -> l.text
            else -> ""
        }

    companion object {
        /**
         * Whether [c] ends a label. Panels set to Italian use some other colon than ASCII's (a
         * full-width one, of East Asian character sets, or another of Unicode's lookalikes): any
         * colon counts, and is kept as it is in what is sent back.
         */
        fun isColon(c: Char): Boolean =
            c == ':' || c == '∶' || c == '׃' || (c.code > 0x7f && runCatching { Character.getName(c.code) }
                .getOrNull()?.contains("COLON") == true)

        /** [s] with its colons, whatever they are, made plain ones (to look at, not to send). */
        fun plainColons(s: String): String = buildString { s.forEach { append(if (isColon(it)) ':' else it) } }

        /**
         * Whitespace that isn't [Char.isWhitespace]'s, and invisible characters, which phones
         * and panels can put in messages: as spaces and nothing.
         */
        fun clean(s: String): String = s
            .replace('\u00A0', ' ').replace('\u2007', ' ').replace('\u202F', ' ')
            .replace("\u2028", "\n").replace("\u2029", "\n")
            .replace("\u200B", "").replace("\uFEFF", "").replace("\u200E", "").replace("\u200F", "")

        // "1." or "1. " followed by the value; the prefix keeps the panel's own spacing
        private val NUMBERED = Regex("""^(\s*\d{1,2}\.\s?)(.*)$""")
    }
}
