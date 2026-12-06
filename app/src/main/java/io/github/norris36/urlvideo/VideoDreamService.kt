package io.github.norris36.urlvideo

import android.graphics.Color
import android.net.Uri
import android.service.dreams.DreamService
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView

/**
 * Android screensaver ("daydream") that plays the chosen video full screen on a loop, with sound.
 * It starts when the TV has been idle (also while a show is paused) instead of Google's photo screensaver.
 * Any remote button wakes the TV and ends it.
 */
class VideoDreamService : DreamService() {

    private var video: VideoView? = null

    /**
     * Set up the screensaver window.
     * ~~~
     * - makes it full screen and non-interactive (a button press ends the screensaver)
     * - keeps the screen bright while it plays
     * - adds a VideoView on a black background
     * ~~~
     * returns Unit: nothing
     */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        PreferencesManager.init(this)
        isInteractive = false
        isFullscreen = true
        isScreenBright = true
        val player = VideoView(this)
        video = player
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(player, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        })
    }

    /**
     * Start playing when the screensaver begins.
     * ~~~
     * - loads the currently chosen video and loops it
     * - on a playback error, keeps a black screen instead of crashing
     * ~~~
     * returns Unit: nothing
     */
    override fun onDreamingStarted() {
        super.onDreamingStarted()
        val player = video ?: return
        player.setOnPreparedListener { mp -> mp.isLooping = true; player.start() }
        player.setOnErrorListener { _, _, _ -> true }
        player.setVideoURI(Uri.parse(PreferencesManager.videoUrl))
    }

    /**
     * Stop playing when the screensaver ends.
     * ~~~
     * - stops and releases the video
     * ~~~
     * returns Unit: nothing
     */
    override fun onDreamingStopped() {
        video?.stopPlayback()
        super.onDreamingStopped()
    }
}
