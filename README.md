# Tube — Personal YouTube Client for Android

A native Kotlin + Jetpack Compose Material 3 YouTube client built for personal use with **NewPipeExtractor**, **AndroidX Media3**, **Room**, **Hilt**, and **WorkManager**—with zero Google Play Services, zero API keys, and full offline playback.

## Key Capabilities
- **Browsing & Discovery:** Country-selectable Home & Trending feeds, live search suggestions, search history, type filters (Videos / Channels / Playlists), Channel pages (Videos, Shorts, Playlists, About), and Comments.
- **Premium Media3 Player:** Custom Compose gestures (double-tap ±10s seek, vertical swipe brightness/volume, pinch-to-zoom, long-press 2× speed), quality/speed/audio-track/subtitle pickers, Audio-Only mode, Sleep Timer, Picture-in-Picture, persistent Mini-Player, and remembered positions.
- **Background Playback:** Foreground `MediaSessionService` (`mediaPlayback`) with lock-screen controls, audio focus, becoming-noisy handling, and Bluetooth/headset media buttons.
- **Smart Playback Cache:** Singleton `SimpleCache` with configurable LRU limits (500 MB – Unlimited), custom `TubeCacheKeyFactory` keyed on `videoId + itag + streamType` (resilient to expiring URLs), optional `CacheWriter` full-video preloading, Room-persisted stream metadata for zero-network offline playback, and a Cache Manager ("Keep this video" converts cache to a permanent download).
- **Downloads & Muxing:** Resumable HTTP Range downloads via WorkManager (`dataSync` foreground service), automatic DASH video+audio muxing (`MediaMuxer` fast-path + Media3 `Transformer` fallback), and Storage Access Framework (SAF) folder export.
- **SponsorBlock, RYD & DeArrow:** Privacy-friendly SHA-256 4-char prefix SponsorBlock lookup cached in Room, per-category actions (Auto-skip with Undo snackbar, Skip button, Seekbar-only, Disabled), Return YouTube Dislike counts, and optional DeArrow clean titles.
- **Advanced Local Playlists:** Folders, pinning, 2×2 mosaic or Photo Picker covers, drag-and-drop reordering, swipe-to-remove (Undo) & swipe-to-play-next, multi-select bulk actions, duplicate detection, remote playlist import/sync, M3U/CSV export, JSON backup/restore (plus NewPipe JSON subscription import), and Smart Playlists.
- **UI & Localization:** Material You dynamic color, custom accent palettes, True-Black AMOLED / Dark / Light themes, and English + Bengali (`values-bn`) localization.

## Building Signed Release APKs on GitHub Actions
1. Push this repository to GitHub.
2. Add these repository secrets under **Settings → Secrets and variables → Actions**:
   - `KEYSTORE_BASE64`: Base64-encoded `.jks` keystore (`base64 -w0 my-upload-key.jks`)
   - `STORE_PASSWORD`: Keystore password
   - `KEY_PASSWORD`: Key alias (`upload`) password
3. Trigger the **Android Release Build** workflow in the **Actions** tab and download `Tube-release-apk`.

## Local Build
```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

## Updating NewPipeExtractor
1. Bump `newpipeExtractor` in `gradle/libs.versions.toml` to the latest TeamNewPipe release tag (e.g., `v0.27.1`).
2. Check `com.example.data.extractor.ExtractorProvider` and `ExtractorMapper` if upstream extractor APIs change.
