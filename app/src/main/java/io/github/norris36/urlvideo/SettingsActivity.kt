package io.github.norris36.urlvideo

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.GuidedStepSupportFragment
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperProviderContract

/**
 * Settings screen, opened from the app icon or from Projectivy Settings > Appearance > Wallpaper.
 */
class SettingsActivity : FragmentActivity() {

    /**
     * Show the settings screen.
     * ~~~
     * - warns with a toast if Projectivy Launcher is not installed
     * - adds the settings fragment as the root guided step on first launch
     * ~~~
     * returns Unit: nothing
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!packageManager.isApplicationInstalled(PROJECTIVY_PACKAGE_ID)) {
            Toast.makeText(this, R.string.projectivy_not_installed, Toast.LENGTH_LONG).show()
        }

        val fragment: GuidedStepSupportFragment = SettingsFragment()
        if (savedInstanceState == null) {
            GuidedStepSupportFragment.addAsRoot(this, fragment, android.R.id.content)
        }
    }

    /**
     * Tell Projectivy to fetch the wallpaper again because the chosen video changed.
     * ~~~
     * - builds the WALLPAPER_PROVIDER_UPDATED broadcast aimed at Projectivy
     * - adds this plugin's UUID (as text) and the PREFS_CHANGED reason
     * - sends the broadcast
     * ~~~
     * returns Unit: nothing
     */
    fun requestWallpaperUpdate() {
        val intent = Intent(WallpaperProviderContract.ACTION_WALLPAPER_PROVIDER_UPDATED).apply {
            `package` = PROJECTIVY_PACKAGE_ID
            // The template passed the resource id (an Int) here; Projectivy expects the UUID string.
            putExtra(WallpaperProviderContract.EXTRA_PROVIDER_ID, getString(R.string.plugin_uuid))
            putExtra(WallpaperProviderContract.EXTRA_UPDATE_REASON, WallpaperProviderContract.UpdateReason.PREFS_CHANGED)
        }
        sendBroadcast(intent)
    }

    /**
     * Check whether an app is installed on this device.
     * ~~~
     * - asks the package manager for the app's info
     * - treats "not found" as not installed
     * ~~~
     * returns Boolean: true when the package is installed
     */
    private fun PackageManager.isApplicationInstalled(packageName: String): Boolean {
        return try {
            getApplicationInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    companion object {
        private const val PROJECTIVY_PACKAGE_ID = "com.spocky.projengmenu"
    }
}
