package com.texasdex.wtmdappthatdoesntsuck.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

object UrlDereferencer {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun containsUrl(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return Regex("(https?://\\S+|www\\.\\S+)").containsMatchIn(text)
    }

    suspend fun dereferenceUrl(rawText: String): ParsedSong? = withContext(Dispatchers.IO) {
        val urlRegex = Regex("(https?://\\S+|www\\.\\S+)")
        val match = urlRegex.find(rawText) ?: return@withContext SharedTextParser.parse(rawText)
        val url = match.value.let { if (it.startsWith("www.")) "https://$it" else it }

        val textWithoutUrl = rawText.replace(urlRegex, "").trim()

        // 1. Spotify oEmbed
        if (url.contains("spotify.com")) {
            val song = fetchOEmbed("https://open.spotify.com/oembed?url=$url", isSpotify = true)
            if (song != null) return@withContext song
        }

        // 2. YouTube / YouTube Music oEmbed
        if (url.contains("youtube.com") || url.contains("youtu.be")) {
            val song = fetchOEmbed("https://www.youtube.com/oembed?url=$url&format=json", isSpotify = false)
            if (song != null) return@withContext song
        }

        // 3. OpenGraph / HTML / Google redirect query handling
        val ogSong = fetchOpenGraph(url, rawTextHint = textWithoutUrl)
        if (ogSong != null) {
            var finalTitle = ogSong.title
            if (isGenericTitle(finalTitle) || finalTitle.isBlank()) {
                finalTitle = textWithoutUrl
            }
            if (ogSong.artist.isNotBlank() && finalTitle.isNotBlank()) {
                return@withContext ParsedSong(artist = ogSong.artist, title = finalTitle)
            }
            if (ogSong.artist.isNotBlank()) {
                return@withContext ParsedSong(artist = ogSong.artist, title = finalTitle)
            }
            if (textWithoutUrl.isNotBlank()) {
                val parsedRaw = SharedTextParser.parse(textWithoutUrl)
                if (parsedRaw != null && parsedRaw.artist.isNotBlank()) {
                    return@withContext parsedRaw
                }
                return@withContext ParsedSong(artist = "", title = textWithoutUrl)
            }
            return@withContext ogSong.copy(title = finalTitle)
        }

        // Fallback: parse raw text
        return@withContext SharedTextParser.parse(rawText)
    }

    private fun isGenericTitle(title: String): Boolean {
        val cleaned = title.lowercase().trim()
        return cleaned == "google search" || cleaned == "google" || cleaned == "search" ||
                cleaned.startsWith("google search") || cleaned == "google assistant"
    }

    private fun fetchOEmbed(oembedUrl: String, isSpotify: Boolean): ParsedSong? {
        return try {
            val request = Request.Builder()
                .url(oembedUrl)
                .header("User-Agent", "Mozilla/5.0 (Android; Mobile)")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val json = JSONObject(body)

                val title = json.optString("title", "")
                val author = json.optString("author_name", "")

                if (title.isBlank()) return null

                if (isSpotify && author.isNotBlank()) {
                    ParsedSong(artist = author, title = title)
                } else {
                    val parsed = SharedTextParser.parse(title)
                    if (parsed != null && parsed.artist.isNotBlank()) {
                        parsed
                    } else if (author.isNotBlank()) {
                        ParsedSong(artist = author, title = parsed?.title ?: title)
                    } else {
                        parsed ?: ParsedSong(artist = "", title = title)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun fetchOpenGraph(targetUrl: String, rawTextHint: String? = null): ParsedSong? {
        return try {
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null

                val finalUrl = response.request.url
                var extractedArtist = ""
                var extractedTitle = ""

                // Check redirected URL query parameter (e.g. google.com/search?q=Silent+All+These+Years+Tori+Amos)
                val queryParamRaw = finalUrl.queryParameter("q") ?: finalUrl.queryParameter("oq")
                if (!queryParamRaw.isNullOrBlank()) {
                    val queryParam = URLDecoder.decode(queryParamRaw, "UTF-8").replace('+', ' ').trim()
                    if (rawTextHint.isNullOrBlank()) {
                        val parsedQuery = SharedTextParser.parse(queryParam)
                        if (parsedQuery != null && parsedQuery.artist.isNotBlank()) {
                            extractedArtist = parsedQuery.artist
                            extractedTitle = parsedQuery.title
                        }
                    } else {
                        // Subtract rawTextHint (the song title) from the query to isolate the artist
                        val candidateArtist = queryParam.replace(rawTextHint, "", ignoreCase = true)
                            .replace(Regex("(?i)\\b(?:song|lyrics|music|chords|google|search)\\b"), "")
                            .trim(' ', '+', '-', ',', ':', '–', '—')
                        if (candidateArtist.isNotBlank()) {
                            extractedArtist = candidateArtist
                            extractedTitle = rawTextHint
                        }
                    }
                }

                val html = response.body?.string() ?: ""

                val ogTitleRegex = Regex("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                val ogTitleAltRegex = Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:title[\"']", RegexOption.IGNORE_CASE)
                val ogDescRegex = Regex("<meta[^>]+property=[\"']og:description[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                val ogDescAltRegex = Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:description[\"']", RegexOption.IGNORE_CASE)
                val metaDescRegex = Regex("<meta[^>]+name=[\"']description[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                val titleTagRegex = Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)

                var rawTitle = ogTitleRegex.find(html)?.groupValues?.get(1)
                    ?: ogTitleAltRegex.find(html)?.groupValues?.get(1)
                    ?: titleTagRegex.find(html)?.groupValues?.get(1)
                    ?: ""

                val searchSuffixes = Regex("\\s*[-–—|]\\s*(?:Google Search|Google|Song Search|Google Assistant)\\s*$", RegexOption.IGNORE_CASE)
                rawTitle = rawTitle.replace(searchSuffixes, "").trim()

                if (isGenericTitle(rawTitle)) {
                    rawTitle = ""
                }

                val parsed = SharedTextParser.parse(rawTitle)

                if (parsed != null && parsed.artist.isNotBlank()) {
                    if (extractedArtist.isBlank()) extractedArtist = parsed.artist
                    if (extractedTitle.isBlank()) extractedTitle = parsed.title
                } else if (parsed != null && parsed.title.isNotBlank()) {
                    if (extractedTitle.isBlank()) extractedTitle = parsed.title
                }

                if (extractedArtist.isBlank()) {
                    val desc = ogDescRegex.find(html)?.groupValues?.get(1)
                        ?: ogDescAltRegex.find(html)?.groupValues?.get(1)
                        ?: metaDescRegex.find(html)?.groupValues?.get(1)
                        ?: ""

                    val artistFromDescRegex = Regex("(?:song by|track by|music by|by)\\s+([A-Z0-9\\s&'.-]+?)(?:\\s+from|\\s+on|\\s*[\n,. ]|\\s*$)", RegexOption.IGNORE_CASE)
                    val artistMatch = artistFromDescRegex.find(desc)
                    if (artistMatch != null) {
                        extractedArtist = artistMatch.groupValues[1].trim()
                    }
                }

                if (extractedTitle.isBlank()) {
                    extractedTitle = if (!rawTextHint.isNullOrBlank()) rawTextHint else rawTitle
                }

                if (extractedArtist.isNotBlank() || extractedTitle.isNotBlank()) {
                    return ParsedSong(artist = extractedArtist, title = extractedTitle)
                }

                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
