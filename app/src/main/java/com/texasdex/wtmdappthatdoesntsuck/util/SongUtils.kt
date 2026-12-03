package com.texasdex.wtmdappthatdoesntsuck.util

import com.texasdex.wtmdappthatdoesntsuck.domain.model.Song
import java.text.SimpleDateFormat
import java.util.*

object SongUtils {

    val NON_SONG_SHOWS = setOf(
        "the roadhouse with bob sekinger",
        "the roadhouse",
        "detour, the folk, roots, and world music show",
        "tiny desk radio",
        "world cafe",
        "american routes",
        "reggae rhythms",
        "six degrees of soul",
        "sheroes radio hour"
    )

    fun isNonSongShow(song: Song?): Boolean {
        if (song == null) return false
        val titleLower = song.title.lowercase().trim()
        val artistLower = song.artist.lowercase().trim()

        if (titleLower.contains("the expedition") && artistLower.contains("with rob timm")) {
            return true
        }

        return NON_SONG_SHOWS.any { show ->
            titleLower == show || artistLower == show || titleLower.contains(show) || artistLower.contains(show)
        }
    }

    fun parseTimestampToMillis(timestampStr: String?, nowCal: Calendar? = null): Long? {
        if (timestampStr.isNullOrBlank()) return null

        val clean = timestampStr.replace(" (et)", "", ignoreCase = true).trim()
        val calNow = nowCal ?: Calendar.getInstance()

        // Regex for time-only string: e.g. "1:49am", "1:49 am", "01:49:00 PM", "13:49", "1:49"
        val timeRegex = Regex("(?i)^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\s*(am|pm)?$")
        val match = timeRegex.find(clean)

        if (match != null) {
            val hourNum = match.groupValues[1].toInt()
            val minNum = match.groupValues[2].toInt()
            val secNum = match.groupValues[3].ifEmpty { "0" }.toInt()
            val amPm = match.groupValues[4].lowercase()

            var hour24 = hourNum
            if (amPm == "pm" && hourNum < 12) {
                hour24 += 12
            } else if (amPm == "am" && hourNum == 12) {
                hour24 = 0
            } else if (amPm.isEmpty() && hourNum < 12) {
                val nowHour = calNow.get(Calendar.HOUR_OF_DAY)
                if (nowHour >= 12 && (nowHour - hourNum in 0..11 || nowHour - (hourNum + 12) in 0..11)) {
                    hour24 = hourNum + 12
                }
            }

            val calParsed = Calendar.getInstance().apply {
                timeInMillis = calNow.timeInMillis
                set(Calendar.HOUR_OF_DAY, hour24)
                set(Calendar.MINUTE, minNum)
                set(Calendar.SECOND, secNum)
                set(Calendar.MILLISECOND, 0)

                val nowHour = calNow.get(Calendar.HOUR_OF_DAY)
                if (nowHour < 2 && hour24 >= 22) {
                    add(Calendar.DAY_OF_MONTH, -1)
                }
            }
            return calParsed.timeInMillis
        }

        // Fallback for full date strings e.g. "02/23/2025 1:49 am" or "Feb 23, 2025 13:49"
        val formats = listOf(
            SimpleDateFormat("MM/dd/yyyy h:mm a", Locale.US),
            SimpleDateFormat("MM/dd/yyyy hh:mm a", Locale.US),
            SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        )

        for (fmt in formats) {
            try {
                val date = fmt.parse(clean) ?: continue
                return date.time
            } catch (e: Exception) {
                // Try next format
            }
        }
        return null
    }

    fun getStaleWarningMessage(song: Song?, nowCal: Calendar? = null): String? {
        if (song == null) return null
        val songTimeMillis = parseTimestampToMillis(song.timestamp, nowCal) ?: return null
        val nowMillis = nowCal?.timeInMillis ?: System.currentTimeMillis()
        val ageMillis = nowMillis - songTimeMillis
        if (ageMillis < 0) return null

        if (ageMillis > 15 * 60 * 1000L) {
            val parsedTimeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date(songTimeMillis))
            val nowTimeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date(nowMillis))
            val ageMins = ageMillis / 60000
            return "Newest song data more than 15 mins old (Song: $parsedTimeStr, Now: $nowTimeStr, Age: ${ageMins}m), latest song may be inaccurate."
        }
        return null
    }

    fun isSongStale(song: Song?): Boolean {
        return getStaleWarningMessage(song) != null
    }
}
