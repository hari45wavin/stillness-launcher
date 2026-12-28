package com.personal.minimalistlauncher.data

/**
 * Pure Kotlin domain normalization and matching for the local DNS blocker & browser URL guard.
 */
object DomainUtils {
    fun normalizeDomain(raw: String): String =
        raw.trim()
            .lowercase()
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("www.")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .trim('.')

    fun isDomainBlocked(domain: String, blockedRules: Set<String>): Boolean {
        val cleanDomain = normalizeDomain(domain)
        if (cleanDomain.isBlank()) return false
        return blockedRules.any { raw ->
            val rule = normalizeDomain(raw)
            rule.isNotBlank() && (cleanDomain == rule || cleanDomain.endsWith(".$rule"))
        }
    }
}
