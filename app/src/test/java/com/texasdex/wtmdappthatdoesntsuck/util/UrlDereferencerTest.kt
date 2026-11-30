package com.texasdex.wtmdappthatdoesntsuck.util

import org.junit.Assert.assertTrue
import org.junit.Test

class UrlDereferencerTest {

    @Test
    fun containsUrl_detectsUrls() {
        assertTrue(UrlDereferencer.containsUrl("Check this out https://share.google/tK5S19nGYIH1gMGrd"))
        assertTrue(UrlDereferencer.containsUrl("www.example.com/song"))
    }
}
