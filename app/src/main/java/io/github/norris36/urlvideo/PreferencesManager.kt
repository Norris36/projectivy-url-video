package io.github.norris36.urlvideo

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.preference.PreferenceManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlin.collections.all
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.forEach
import kotlin.collections.mapTo

/**
 * Stores the plugin settings (the chosen video URL) in Android shared preferences.
 */
object PreferencesManager {
    private const val VIDEO_URL_KEY = "video_url_key"

    lateinit var preferences: SharedPreferences

    /**
     * Open the shared preferences for this app.
     * ~~~
     * - loads the default shared preferences for the given context
     * ~~~
     * returns Unit: nothing, the preferences field is set
     */
    fun init(context: Context) {
        preferences = PreferenceManager.getDefaultSharedPreferences(context)
    }

    private val json by lazy {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            allowTrailingComma = true
        }
    }

    /**
     * Run a block of edits on the preferences and save them.
     * ~~~
     * - opens an editor
     * - runs the given operation on it
     * - applies the changes asynchronously
     * ~~~
     * returns Unit: nothing
     */
    private inline fun SharedPreferences.edit(operation: (SharedPreferences.Editor) -> Unit) {
        val editor = this.edit()
        operation(editor)
        editor.apply()
    }

    /**
     * Save one preference value under a key.
     * ~~~
     * - picks the matching typed setter (String, Int, Boolean, Float, Long)
     * - throws for unsupported types
     * ~~~
     * returns Unit: nothing
     */
    operator fun set(key: String, value: Any?) =
        when (value) {
            is String? -> preferences.edit { it.putString(key, value) }
            is Int -> preferences.edit { it.putInt(key, value) }
            is Boolean -> preferences.edit { it.putBoolean(key, value) }
            is Float -> preferences.edit { it.putFloat(key, value) }
            is Long -> preferences.edit { it.putLong(key, value) }
            else -> throw UnsupportedOperationException("Not yet implemented")
        }

    /**
     * Read one preference value by key.
     * ~~~
     * - picks the matching typed getter from the reified type
     * - falls back to the given default (or a type default)
     * ~~~
     * returns T: the stored value or the default
     */
    inline operator fun <reified T : Any> get(
        key: String,
        defaultValue: T? = null
    ): T =
        when (T::class) {
            String::class -> preferences.getString(key, defaultValue as String? ?: "") as T
            Int::class -> preferences.getInt(key, defaultValue as? Int ?: -1) as T
            Boolean::class -> preferences.getBoolean(key, defaultValue as? Boolean ?: false) as T
            Float::class -> preferences.getFloat(key, defaultValue as? Float ?: -1f) as T
            Long::class -> preferences.getLong(key, defaultValue as? Long ?: -1) as T
            else -> throw UnsupportedOperationException("Not yet implemented")
        }

    /** The video URL handed to Projectivy; defaults to the first Christmas preset. */
    var videoUrl: String
        get() = PreferencesManager[VIDEO_URL_KEY, Presets.default.url].ifBlank { Presets.default.url }
        set(value) { PreferencesManager[VIDEO_URL_KEY] = value.trim() }

    /** Address of the user's own video list (videos.json on a home server); empty when not set. */
    var myListUrl: String
        get() = PreferencesManager[MY_LIST_URL_KEY, ""]
        set(value) { PreferencesManager[MY_LIST_URL_KEY] = value.trim() }

    private const val MY_LIST_URL_KEY = "my_list_url_key"

    /** The video last watched in the full-screen player or screensaver (to resume it). */
    var lastWatchedUrl: String
        get() = PreferencesManager[LAST_WATCHED_URL_KEY, ""]
        set(value) { PreferencesManager[LAST_WATCHED_URL_KEY] = value }

    /** Where playback of [lastWatchedUrl] stopped, in milliseconds. */
    var lastWatchedPositionMs: Long
        get() = PreferencesManager[LAST_WATCHED_POSITION_KEY, 0L]
        set(value) { PreferencesManager[LAST_WATCHED_POSITION_KEY] = value }

    private const val LAST_WATCHED_URL_KEY = "last_watched_url_key"
    private const val LAST_WATCHED_POSITION_KEY = "last_watched_position_key"

    /**
     * Export all settings as JSON (Projectivy uses this to back up plugin settings).
     * ~~~
     * - converts every stored preference into a JSON object
     * ~~~
     * returns String: the settings as a JSON string
     */
    fun export(): String {
        return convertSharedPreferencesToJson(preferences)
    }

    /**
     * Restore settings from a JSON string (Projectivy uses this to restore a backup).
     * ~~~
     * - parses the JSON and writes each value back
     * - logs and swallows any error
     * ~~~
     * returns Boolean: true when the import succeeded
     */
    fun import(prefs: String): Boolean {
        try {
            importPreferencesFromJson(preferences, prefs)
        } catch (e: Exception) {
            Log.e("import", "Error importing preferences", e)
            return false
        }
        return true
    }

    /**
     * Turn every stored preference into one JSON object.
     * ~~~
     * - maps Int, Long, Float, Boolean, String and String sets to JSON values
     * - throws for any other type
     * ~~~
     * returns String: the JSON text
     */
    private fun convertSharedPreferencesToJson(sharedPreferences: SharedPreferences): String {
        val prefsJsonObject = buildJsonObject {
            sharedPreferences.all.forEach { (key, value) ->
                when (value) {
                    is Int -> put(key, JsonPrimitive(value))
                    is Long -> put(key, JsonPrimitive(value))
                    is Float -> put(key, JsonPrimitive(value))
                    is Boolean -> put(key, JsonPrimitive(value))
                    is String -> put(key, JsonPrimitive(value))
                    is Set<*> -> if (value.all { it is String }) {
                        put(key, JsonArray(value.map { JsonPrimitive(it as String) }))
                    } else {
                        throw IllegalArgumentException("Unsupported set type")
                    }
                    else -> throw IllegalArgumentException("Unsupported preference type ${value?.javaClass} for key $key")
                }
            }
        }
        return prefsJsonObject.toString()
    }

    /**
     * Write the values of a JSON object back into the preferences.
     * ~~~
     * - parses the JSON text
     * - writes strings, booleans, numbers and string arrays with the matching setter
     * - throws if the JSON is not an object or holds an unsupported value
     * ~~~
     * returns Unit: nothing
     */
    private fun importPreferencesFromJson(sharedPreferences: SharedPreferences, jsonString: String) {
        val jsonElement = json.parseToJsonElement(jsonString)

        if (jsonElement is JsonObject) {
            val editor = sharedPreferences.edit()
            jsonElement.forEach { (key, value) ->
                when (value) {
                    is JsonPrimitive -> {
                        when {
                            value.isString -> editor.putString(key, value.content)
                            value.booleanOrNull != null -> editor.putBoolean(key, value.boolean)
                            value.intOrNull != null -> editor.putInt(key, value.int)
                            value.floatOrNull != null -> editor.putFloat(key, value.float)
                            value.longOrNull != null -> editor.putLong(key, value.long)
                        }
                    }

                    is JsonArray if value.all { it is JsonPrimitive && it.isString } -> {
                        val set = value.mapTo(mutableSetOf()) { it.jsonPrimitive.content }
                        editor.putStringSet(key, set)
                    }

                    else -> throw IllegalArgumentException("Unsupported JSON element type for key $key")
                }
            }
            editor.apply()
        } else {
            throw IllegalArgumentException("Expected JSON object for preferences import")
        }
    }
}