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

        val listUrl = PreferencesManager.myListUrl
        actions.add(
            GuidedAction.Builder(context)
                .id(ACTION_ID_MY_VIDEOS)
                .title(R.string.setting_my_videos_title)
                .description(if (listUrl.isBlank()) getString(R.string.setting_my_videos_not_set) else getString(R.string.setting_my_videos_loading))
                .subActions(emptyList())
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

        actions.add(
            GuidedAction.Builder(context)
                .id(ACTION_ID_LIST_URL)
                .title(R.string.setting_list_url_title)
                .description(listUrl.ifBlank { getString(R.string.setting_list_url_hint) })
                .editDescription(listUrl)
                .descriptionEditable(true)
                .descriptionEditInputType(android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI)
                .build()
        )
    }

    /**
     * Start loading the user's own video list once the screen is shown.
     * ~~~
     * - runs after the actions exist, so the "My videos" row can be filled in
     * ~~~
     * returns Unit: nothing
     */
    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadMyVideos()
    }

    /**
     * Fetch the user's video list in the background and show it as pickable rows.
     * ~~~
     * - does nothing visible when no list link is set
     * - downloads the list on a background thread (network is not allowed on the main thread)
     * - back on the main thread, fills the "My videos" row with one sub-row per video
     * - shows a "could not load" note when the list is empty or unreachable
     * ~~~
     * returns Unit: nothing
     */
    private fun loadMyVideos() {
        val listUrl = PreferencesManager.myListUrl
        val row = findActionById(ACTION_ID_MY_VIDEOS) ?: return
        if (listUrl.isBlank()) {
            myVideos = emptyList()
            row.subActions = emptyList()
            row.description = getString(R.string.setting_my_videos_not_set)
            notifyActionChanged(findActionPositionById(ACTION_ID_MY_VIDEOS))
            return
        }
        Thread {
            val videos = MyVideos.fetch(listUrl)
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                myVideos = videos
                row.subActions = videos.mapIndexed { index, video ->
                    GuidedAction.Builder(context)
                        .id(ACTION_ID_MY_VIDEO_BASE + index)
                        .title(video.title)
                        .build()
                }
                row.description = when {
                    videos.isEmpty() -> getString(R.string.setting_my_videos_failed)
                    else -> videos.firstOrNull { it.url == PreferencesManager.videoUrl }?.title
                        ?: resources.getQuantityString(R.plurals.setting_my_videos_count, videos.size, videos.size)
                }
                notifyActionChanged(findActionPositionById(ACTION_ID_MY_VIDEOS))
            }
        }.start()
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
        if (action.id >= ACTION_ID_MY_VIDEO_BASE) {
            myVideos.getOrNull((action.id - ACTION_ID_MY_VIDEO_BASE).toInt())?.let { applyVideoUrl(it.url) }
        } else {
            Presets.christmas.getOrNull((action.id - ACTION_ID_PRESET_BASE).toInt())?.let { applyVideoUrl(it.url) }
        }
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
        if (action.id == ACTION_ID_LIST_URL) {
            val edited = action.editDescription?.toString().orEmpty().trim()
            if (edited.isEmpty() || Presets.isUsableUrl(edited)) {
                PreferencesManager.myListUrl = edited
                action.description = edited.ifBlank { getString(R.string.setting_list_url_hint) }
                notifyActionChanged(findActionPositionById(ACTION_ID_LIST_URL))
                findActionById(ACTION_ID_MY_VIDEOS)?.description = getString(R.string.setting_my_videos_loading)
                notifyActionChanged(findActionPositionById(ACTION_ID_MY_VIDEOS))
                loadMyVideos()
            } else {
                Toast.makeText(requireContext(), R.string.toast_invalid_url, Toast.LENGTH_LONG).show()
                action.editDescription = PreferencesManager.myListUrl
                notifyActionChanged(findActionPositionById(ACTION_ID_LIST_URL))
            }
            return GuidedAction.ACTION_ID_CURRENT
        }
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

        myVideos.firstOrNull { it.url == saved }?.let { mine ->
            findActionById(ACTION_ID_MY_VIDEOS)?.description = mine.title
            notifyActionChanged(findActionPositionById(ACTION_ID_MY_VIDEOS))
        }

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
        Presets.findByUrl(url)?.title
            ?: myVideos.firstOrNull { it.url == url }?.title
            ?: "${getString(R.string.setting_custom_video)}: $url"

    /** The user's own videos as last loaded from their list link. */
    private var myVideos: List<MyVideo> = emptyList()

    companion object {
        private const val ACTION_ID_NOW_PLAYING = 1L
        private const val ACTION_ID_PRESETS = 2L
        private const val ACTION_ID_URL = 3L
        private const val ACTION_ID_MY_VIDEOS = 4L
        private const val ACTION_ID_LIST_URL = 5L
        private const val ACTION_ID_PRESET_BASE = 100L
        private const val ACTION_ID_MY_VIDEO_BASE = 1000L
    }
}
