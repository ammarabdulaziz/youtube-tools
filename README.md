<img src="assets/icon.svg" width="64" height="64" alt="">

# YouTube Tools

A Mac app and an Android app that download, convert, clip and transcribe YouTube videos. Each one works on its own; there is no server.

- **Video** up to 8K as MP4, MKV or WebM, with optional subtitles, chapter splitting and sponsor removal
- **Audio** as MP3, M4A, Opus, FLAC or WAV, with title, artist and square cover
- **Clips** as video, MP3, GIF or ringtone
- **Transcripts** from YouTube's captions: search, copy, or save as TXT, SRT or VTT
- **Playlists, channels and batches** through a queue with cancel, retry and resume
- **Info**: stats, tags, chapters, comments and thumbnails, with JSON and CSV export
- **Local files**: convert, shrink and trim your own media

Save only videos you own or have permission to keep. Downloading others' videos breaks YouTube's terms.

## Install

Both files are on the [latest release](../../releases/latest).

**Android 10 or later, 64-bit:** download `YouTube-Tools-android.apk` on the phone and open it. In the YouTube app, use Share > YouTube Tools.

**Mac (Apple silicon):** open `YouTube-Tools-mac.dmg` and drag the app to Applications. It needs `brew install ffmpeg deno`, and downloads yt-dlp itself on first launch.

If downloads start failing, open Settings and choose **Check for update**. YouTube changes often, and yt-dlp releases fixes for it.

## Layout

| Folder | What it holds |
| --- | --- |
| `shared` | All screens, the queue, and the yt-dlp and ffmpeg logic |
| `androidApp` | Android storage, sharing, background service, bundled engine |
| `desktopApp` | Mac window, file dialogs, engine setup |

Colors, type and grain are in `shared/src/jvmCommonMain/kotlin/app/yttools/ui/Theme.kt`, and the drawings are in `Art.kt` next to it. The app follows the system's light or dark mode unless Settings says otherwise.

## Build

```sh
./gradlew :shared:jvmTest                      # unit tests
./gradlew :desktopApp:test -Plive=/tmp/yt      # real downloads from YouTube
./gradlew :androidApp:assembleRelease          # APK
./gradlew :desktopApp:packageDmg               # Mac app; needs a non-Homebrew JDK 17, such as Corretto
```

The APK is signed with the building machine's debug key unless `keystore.properties` exists. Updates must be signed with the same key, or Android asks you to uninstall first.

Built with [yt-dlp](https://github.com/yt-dlp/yt-dlp), [ffmpeg](https://ffmpeg.org), [youtubedl-android](https://github.com/yausername/youtubedl-android) and Compose Multiplatform. Font: Roboto (OFL). Icons: Lucide (ISC).

## License

The code is under the [MIT License](LICENSE). The font and icons keep their own licenses, in `licenses/`.

The Android app includes youtubedl-android, which is under GPL-3.0. If you share a built APK, the GPL's terms apply to it as a whole.
