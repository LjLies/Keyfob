// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.model

object Phone {
    /** Only the digits, with a leading + kept as international prefix 00. */
    fun digits(number: String): String {
        val trimmed = number.trim()
        val d = trimmed.filter { it.isDigit() }
        return if (trimmed.startsWith("+")) "00$d" else d
    }

    /**
     * Whether two numbers are the same phone, with or without the international prefix
     * (+39 333 1234567, 0039 3331234567 and 3331234567 all match): the last nine digits decide,
     * or all of them for shorter numbers.
     */
    fun same(a: String, b: String): Boolean {
        val x = digits(a)
        val y = digits(b)
        if (x.isEmpty() || y.isEmpty()) return false
        val n = 9
        if (x.length < n || y.length < n) return x == y
        return x.takeLast(n) == y.takeLast(n)
    }
}
