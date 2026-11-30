package com.texasdex.wtmdappthatdoesntsuck.util

data class ParsedSong(
    val artist: String,
    val title: String
)

object SharedTextParser {

    fun parse(text: String?): ParsedSong? {
        if (text.isNullOrBlank()) return null

        var cleaned = text.trim()

        // 1. Strip URLs (http://..., https://..., www....)
        cleaned = cleaned.replace(Regex("https?://\\S+"), "")
            .replace(Regex("www\\.\\S+"), "")
            .trim()

        // 2. Strip common share prefixes
        val prefixRegex = Regex("^(?:I'm listening to|Listening to|Check out|Now playing:?|Playing:?|Share:?)\\s+", RegexOption.IGNORE_CASE)
        cleaned = cleaned.replace(prefixRegex, "").trim()

        // 3. Strip common share suffixes
        val suffixRegex = Regex("\\s+(?:on Spotify|on YouTube|on Apple Music|on Tidal|on Amazon Music|#NowPlaying|#music).*$", RegexOption.IGNORE_CASE)
        cleaned = cleaned.replace(suffixRegex, "").trim()

        // Strip surrounding quotes or trailing punctuation
        cleaned = cleaned.removeSurrounding("\"").removeSurrounding("'").trimEnd('!', '.', ' ', '\t')

        if (cleaned.isBlank()) return null

        // Pattern A: "Title by Artist" or "Title - by Artist"
        val byRegex = Regex("\\s+(?:-\\s+)?by\\s+", RegexOption.IGNORE_CASE)
        if (byRegex.containsMatchIn(cleaned)) {
            val parts = cleaned.split(byRegex, limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                val titlePart = parts[0].removeSurrounding("\"").removeSurrounding("'").trim()
                val artistPart = parts[1].removeSurrounding("\"").removeSurrounding("'").trim()
                return ParsedSong(artist = artistPart, title = titlePart)
            }
        }

        // Pattern B: "Artist - Title" or "Artist – Title" or "Artist — Title" or "Artist : Title"
        val dashRegex = Regex("\\s+[-–—:]\\s+")
        if (dashRegex.containsMatchIn(cleaned)) {
            val parts = cleaned.split(dashRegex, limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                val artistPart = parts[0].removeSurrounding("\"").removeSurrounding("'").trim()
                val titlePart = parts[1].removeSurrounding("\"").removeSurrounding("'").trim()
                return ParsedSong(artist = artistPart, title = titlePart)
            }
        }

        // Pattern C: Artist "Title" or Artist 'Title'
        val quoteRegex = Regex("^(.*?)\\s+[\"'](.*?)[\"']$")
        val quoteMatch = quoteRegex.find(cleaned)
        if (quoteMatch != null) {
            val artistPart = quoteMatch.groupValues[1].trim()
            val titlePart = quoteMatch.groupValues[2].trim()
            if (titlePart.isNotBlank()) {
                return ParsedSong(artist = artistPart, title = titlePart)
            }
        }

        // Fallback: Dump all into Title field
        return ParsedSong(artist = "", title = cleaned)
    }
}
