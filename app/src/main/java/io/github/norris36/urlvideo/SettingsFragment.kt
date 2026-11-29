package io.github.norris36.urlvideo

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.leanback.app.GuidedStepSupportFragment
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction

/**
 * Remote-friendly settings: pick a Christmas preset from a list, or paste a custom MP4 link.
 */
class SettingsFragment : GuidedStepSupportFragment() {

    /**
     * Build the header shown on the left of the settings screen.
     * ~~~
     * - shows the plugin name, version and description with the plugin icon
     * ~~~
     * returns Guidance: the header content
     */
    override fun onCreateGuidance(savedInstanceState: Bundle?): Guidance {
        return Guidance(
            getString(R.string.plugin_name),
            "v${BuildConfig.VERSION_NAME}\n\n${getString(R.string.plugin_description)}",
            getString(R.string.settings),
            AppCompatResources.getDrawable(requireActivity(), R.drawable.ic_plugin)
        )
    }

    /**
     * Build the list of settings actions.
     * ~~~
     * - adds a read-only "Now playing" row with the current video
     * - adds an expandable list of Christmas presets
     * - adds an editable custom URL row
     * ~~~
     * returns Unit: nothing, the actions list is filled
     */
    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        PreferencesManager.init(requireContext())
        val currentUrl = PreferencesManager.videoUrl

        actions.add(
            GuidedAction.Builder(context)
                .id(ACTION_ID_NOW_PLAYING)
                .title(R.string.setting_now_playing_title)
                .description(nowPlayingLabel(currentUrl))
                .infoOnly(true)
                .focusable(false)
                .build()
        )

        val presetActions = Presets.christmas.mapIndexed { index, preset ->
            GuidedAction.Builder(context)
                .id(ACTION_ID_PRESET_BASE + index)
                .title(preset.title)
                .description("${preset.author} · ${preset.license}")
                .build()
        }
        actions.add(
            GuidedAction.Builder(context)
                .id(ACTION_ID_PRESETS)
                .title(R.string.setting_presets_title)
                .description(Presets.findByUrl(currentUrl)?.title ?: getString(R.string.setting_custom_video))
                .subActions(presetActions)
                .build()
        )

        actions.add(
            GuidedAction.Builder(context)
                .id(ACTION_ID_URL)
                .title(R.string.setting_url_title)
                .description(currentUrl)
                .editDescription(currentUrl)
                .descriptionEditable(true)
                .descriptionEditInputType(android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI)
                .build()
        )
    }

    /**
     * Handle a preset being picked from the expanded list.
     * ~~~
     * - maps the clicked sub-action back to its preset
     * - saves the preset URL and refreshes Projectivy
     * ~~~
     * returns Boolean: true so the preset list collapses after a pick
     */
    override fun onSubGuidedActionClicked(action: GuidedAction): Boolean {
        val index = (action.id - ACTION_ID_PRESET_BASE).toInt()
        Presets.christmas.getOrNull(index)?.let { applyVideoUrl(it.url) }
        return true
    }

    /**
     * Handle the custom URL being edited and confirmed.
     * ~~~
     * - reads the edited text
     * - saves it if it is an http(s) link, otherwise shows an error toast and restores the old value
     * ~~~
     * returns Long: ACTION_ID_CURRENT so focus stays on the URL row
     */
    override fun onGuidedActionEditedAndProceed(action: GuidedAction): Long {
        if (action.id == ACTION_ID_URL) {
            val edited = action.editDescription?.toString().orEmpty()
            if (Presets.isUsableUrl(edited)) {
                applyVideoUrl(edited)
            } else {
                Toast.makeText(requireContext(), R.string.toast_invalid_url, Toast.LENGTH_LONG).show()
                action.editDescription = PreferencesManager.videoUrl
                notifyActionChanged(findActionPositionById(ACTION_ID_URL))
            }
        }
        return GuidedAction.ACTION_ID_CURRENT
    }

    /**
     * Save a new video URL and update the screen and Projectivy.
     * ~~~
     * - stores the URL in preferences
     * - updates the "Now playing", presets and URL rows
     * - asks Projectivy to reload the wallpaper and confirms with a toast
     * ~~~
     * returns Unit: nothing
     */
    private fun applyVideoUrl(url: String) {
        PreferencesManager.videoUrl = url
        val saved = PreferencesManager.videoUrl

        findActionById(ACTION_ID_NOW_PLAYING)?.description = nowPlayingLabel(saved)
        notifyActionChanged(findActionPositionById(ACTION_ID_NOW_PLAYING))

        findActionById(ACTION_ID_PRESETS)?.description =
            Presets.findByUrl(saved)?.title ?: getString(R.string.setting_custom_video)
        notifyActionChanged(findActionPositionById(ACTION_ID_PRESETS))

        findActionById(ACTION_ID_URL)?.let {
            it.description = saved
            it.editDescription = saved
        }
        notifyActionChanged(findActionPositionById(ACTION_ID_URL))

        (activity as? SettingsActivity)?.requestWallpaperUpdate()
        Toast.makeText(requireContext(), R.string.toast_saved, Toast.LENGTH_SHORT).show()
    }

    /**
     * Describe the current video for the "Now playing" row.
     * ~~~
     * - uses the preset title when the URL is a preset
     * - otherwise shows "Custom video" and the link
     * ~~~
     * returns String: the label text
     */
    private fun nowPlayingLabel(url: String): String =
        Presets.findByUrl(url)?.title ?: "${getString(R.string.setting_custom_video)}: $url"

    companion object {
        private const val ACTION_ID_NOW_PLAYING = 1L
        private const val ACTION_ID_PRESETS = 2L
        private const val ACTION_ID_URL = 3L
        private const val ACTION_ID_PRESET_BASE = 100L
    }
}
