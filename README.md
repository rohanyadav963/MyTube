# MyTube

Modern offline native Android media player built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Coil Compose**, and **AndroidX Media3 (ExoPlayer / UI / Session)**.

## Direct Downloads

- **Android APK v2.1.0 (`4.4 MB`):** [Download mytube.apk](https://github.com/rohanyadav963/MyTube/raw/main/mytube.apk)
- **Full Source Code ZIP:** [Download main.zip](https://github.com/rohanyadav963/MyTube/archive/refs/heads/main.zip)

## Features

- **Online / Watch (100% Ad-Free + Hybrid Shield)** — Dedicated `Online` tab powered by `NewPipeExtractor v0.27.1` + `OkHttp` + invisible `HybridWebViewExtractor`:
  - **Trending (India `IN`)** feed in native 16:9 YouTube cards with background `LruCache` stream pre-fetching (`StreamCacheManager`).
  - **Music (Online YT Music)** sub-tab using NewPipe's `music_songs` filter for direct audio-only streaming into the YT Music player with background playback and one-tap download.
  - **Subscriptions** stored locally in **Room** (`SubscribedChannelEntity`) without Google login.
  - **Search** with real-time autocomplete suggestions (`getSuggestionExtractor`).
  - Adaptive **1080p+** streaming via Media3 **`MergingMediaSource`** on a single shared persistent `ExoPlayer` (`SharedPlayerManager`), inheriting the `0.5x–4x` speed slider, left-hold `2x` reverse / right-hold `2x` forward, custom seekbar, and `5s` auto-hide controls.
  - **Invisible Hybrid Brave-Style Shield** (`AdShieldInterceptor` + off-screen `1x1` `WebView`): auto-syncs lightweight EasyList/host filter rules every 24 hours (with bundled offline fallback) and sniffs clean `googlevideo.com/videoplayback` URLs straight into native `ExoPlayer` if NewPipe fails or throttles.
  - **Draggable Floating Video Mini-Player & True Background Play** via unified foreground `MediaSessionService` (`AudioPlaybackService`) with lock-screen controls and System PiP for both Online/Offline Videos and YT Music.
  - Optional one-tap **Download** (Video `.mp4` + `.jpg` to `Download/YouTube_Videos/`, Audio + `.jpg` to `Download/YouTube_Audio/`).
- **System Videos (`MyTube`)** — Scans all accessible device videos (including `Download/YouTube_Videos/` with matching `.jpg` thumbnails), folder filter chips, real-time search, red watch-progress bars, and cached video frame thumbnails.
- **System Audio (`MyTube Music`)** — Scans all accessible device audio (including `Download/YouTube_Audio/` with matching `.jpg` cover art), dark-red vertical gradient UI, `Play all` / `Shuffle`, background playback via `MediaSessionService`, notification/lock-screen controls, and persistent sticky mini-player.
- **Hidden Media** — Hide/unhide any video or audio file without deleting, moving, renaming, or modifying original files; persisted across restarts and rescans.
- **My Playlists** — Create, rename, and delete custom playlists holding both video and audio references (zero physical file duplication). Same media can belong to multiple playlists.
- **Advanced Video Player**
  - Speed controller: `-` / `+` buttons (`0.25x` steps), continuous slider (`0.5x`–`4.0x`), presets (`0.5x`–`4x`), reset to `1x`.
  - Press & hold gestures: **Left side hold = `2x` reverse back**, **Right side hold = `2x` forward speed** (restores previous speed on release/cancel).
  - Double-tap left/right for `±10s` seek.
  - Custom draggable seek bar with buffered track & floating timestamp tooltip.
  - Automatic **5-second** control hide timer (resets on interaction; pauses while scrubbing/adjusting speed).
  - Fullscreen landscape rotation & Picture-in-Picture (PiP) mode.
  - Persistent resume-playback progress tracking.
- **Music Player Gestures** — Horizontal swipe on artwork for previous/next song, upward swipe for scrollable queue/song list, shuffle, repeat modes (`OFF` / `ALL` / `ONE`).
- **On-Device Media Compression** — Native `MediaExtractor` / `MediaCodec` / `MediaMuxer` video (`H.264`) and audio (`AAC-LC` `.m4a`) compression with Lossless Remux, High Quality, Balanced, and Compact presets, progress tracking, cancellation, storage check, separate output saving (`Download/MyTube_Compressed/` or custom SAF folder), and preview playback.
- **File Management** — Explicit confirmation dialog to permanently delete a media file together with its companion `.jpg` artwork.

## Open in Android Studio

1. Clone or download this repository as a ZIP and extract it.
2. Open the `MyTube` folder in **Android Studio** (`File → Open`).
3. Let Android Studio generate `local.properties` and complete **Gradle Sync**.
4. Connect an Android device (USB Debugging ON) or start an emulator, then click **Run ▶**.

## Tech Stack

- Kotlin `2.0.21` • AGP `8.6.1` • Gradle `8.8`
- `minSdk = 26` • `targetSdk = 35` • `compileSdk = 35`
- Jetpack Compose BOM `2024.12.01` • Material 3 • Material Icons Extended
- AndroidX Media3 `1.5.1` (`exoplayer`, `ui`, `session`, `common`)
- Coil Compose `2.7.0`
