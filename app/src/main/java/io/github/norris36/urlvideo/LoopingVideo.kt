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
 * Every start, stall and error is written to [PlaybackLog].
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

    init {
        PlaybackLog.init(context)
    }

    /**
     * Start playing a video on a loop.
     * ~~~
     * - releases any previous player
     * - builds an ExoPlayer with a big buffer (starts after 2.5 s, 8 s after a stall, keeps up to 60 s ahead)
     * - attaches the logging listener, loads the link and starts playing
     * ~~~
     * returns Unit: nothing
     */
    fun play(videoUrl: String, onError: (() -> Unit)? = null) {
        release()
        url = videoUrl
        openedAt = SystemClock.elapsedRealtime()
        stalls = 0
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
        PlaybackLog.line("[$where] open $videoUrl")
        exo.setMediaItem(MediaItem.fromUri(videoUrl))
        exo.prepare()
        exo.playWhenReady = true
    }

    /**
     * Stop and free the player.
     * ~~~
     * - logs a short summary (play time, number of stalls)
     * - releases the ExoPlayer and detaches it from the view
     * ~~~
     * returns Unit: nothing
     */
    fun release() {
        val exo = player ?: return
        val seconds = (SystemClock.elapsedRealtime() - openedAt) / 1000
        PlaybackLog.line("[$where] stop after ${seconds}s, $stalls stall(s)")
        view.player = null
        exo.release()
        player = null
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
    private fun positionText(): String {
        val seconds = (player?.currentPosition ?: 0L) / 1000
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
    }
}
