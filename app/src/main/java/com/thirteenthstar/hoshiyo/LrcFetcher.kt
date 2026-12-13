package com.thirteenthstar.hoshiyo

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object LrcFetcher {

    fun fetchForAudioUri(context: Context, uri: Uri, fallbackFileName: String, onResult: (String?) -> Unit) {
        Thread {
            var title = ""
            var artist = ""
            var durationSec = 0

            try {
                val mmr = MediaMetadataRetriever()
                mmr.setDataSource(context, uri)
                title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim().orEmpty()
                artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim().orEmpty()
                val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                durationSec = (durMs / 1000L).toInt()
                mmr.release()
            } catch (_: Exception) {}

            if (title.isEmpty()) {
                title = fallbackFileName
                    .substringBeforeLast(".")
                    .replace(Regex("\\[.*?]|\\(.*?\\)"), "")
                    .replace("_", " ")
                    .trim()
            }

            // 1. Try exact metadata match if artist & title exist
            if (title.isNotEmpty() && artist.isNotEmpty() && durationSec > 0) {
                val exact = queryGetEndpoint(title, artist, durationSec)
                if (!exact.isNullOrBlank()) {
                    onResult(exact)
                    return@Thread
                }
            }

            // 2. Fallback to keyword search
            val query = listOf(title, artist).filter { it.isNotEmpty() }.joinToString(" ")
            val searched = searchByQuery(query)
            onResult(searched)
        }.start()
    }

    fun searchByQuery(query: String): String? {
        if (query.isBlank()) return null
        return try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = URL("https://lrclib.net/api/search?q=$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "HoshiYo-Android/1.0 (https://github.com/o01566375-lab)")
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode != 200) return null
            val arr = JSONArray(conn.inputStream.bufferedReader().readText())
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val synced = item.optString("syncedLyrics", "").trim()
                if (synced.isNotEmpty()) return synced
            }
            // Fall back to plain lyrics if no timestamped LRC exists
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val plain = item.optString("plainLyrics", "").trim()
                if (plain.isNotEmpty()) return plain
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun queryGetEndpoint(title: String, artist: String, durationSec: Int): String? {
        return try {
            val t = URLEncoder.encode(title, "UTF-8")
            val a = URLEncoder.encode(artist, "UTF-8")
            val url = URL("https://lrclib.net/api/get?track_name=$t&artist_name=$a&duration=$durationSec")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "HoshiYo-Android/1.0 (https://github.com/o01566375-lab)")
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode != 200) return null
            val obj = JSONObject(conn.inputStream.bufferedReader().readText())
            obj.optString("syncedLyrics", "").trim().ifEmpty {
                obj.optString("plainLyrics", "").trim().ifEmpty { null }
            }
        } catch (_: Exception) {
            null
        }
    }
}
