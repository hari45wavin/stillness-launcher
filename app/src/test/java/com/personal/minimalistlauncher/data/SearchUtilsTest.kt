package com.personal.minimalistlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchUtilsTest {
    @Test
    fun extractInitials_handlesWordsAndCamelCase() {
        assertEquals("at", SearchUtils.extractInitials("Attendance Tracker"))
        assertEquals("wa", SearchUtils.extractInitials("WhatsApp"))
        assertEquals("yt", SearchUtils.extractInitials("YouTube"))
        assertEquals("bw2", SearchUtils.extractInitials("bob World 2.0"))
    }

    @Test
    fun matchesApp_supportsInitialsAndFuzzy() {
        assertTrue(SearchUtils.matchesApp("WhatsApp", "wa"))
        assertTrue(SearchUtils.matchesApp("Attendance Tracker", "at"))
        assertTrue(SearchUtils.matchesApp("YouTube", "yt"))
        assertTrue(SearchUtils.matchesApp("Calculator", "calc"))
        assertTrue(SearchUtils.matchesApp("Instagram", "igrm"))
        assertFalse(SearchUtils.matchesApp("Calculator", "xyz"))
    }

    @Test
    fun matchScore_prioritizesExactAndInitialsOverFuzzy() {
        val exact = SearchUtils.matchScore("WhatsApp", "whatsapp")
        val initial = SearchUtils.matchScore("WhatsApp", "wa")
        val contains = SearchUtils.matchScore("WhatsApp", "sapp")
        val fuzzy = SearchUtils.matchScore("WhatsApp", "wtp")
        assertTrue(exact < initial)
        assertTrue(initial < contains)
        assertTrue(contains < fuzzy)
    }
}
