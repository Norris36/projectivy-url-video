package io.github.norris36.urlvideo

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView

/**
 * Full-screen player opened from the app icon: plays the chosen video on a loop, with sound.
 * Back leaves, OK (centre button) opens the video list to pick another one.
 */
class PlayerActivity : Activity() {

    private lateinit var video: VideoView
    private lateinit var hint: TextView

    /**
     * Build the full-screen player.
     * ~~~
     * - keeps the screen on and hides the system bars
     * - centres a VideoView on a black background, plus a short hint at the bottom
     * - starts the chosen video
     * ~~~
     * returns Unit: nothing
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PreferencesManager.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        video = VideoView(this)
        hint = TextView(this).apply {
            setText(R.string.player_hint)
            setTextColor(Color.WHITE)
            setShadowLayer(6f, 0f, 0f, Color.BLACK)
            textSize = 16f
            setPadding(0, 0, 0, 48)
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(video, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
            addView(hint, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        }
        setContentView(root)
        hideSystemBars()
    }

    /**
     * (Re)start playback whenever the player comes to the front.
     * ~~~
     * - reads the currently chosen video (it may have changed in the list)
     * - plays it on a loop and fades the hint out after a few seconds
     * - shows a toast if the video cannot be played
     * ~~~
     * returns Unit: nothing
     */
    override fun onResume() {
        super.onResume()
        hint.alpha = 1f
        hint.animate().alpha(0f).setStartDelay(HINT_MILLIS).setDuration(800).start()
        video.setOnPreparedListener { player -> player.isLooping = true; video.start() }
        video.setOnErrorListener { _, _, _ ->
            Toast.makeText(this, R.string.player_error, Toast.LENGTH_LONG).show()
            true
        }
        video.setVideoURI(Uri.parse(PreferencesManager.videoUrl))
    }

    /**
     * Stop playback when the player is left, so it does not play in the background.
     * ~~~
     * - stops and releases the video
     * ~~~
     * returns Unit: nothing
     */
    override fun onPause() {
        video.stopPlayback()
        super.onPause()
    }

    /**
     * Handle remote buttons.
     * ~~~
     * - OK / centre / Enter opens the settings screen to pick another video
     * - everything else (Back included) behaves as normal
     * ~~~
     * returns Boolean: true when the key was handled here
     */
    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    /**
     * Hide the status and navigation bars for a clean full-screen picture.
     * ~~~
     * - applies the immersive sticky flags to the window's decor view
     * ~~~
     * returns Unit: nothing
     */
    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
    }

    companion object {
        private const val HINT_MILLIS = 4000L
    }
}
