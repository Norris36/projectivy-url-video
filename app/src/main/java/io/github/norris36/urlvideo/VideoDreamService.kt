package io.github.norris36.urlvideo

import android.graphics.Color
import android.service.dreams.DreamService
import android.view.Gravity
import android.widget.FrameLayout

/**
 * Android screensaver ("daydream") that plays the chosen video full screen on a loop, with sound.
 * It starts when the TV has been idle (also while a show is paused) instead of Google's photo screensaver.
 * Any remote button wakes the TV and ends it.
 */
class VideoDreamService : DreamService() {

    private var video: LoopingVideo? = null

    /**
     * Set up the screensaver window.
     * ~~~
     * - makes it full screen and non-interactive (a button press ends the screensaver)
     * - keeps the screen bright while it plays
     * - puts the shared looping player on a black background
     * ~~~
     * returns Unit: nothing
     */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        PreferencesManager.init(this)
        isInteractive = false
        isFullscreen = true
        isScreenBright = true
        val player = LoopingVideo(this, "screensaver")
        video = player
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(player.view, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        })
    }

    /**
     * Start playing when the screensaver begins.
     * ~~~
     * - loads the currently chosen video and loops it
     * - on a playback error the screen stays black (the error is logged)
     * ~~~
     * returns Unit: nothing
     */
    override fun onDreamingStarted() {
        super.onDreamingStarted()
        video?.play(PreferencesManager.videoUrl)
    }

    /**
     * Stop playing when the screensaver ends.
     * ~~~
     * - stops and releases the video
     * ~~~
     * returns Unit: nothing
     */
    override fun onDreamingStopped() {
        video?.release()
        super.onDreamingStopped()
    }
}
