package com.texasdex.wtmdappthatdoesntsuck.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextParserTest {

    @Test
    fun parse_nullOrBlank_returnsNull() {
        assertNull(SharedTextParser.parse(null))
        assertNull(SharedTextParser.parse(""))
        assertNull(SharedTextParser.parse("   "))
    }

    @Test
    fun parse_artistDashTitle_correctlySplits() {
        val result = SharedTextParser.parse("The Beatles - Let It Be")
        assertNotNull(result)
        assertEquals("The Beatles", result?.artist)
        assertEquals("Let It Be", result?.title)
    }

    @Test
    fun parse_artistEnDashTitle_correctlySplits() {
        val result = SharedTextParser.parse("Pink Floyd – Comfortably Numb")
        assertNotNull(result)
        assertEquals("Pink Floyd", result?.artist)
        assertEquals("Comfortably Numb", result?.title)
    }

    @Test
    fun parse_titleByArtist_correctlySplits() {
        val result = SharedTextParser.parse("Let It Be by The Beatles")
        assertNotNull(result)
        assertEquals("The Beatles", result?.artist)
        assertEquals("Let It Be", result?.title)
    }

    @Test
    fun parse_withUrlAndPrefixAndSuffix_cleansAndSplits() {
        val input = "I'm listening to Let It Be by The Beatles on Spotify https://open.spotify.com/track/12345"
        val result = SharedTextParser.parse(input)
        assertNotNull(result)
        assertEquals("The Beatles", result?.artist)
        assertEquals("Let It Be", result?.title)
    }

    @Test
    fun parse_quotedTitle_correctlySplits() {
        val result = SharedTextParser.parse("Queen \"Bohemian Rhapsody\"")
        assertNotNull(result)
        assertEquals("Queen", result?.artist)
        assertEquals("Bohemian Rhapsody", result?.title)
    }

    @Test
    fun parse_unstructuredText_dumpsToTitle() {
        val result = SharedTextParser.parse("Just Some Random Text")
        assertNotNull(result)
        assertEquals("", result?.artist)
        assertEquals("Just Some Random Text", result?.title)
    }
}
