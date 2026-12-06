package io.github.norris36.urlvideo

import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/**
 * A full-screen, looping, logged video player shared by the full-screen player and the screensaver.
 *
 * Uses ExoPlayer with a large buffer (about a minute) instead of Android's built-in MediaPlayer,
 * which keeps only a few seconds on cheap TV sticks and stalls on high-bitrate home-server videos.
 * Every start, stall and error is written to [PlaybackLog]. The position is saved every few seconds,
 * so the same video carries on where it stopped (shared by the player and the screensaver).
 */
@OptIn(UnstableApi::class)
class LoopingVideo(context: Context, private val where: String) {

    /** The view to put on screen: no controls, picture fitted to the screen. */
    val view: PlayerView = PlayerView(context).apply {
        useController = false
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        setKeepContentOnPlayerReset(true)
    }

    private val appContext = context.applicationContext
    private val bandwidth = DefaultBandwidthMeter.getSingletonInstance(appContext)
    private var player: ExoPlayer? = null
    private var url = ""
    private var openedAt = 0L
    private var stallStartedAt = 0L
    private var stalls = 0
    private var hasStarted = false
    private var stalledMs = 0L
    private val savePosition = object : Runnable {
        override fun run() {
            rememberPosition()
            view.postDelayed(this, SAVE_EVERY_MS)
        }
    }

    init {
        PlaybackLog.init(context)
    }

    /**
     * Start playing a video on a loop.
     * ~~~
     * - releases any previous player
     * - builds an ExoPlayer with a big buffer (starts after 2.5 s, 8 s after a stall, keeps up to 60 s ahead)
     * - attaches the logging listener, loads the link and starts playing
     * - resumes where this video last stopped, and saves the position every few seconds
     * ~~~
     * returns Unit: nothing
     */
    fun play(videoUrl: String, onError: (() -> Unit)? = null) {
        release()
        url = videoUrl
        openedAt = SystemClock.elapsedRealtime()
        stalls = 0
        stalledMs = 0
        hasStarted = false
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(MIN_BUFFER_MS, MAX_BUFFER_MS, START_BUFFER_MS, RESTART_BUFFER_MS)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val exo = ExoPlayer.Builder(appContext)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidth)
            .build()
        exo.repeatMode = Player.REPEAT_MODE_ONE
        exo.addListener(listener(onError))
        view.player = exo
        player = exo
        val resumeAt = if (PreferencesManager.lastWatchedUrl == videoUrl) PreferencesManager.lastWatchedPositionMs else 0L
        PlaybackLog.line("[$where] open $videoUrl" + if (resumeAt > 0) " (resume at ${clock(resumeAt)})" else "")
        exo.setMediaItem(MediaItem.fromUri(videoUrl), resumeAt.coerceAtLeast(0L))
        exo.prepare()
        exo.playWhenReady = true
        view.postDelayed(savePosition, SAVE_EVERY_MS)
    }

    /**
     * Stop and free the player.
     * ~~~
     * - saves the position so the next start resumes there
     * - logs a session summary (time watched, stalls and their total length, where it stopped)
     * - releases the ExoPlayer and detaches it from the view
     * ~~~
     * returns Unit: nothing
     */
    fun release() {
        val exo = player ?: return
        view.removeCallbacks(savePosition)
        rememberPosition()
        val seconds = (SystemClock.elapsedRealtime() - openedAt) / 1000
        PlaybackLog.line("[$where] session: watched ${clock(seconds * 1000)}, $stalls stall(s) " +
            "totalling ${stalledMs / 1000}s, stopped at ${positionText()} of ${clock(exo.duration)}")
        view.player = null
        exo.release()
        player = null
    }

    /**
     * Save where the current video is, so it can resume there.
     * ~~~
     * - only once the video has actually started (a failed start must not wipe the old position)
     * - stores the link and the position in the preferences
     * ~~~
     * returns Unit: nothing
     */
    private fun rememberPosition() {
        val exo = player ?: return
        if (!hasStarted) return
        PreferencesManager.lastWatchedUrl = url
        PreferencesManager.lastWatchedPositionMs = exo.currentPosition
    }

    /**
     * Build the listener that turns player events into log lines.
     * ~~~
     * - logs the time to first picture, every stall start/end with its length and the measured speed
     * - logs loops and errors; on an error calls onError (if given)
     * ~~~
     * returns Player.Listener: the listener to attach
     */
    private fun listener(onError: (() -> Unit)?) = object : Player.Listener {

        override fun onPlaybackStateChanged(state: Int) {
            val now = SystemClock.elapsedRealtime()
            when (state) {
                Player.STATE_BUFFERING -> if (hasStarted) {
                    stallStartedAt = now
                    stalls++
                    PlaybackLog.line("[$where] stall #$stalls at ${positionText()} (speed ${speedText()})", isProblem = true)
                }
                Player.STATE_READY -> if (!hasStarted) {
                    hasStarted = true
                    PlaybackLog.line("[$where] playing after ${now - openedAt} ms (speed ${speedText()})")
                } else if (stallStartedAt > 0) {
                    PlaybackLog.line("[$where] resumed after ${now - stallStartedAt} ms stall")
                    stalledMs += now - stallStartedAt
                    stallStartedAt = 0
                }
                else -> Unit
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) PlaybackLog.line("[$where] loop")
        }

        override fun onPlayerError(error: PlaybackException) {
            PlaybackLog.line("[$where] error ${error.errorCodeName}: ${error.message} (${error.cause}) url=$url", isProblem = true)
            onError?.invoke()
        }
    }

    /**
     * Describe the current playback position.
     * ~~~
     * - reads the player position and formats it as m:ss
     * ~~~
     * returns String: e.g. "12:05"
     */
    private fun positionText(): String = clock(player?.currentPosition ?: 0L)

    /**
     * Format a length of time for the log.
     * ~~~
     * - converts milliseconds to m:ss (unknown or negative times show as "?")
     * ~~~
     * returns String: e.g. "61:05"
     */
    private fun clock(millis: Long): String {
        if (millis < 0) return "?"
        val seconds = millis / 1000
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    /**
     * Describe the download speed ExoPlayer has measured.
     * ~~~
     * - reads the bandwidth meter's estimate and converts bits/s to Mbit/s
     * ~~~
     * returns String: e.g. "42.0 Mbit/s"
     */
    private fun speedText(): String = "%.1f Mbit/s".format(bandwidth.bitrateEstimate / 1_000_000.0)

    companion object {
        private const val MIN_BUFFER_MS = 30_000
        private const val MAX_BUFFER_MS = 60_000
        private const val START_BUFFER_MS = 2_500
        private const val RESTART_BUFFER_MS = 8_000
        private const val SAVE_EVERY_MS = 10_000L
    }
}
