package io.github.norris36.urlvideo

import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** One video from the user's own list (for example the Christmas folder on a Raspberry Pi). */
data class MyVideo(val title: String, val url: String)

/**
 * Reads a small JSON list of the user's own videos from their home server.
 *
 * The list is an array of `{"title": "...", "url": "..."}` objects. A relative `url`
 * (just a file name) is resolved against the list's own address, so a folder can hold
 * `videos.json` next to the MP4 files.
 */
object MyVideos {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Download and parse the video list. Call this off the main thread.
     * ~~~
     * - fetches the list URL with short timeouts (home network, should be fast)
     * - parses the JSON array and keeps entries that have a url
     * - turns relative file names into full links next to the list
     * - logs and returns an empty list on any error
     * ~~~
     * returns List<MyVideo>: the videos, or empty if the list could not be read
     */
    fun fetch(listUrl: String): List<MyVideo> = try {
        val connection = (URL(listUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4000
        }
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        connection.disconnect()
        parse(listUrl, body)
    } catch (e: Exception) {
        Log.w("MyVideos", "Could not read video list $listUrl", e)
        emptyList()
    }

    /**
     * Parse the JSON text of a video list.
     * ~~~
     * - reads each object's title and url
     * - falls back to the file name when the title is missing
     * - resolves relative urls against the list address
     * ~~~
     * returns List<MyVideo>: the parsed videos
     */
    fun parse(listUrl: String, body: String): List<MyVideo> {
        val array = json.parseToJsonElement(body) as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val rawUrl = obj["url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val fullUrl = URI(listUrl).resolve(rawUrl.replace(" ", "%20")).toString()
            val title = obj["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: rawUrl.substringAfterLast('/').substringBeforeLast('.')
            MyVideo(title, fullUrl)
        }
    }
}
