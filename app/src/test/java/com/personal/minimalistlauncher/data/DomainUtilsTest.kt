package com.personal.minimalistlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainUtilsTest {
    @Test
    fun normalizeDomain_stripsSchemeWwwAndPath() {
        assertEquals("reddit.com", DomainUtils.normalizeDomain("https://www.Reddit.com/r/android"))
        assertEquals("x.com", DomainUtils.normalizeDomain("http://x.com:443/home?tab=1"))
    }

    @Test
    fun isDomainBlocked_matchesExactAndSubdomainsOnly() {
        val rules = setOf("reddit.com", "instagram.com")
        assertTrue(DomainUtils.isDomainBlocked("reddit.com", rules))
        assertTrue(DomainUtils.isDomainBlocked("old.reddit.com", rules))
        assertTrue(DomainUtils.isDomainBlocked("www.instagram.com", rules))
        assertFalse(DomainUtils.isDomainBlocked("myreddit.com", rules))
        assertFalse(DomainUtils.isDomainBlocked("wikipedia.org", rules))
    }
}
