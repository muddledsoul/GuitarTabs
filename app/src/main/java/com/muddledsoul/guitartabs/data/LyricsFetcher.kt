package com.muddledsoul.guitartabs.data

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the lyrics of one song from LRCLIB (https://lrclib.net), a free and open lyrics database.
 * Runs only when the user presses "Get lyrics" on a song.
 */
object LyricsFetcher {
    private const val API = "https://lrclib.net/api"
    private const val AGENT = "GuitarTabs 0.1 (https://github.com/muddledsoul/GuitarTabs)"

    /** Returns the lyrics, or null when LRCLIB has none for this song. Throws when offline. */
    fun fetch(title: String, artist: String): String? {
        val track = title.replace(Regex("\\s*[(\\[].*?(feat|with|version|remaster|live|edit).*?[)\\]]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+-\\s+.*$"), "").trim().ifEmpty { title }
        val query = "track_name=" + Uri.encode(track) + "&artist_name=" + Uri.encode(artist)
        request("$API/get?$query")?.let { body ->
            JSONObject(body).optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }?.let { return it }
        }
        val results = JSONArray(request("$API/search?$query") ?: return null)
        for (i in 0 until results.length()) {
            val lyrics = results.getJSONObject(i).optString("plainLyrics")
            if (lyrics.isNotBlank() && lyrics != "null") return lyrics
        }
        return null
    }

    /** Body of a successful response, null for "not found". */
    private fun request(url: String): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", AGENT)
            return when (connection.responseCode) {
                200 -> connection.inputStream.bufferedReader().use { it.readText() }
                404 -> null
                else -> throw IllegalStateException("LRCLIB answered ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }
}
