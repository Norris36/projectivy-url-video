package io.github.norris36.urlvideo

/**
 * A ready-made video that can be picked with the TV remote, so nobody has to type a URL.
 *
 * Every preset must be:
 * - freely licensed (public domain or Creative Commons that allows reuse), with the author credited,
 * - a direct HTTPS link to an H.264 MP4 that supports HTTP range requests and has its index
 *   ("moov") at the start of the file, so it starts streaming immediately.
 */
data class Preset(
    val title: String,
    val url: String,
    val author: String,
    val license: String,
    val sourcePage: String,
)

/**
 * The built-in preset catalogue (add more via pull request, see README "Add a preset").
 */
object Presets {

    val christmas: List<Preset> = listOf(
        Preset(
            title = "HD Fireplace (10 min loop)",
            url = "https://github.com/Norris36/projectivy-url-video/releases/download/media-1/hd-fireplace-1080p.mp4",
            author = "free video library (Wikimedia Commons)",
            license = "CC BY 3.0",
            sourcePage = "https://commons.wikimedia.org/wiki/File:Fantastic-fireplace-fire-chimney-hearth-_background_-_texture_-_motion_graphics_-_free_video_library.webm",
        ),
        Preset(
            title = "Holiday Fireplace (30 min)",
            url = "https://archive.org/download/betv-16515bcm-fireplace-plain/betv-16515bcm-fireplace-plain.mp4",
            author = "BCTV / Internet Archive",
            license = "CC BY-SA 3.0",
            sourcePage = "https://archive.org/details/betv-16515bcm-fireplace-plain",
        ),
        Preset(
            title = "Christmas Bubble Lights (HD)",
            url = "https://archive.org/download/ChristmasBubbleLight/BubbleLightsH.264Final.mp4",
            author = "Jeffrey Beach (Beachfront Productions)",
            license = "CC BY 3.0",
            sourcePage = "https://archive.org/details/ChristmasBubbleLight",
        ),
        Preset(
            title = "Snow Falling (HD)",
            url = "https://archive.org/download/SnowFalling_201402/Snow%20H264.mp4",
            author = "Jeffrey Beach (Beachfront Productions)",
            license = "CC BY 3.0",
            sourcePage = "https://archive.org/details/SnowFalling_201402",
        ),
        Preset(
            title = "Snow Falling Towards Camera (HD)",
            url = "https://archive.org/download/SnowFallingTowardsCameraFreeStockFootage/Snow%20Falling%20Towards%20Camera%20H264.mp4",
            author = "Jeffrey Beach (Beachfront Productions)",
            license = "CC BY 3.0",
            sourcePage = "https://archive.org/details/SnowFallingTowardsCameraFreeStockFootage",
        ),
        Preset(
            title = "Fireplace, classic (4 min, low-res)",
            url = "https://archive.org/download/fireplace/FireplaceGlenLakeMi.11-06-07_512kb.mp4",
            author = "Internet Archive community upload",
            license = "Public domain",
            sourcePage = "https://archive.org/details/fireplace",
        ),
    )

    /** The video shown before the user has picked anything. */
    val default: Preset = christmas.first()

    /**
     * Find the preset that uses a given video URL.
     * ~~~
     * - compares the URL against every built-in preset
     * - returns the first exact match
     * ~~~
     * returns Preset?: the matching preset, or null when the URL is a custom link
     */
    fun findByUrl(url: String): Preset? = christmas.firstOrNull { it.url == url }

    /**
     * Check that a user-entered string can be used as a video link.
     * ~~~
     * - trims whitespace
     * - accepts only http:// or https:// links with something after the scheme
     * ~~~
     * returns Boolean: true when the link looks usable
     */
    fun isUsableUrl(url: String): Boolean {
        val trimmed = url.trim()
        return (trimmed.startsWith("https://") || trimmed.startsWith("http://")) &&
            trimmed.substringAfter("://").isNotBlank()
    }
}
