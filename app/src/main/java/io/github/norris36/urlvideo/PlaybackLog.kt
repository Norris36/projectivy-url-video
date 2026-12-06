package io.github.norris36.urlvideo

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Playback log: every line goes to logcat (tag "UrlVideo") and to a small rolling file in the
 * app's private storage, so stalls from last night can still be read the next morning.
 *
 * Read it from a computer:
 *   adb logcat -s UrlVideo                                        (live)
 *   adb shell run-as io.github.norris36.urlvideo cat files/playback.log   (history, test builds)
 */
object PlaybackLog {

    const val TAG = "UrlVideo"
    private const val FILE_NAME = "playback.log"
    private const val MAX_BYTES = 64 * 1024L

    private var file: File? = null
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    /**
     * Point the log at the app's private files folder.
     * ~~~
     * - remembers the log file location (safe to call many times)
     * ~~~
     * returns Unit: nothing
     */
    fun init(context: Context) {
        if (file == null) file = File(context.applicationContext.filesDir, FILE_NAME)
    }

    /**
     * Write one line to logcat and the rolling file.
     * ~~~
     * - logs to logcat at info level (warn when isProblem is true)
     * - appends a timestamped line to the file, keeping only the newest half when it grows too big
     * - never throws: logging must not break playback
     * ~~~
     * returns Unit: nothing
     */
    @Synchronized
    fun line(message: String, isProblem: Boolean = false) {
        if (isProblem) Log.w(TAG, message) else Log.i(TAG, message)
        val target = file ?: return
        try {
            if (target.length() > MAX_BYTES) {
                val text = target.readText()
                target.writeText(text.substring(text.length / 2).substringAfter('\n'))
            }
            target.appendText("${stamp.format(Date())} ${if (isProblem) "!" else " "} $message\n")
        } catch (e: Exception) {
            Log.w(TAG, "could not write $FILE_NAME: $e")
        }
    }
}
