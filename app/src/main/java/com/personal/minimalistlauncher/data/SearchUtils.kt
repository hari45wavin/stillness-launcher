package com.personal.minimalistlauncher.data

/**
 * Pure Kotlin matching utilities for the App Drawer.
 * Supports exact/substring matches, word-boundary initials ("at" -> "Attendance Tracker"),
 * camelCase initials ("wa" -> "WhatsApp"), and ordered fuzzy subsequences.
 */
object SearchUtils {
    fun extractInitials(label: String): String {
        if (label.isBlank()) return ""
        val sb = StringBuilder()
        var prevWasBoundary = true
        for (i in label.indices) {
            val ch = label[i]
            val isAlphaNum = ch.isLetterOrDigit()
            if (!isAlphaNum) {
                val isDecimalPoint = ch == '.' &&
                    i > 0 && label[i - 1].isDigit() &&
                    i + 1 < label.length && label[i + 1].isDigit()
                if (!isDecimalPoint) {
                    prevWasBoundary = true
                }
                continue
            }
            val isCamelBreak = i > 0 && ch.isUpperCase() && label[i - 1].isLowerCase()
            if (prevWasBoundary || isCamelBreak) {
                sb.append(ch.lowercaseChar())
            }
            prevWasBoundary = false
        }
        return sb.toString()
    }

    fun matchesApp(target: String, query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        val t = target.lowercase()

        if (t.contains(q)) return true

        val initials = extractInitials(target)
        if (initials.isNotEmpty() && initials.startsWith(q)) return true

        // Ordered fuzzy subsequence fallback
        var ti = 0
        var qi = 0
        while (ti < t.length && qi < q.length) {
            if (t[ti] == q[qi]) qi++
            ti++
        }
        return qi == q.length
    }

    fun matchScore(target: String, query: String): Int {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return 100
        val t = target.lowercase()
        val initials = extractInitials(target)
        return when {
            t == q -> 0
            t.startsWith(q) -> 1
            initials == q -> 2
            initials.startsWith(q) -> 3
            t.contains(q) -> 4
            else -> 5
        }
    }
}
