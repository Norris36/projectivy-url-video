# URL Video Wallpaper for Projectivy 🎄

Turn your Android TV or Google TV home screen into a crackling fireplace, falling snow or twinkling Christmas lights.

This is a free wallpaper plugin for [Projectivy Launcher](https://projectivylauncher.com/). It plays a video **straight from the web** as your home screen background, so you don't need to copy any file onto your TV stick. That makes it handy for small sticks with almost no storage and no USB port.

- 🎅 **Built-in Christmas videos**: pick one with the remote. No typing.
- 🔗 **Or any video link**: paste a direct MP4 link, for example one hosted on your own Home Assistant or NAS.
- 📺 **No storage needed**: the video is streamed from its link.

> Status: early release. Feedback and new presets are very welcome. Please [open an issue](https://github.com/Norris36/projectivy-url-video/issues).

## What you need

1. An **Android TV or Google TV** device (TV, stick or box) running Android 6 or newer.
2. **Projectivy Launcher**, free from Google Play.
3. **Projectivy Premium**, a small one-time purchase inside Projectivy. Projectivy requires it for *any* external wallpaper plugin. It isn't a fee for this plugin, which is free.

## Install (no computer needed)

1. On the TV, install **Downloader** (by AFTVnews) from Google Play.
2. Open Downloader and enter this address:
   ```
   https://github.com/Norris36/projectivy-url-video/releases/latest/download/projectivy-url-video.apk
   ```
3. When Android asks, allow Downloader to install unknown apps, then tap **Install**.

<details>
<summary>Install with a computer (ADB) instead</summary>

Turn on developer options and network debugging on the TV, then:

```sh
adb connect <tv-ip-address>
adb install -r projectivy-url-video.apk
```
</details>

## Set it up

1. Open **Projectivy Settings → Appearance → Wallpaper**.
2. Choose **URL Video Wallpaper** as the wallpaper source.
3. Open its settings and pick a video under **Christmas videos**, or paste your own link under **Custom video URL**.
4. Optional: set the video wallpaper volume in Projectivy if you want the crackle, or mute it.

Typing links with a TV remote is painful. Use the **Google TV app** on your phone as a keyboard, and paste the link there.

## Get Christmas videos

### 1. Built-in presets

These are free to use. Their creators are credited here and inside Projectivy:

| Video | Length | Quality | Creator | Licence |
|---|---|---|---|---|
| [Holiday Fireplace](https://archive.org/details/betv-16515bcm-fireplace-plain) | 30 min | 480p | BCTV / Internet Archive | CC BY-SA 3.0 |
| [Christmas Bubble Lights](https://archive.org/details/ChristmasBubbleLight) | 31 s | 1080p | Jeffrey Beach (Beachfront Productions) | CC BY 3.0 |
| [Snow Falling](https://archive.org/details/SnowFalling_201402) | 79 s | 1080p | Jeffrey Beach (Beachfront Productions) | CC BY 3.0 |
| [Snow Falling Towards Camera](https://archive.org/details/SnowFallingTowardsCameraFreeStockFootage) | 50 s | 1080p | Jeffrey Beach (Beachfront Productions) | CC BY 3.0 |
| [Fireplace, classic](https://archive.org/details/fireplace) | 4 min | 240p | Internet Archive community | Public domain |

### 2. Find more free videos on the Internet Archive

1. Search the [Internet Archive's movies](https://archive.org/search?query=christmas+fireplace&and%5B%5D=mediatype%3A%22movies%22) for "fireplace", "snow", "christmas lights" or "yule log".
2. On the item page, check the **licence** (look for Public Domain or Creative Commons). Uploaders sometimes tag things wrongly, so use common sense.
3. Under **Download options**, right-click the **MPEG4** or **h.264** file and copy the link. It looks like `https://archive.org/download/<item>/<file>.mp4`.
4. Paste it under **Custom video URL**.

### 3. Use your own video (Home Assistant, NAS, any web server)

Any web server that serves a plain MP4 file works.

**Home Assistant:**
1. Put the video in the `www` folder of your Home Assistant config, e.g. `/config/www/christmas.mp4`. Restart Home Assistant if you just created the folder.
2. Use the link `http://homeassistant.local:8123/local/christmas.mp4` (or your Home Assistant's IP address).
3. ⚠️ Files in `www` are **not password protected**. Anyone on your network who knows the link can open them. That's fine for a fireplace video, but don't put private files there.

**NAS or Raspberry Pi:** serve the folder with nginx, Caddy or your NAS's web server. Avoid Python's `http.server`, because it doesn't support the partial downloads (HTTP range requests) that video players use.

### Video tips

- **MP4 with H.264 video** (and AAC audio) is the safest format for TV devices.
- **1080p is plenty.** Very high bitrates can stutter on cheap sticks over Wi-Fi.
- Make sure the file can start playing before it has fully downloaded ("fast start"):
  ```sh
  ffmpeg -i input.mp4 -c copy -movflags +faststart christmas.mp4
  ```

## Add a preset

Know a great, freely licensed winter or Christmas video? Add it to [`Presets.kt`](app/src/main/java/io/github/norris36/urlvideo/Presets.kt) and open a pull request. A preset must:

- be public domain or Creative Commons that allows reuse, with the creator and licence filled in,
- be a direct `https://` link to an H.264 MP4,
- support range requests and have fast start. Internet Archive links do both.

## Build from source

```sh
./gradlew :app:assembleDebug   # APK in app/build/outputs/apk/debug/
```

Every push to `dev` publishes a test build at
`https://github.com/Norris36/projectivy-url-video/releases/download/dev-build/projectivy-url-video.apk`.
Every merge to `main` publishes a normal release.

Maintainers: release signing uses a key stored in GitHub Actions secrets. Run `scripts/setup-signing.sh` once to create it, and keep the key backed up. Android only installs updates signed with the same key.

## Credits and licence

- Built on the official [Projectivy wallpaper provider template](https://github.com/spocky/projectivy-plugin-wallpaper-provider) by spocky (Apache-2.0).
- Preset videos belong to their creators and are used under the licences listed above.
- This plugin is licensed under the [Apache License 2.0](LICENSE). It is not affiliated with Projectivy.
