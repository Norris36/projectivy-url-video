package io.github.norris36.urlvideo

import android.app.Service
import android.content.Intent
import android.os.IBinder
import tv.projectivy.plugin.wallpaperprovider.api.Event
import tv.projectivy.plugin.wallpaperprovider.api.IWallpaperProviderService
import tv.projectivy.plugin.wallpaperprovider.api.Wallpaper
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperDisplayMode
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperType

/**
 * The service Projectivy binds to: it returns one VIDEO wallpaper pointing at the chosen URL.
 * Projectivy itself downloads/streams and loops the video; this plugin only supplies the link.
 */
class WallpaperProviderService : Service() {

    /**
     * Prepare the service.
     * ~~~
     * - opens the shared preferences so the chosen URL can be read
     * ~~~
     * returns Unit: nothing
     */
    override fun onCreate() {
        super.onCreate()
        PreferencesManager.init(this)
    }

    /**
     * Hand Projectivy the plugin interface.
     * ~~~
     * - returns the AIDL binder defined below
     * ~~~
     * returns IBinder: the plugin interface
     */
    override fun onBind(intent: Intent): IBinder = binder

    private val binder = object : IWallpaperProviderService.Stub() {

        /**
         * Return the wallpaper list for a Projectivy event.
         * ~~~
         * - on the timer event, returns a single VIDEO wallpaper for the chosen URL, with credits for presets
         * - on any other event, returns an empty list (keeps the current wallpaper)
         * ~~~
         * returns List<Wallpaper>: the wallpapers Projectivy should show
         */
        override fun getWallpapers(event: Event?): List<Wallpaper> = when (event) {
            is Event.TimeElapsed -> listOf(currentVideoWallpaper())
            else -> emptyList()
        }

        /**
         * Export settings for Projectivy's backup.
         * ~~~
         * - delegates to PreferencesManager.export
         * ~~~
         * returns String: the settings as JSON
         */
        override fun getPreferences(): String = PreferencesManager.export()

        /**
         * Restore settings from Projectivy's backup.
         * ~~~
         * - delegates to PreferencesManager.import
         * ~~~
         * returns Unit: nothing
         */
        override fun setPreferences(params: String) {
            PreferencesManager.import(params)
        }
    }

    /**
     * Build the VIDEO wallpaper for the currently chosen URL.
     * ~~~
     * - reads the saved URL (defaults to the first Christmas preset)
     * - adds title, author/licence and source page when the URL is a built-in preset
     * - uses CROP so the video fills the screen
     * ~~~
     * returns Wallpaper: the wallpaper item for Projectivy
     */
    private fun currentVideoWallpaper(): Wallpaper {
        val url = PreferencesManager.videoUrl
        val preset = Presets.findByUrl(url)
        return Wallpaper(
            uri = url,
            type = WallpaperType.VIDEO,
            displayMode = WallpaperDisplayMode.CROP,
            title = preset?.title,
            source = preset?.sourcePage,
            author = preset?.let { "${it.author} (${it.license})" },
        )
    }
}
