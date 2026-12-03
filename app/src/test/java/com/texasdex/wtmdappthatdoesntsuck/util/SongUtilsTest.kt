package com.texasdex.wtmdappthatdoesntsuck.util

import com.texasdex.wtmdappthatdoesntsuck.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.*

class SongUtilsTest {

    @Test
    fun isNonSongShow_detectsNonSongShows() {
        val show1 = Song(id = "1", title = "The Roadhouse With Bob Sekinger", artist = "WTMD", timestamp = "1:00 pm", coverArt = null)
        val show2 = Song(id = "2", title = "World Cafe", artist = "", timestamp = "1:00 pm", coverArt = null)
        val show3 = Song(id = "3", title = "Tiny Desk Radio", artist = "NPR", timestamp = "1:00 pm", coverArt = null)
        val show4 = Song(id = "4", title = "Detour, The Folk, Roots, And World Music Show", artist = "", timestamp = "1:00 pm", coverArt = null)
        val show5 = Song(id = "5", title = "The Roadhouse", artist = "WTMD", timestamp = "1:00 pm", coverArt = null)
        val show6 = Song(id = "6", title = "The Expedition", artist = "With Rob Timm", timestamp = "1:00 pm", coverArt = null)
        val show7 = Song(id = "7", title = "American Routes", artist = "", timestamp = "1:00 pm", coverArt = null)
        val show8 = Song(id = "8", title = "Reggae Rhythms", artist = "", timestamp = "1:00 pm", coverArt = null)
        val show9 = Song(id = "9", title = "Six Degrees of Soul", artist = "", timestamp = "1:00 pm", coverArt = null)
        val show10 = Song(id = "10", title = "Sheroes Radio Hour", artist = "", timestamp = "1:00 pm", coverArt = null)

        val regularSong = Song(id = "11", title = "Let It Be", artist = "The Beatles", timestamp = "1:00 pm", coverArt = null)
        val expeditionSong = Song(id = "12", title = "The Expedition", artist = "Hypothetical Band", timestamp = "1:00 pm", coverArt = null)

        assertTrue(SongUtils.isNonSongShow(show1))
        assertTrue(SongUtils.isNonSongShow(show2))
        assertTrue(SongUtils.isNonSongShow(show3))
        assertTrue(SongUtils.isNonSongShow(show4))
        assertTrue(SongUtils.isNonSongShow(show5))
        assertTrue(SongUtils.isNonSongShow(show6))
        assertTrue(SongUtils.isNonSongShow(show7))
        assertTrue(SongUtils.isNonSongShow(show8))
        assertTrue(SongUtils.isNonSongShow(show9))
        assertTrue(SongUtils.isNonSongShow(show10))
        assertFalse(SongUtils.isNonSongShow(regularSong))
        assertFalse(SongUtils.isNonSongShow(expeditionSong))
    }

    @Test
    fun isSongStale_detectsOldSongs() {
        val twentyMinsAgo = Calendar.getInstance().apply { add(Calendar.MINUTE, -20) }
        val fiveMinsAgo = Calendar.getInstance().apply { add(Calendar.MINUTE, -5) }

        val fmt = SimpleDateFormat("h:mm a", Locale.US)
        val oldSong = Song(id = "1", title = "Let It Be", artist = "The Beatles", timestamp = fmt.format(twentyMinsAgo.time), coverArt = null)
        val freshSong = Song(id = "2", title = "Let It Be", artist = "The Beatles", timestamp = fmt.format(fiveMinsAgo.time), coverArt = null)

        assertTrue(SongUtils.isSongStale(oldSong))
        assertFalse(SongUtils.isSongStale(freshSong))
    }

    @Test
    fun isSongStale_handlesClockSkew() {
        val easternTz = TimeZone.getTimeZone("America/New_York")
        val twoMinsInFuture = Calendar.getInstance(easternTz).apply { add(Calendar.MINUTE, 2) }

        val fmt = SimpleDateFormat("h:mm a", Locale.US).apply { timeZone = easternTz }
        val futureSong = Song(id = "1", title = "Let It Be", artist = "The Beatles", timestamp = fmt.format(twoMinsInFuture.time), coverArt = null)

        assertFalse(SongUtils.isSongStale(futureSong))
    }

    @Test
    fun parseTimestampToMillis_handlesAfternoonTimeWithoutAmPm() {
        val easternTz = TimeZone.getTimeZone("America/New_York")
        val calNow = Calendar.getInstance(easternTz).apply {
            set(Calendar.HOUR_OF_DAY, 13)
            set(Calendar.MINUTE, 41)
            set(Calendar.SECOND, 0)
        }

        val song1 = Song(id = "1", title = "Test", artist = "Artist", timestamp = "1:38", coverArt = null)
        val song2 = Song(id = "2", title = "Test", artist = "Artist", timestamp = "1:38 pm", coverArt = null)
        val song3 = Song(id = "3", title = "Test", artist = "Artist", timestamp = "13:38", coverArt = null)

        val time1 = SongUtils.parseTimestampToMillis(song1.timestamp, nowCal = calNow)
        val time2 = SongUtils.parseTimestampToMillis(song2.timestamp, nowCal = calNow)
        val time3 = SongUtils.parseTimestampToMillis(song3.timestamp, nowCal = calNow)

        assertNotNull(time1)
        assertNotNull(time2)
        assertNotNull(time3)

        val age1 = calNow.timeInMillis - time1!!
        val age2 = calNow.timeInMillis - time2!!
        val age3 = calNow.timeInMillis - time3!!

        assertTrue("age1 should be ~3 mins, was ${age1 / 60000} mins", age1 in 0..10 * 60 * 1000L)
        assertTrue("age2 should be ~3 mins, was ${age2 / 60000} mins", age2 in 0..10 * 60 * 1000L)
        assertTrue("age3 should be ~3 mins, was ${age3 / 60000} mins", age3 in 0..10 * 60 * 1000L)
    }

    @Test
    fun parseTimestampToMillis_handlesAmPmWithoutSpace() {
        val calNow = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, 51)
            set(Calendar.SECOND, 0)
        }

        val songNoSpace = Song(id = "1", title = "Test", artist = "Artist", timestamp = "1:49am", coverArt = null)
        val time = SongUtils.parseTimestampToMillis(songNoSpace.timestamp, nowCal = calNow)

        assertNotNull(time)
        val ageMins = (calNow.timeInMillis - time!!) / 60000
        assertEquals(2L, ageMins)

        val warning = SongUtils.getStaleWarningMessage(songNoSpace, nowCal = calNow)
        assertNull(warning)
    }
}
