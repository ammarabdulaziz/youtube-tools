package app.yttools.core

import java.io.File

/** How to launch the engine on this device. [ytDlp] is a command prefix, for example [python, yt-dlp/]. */
data class Toolchain(val ytDlp: List<String>, val ffmpeg: String, val ffprobe: String, val binDir: File, val jsRuntime: String?, val env: Map<String, String>)

enum class PickKind { MEDIA, COOKIES }

/** The things that differ between Android and macOS. */
interface Platform {
    val desktop: Boolean
    val dataDir: File
    val workDir: File
    val saveLocation: String
    /** The folder a file with this name is saved in, for messages. */
    fun folderFor(name: String): String = saveLocation
    val appVersion: String
    /** Name of the yt-dlp release file this platform runs. */
    val engineAsset: String

    /** False when the engine must be downloaded before first use. */
    val hasEngine: Boolean get() = true

    /** Unpacks or locates the engine. Safe to call again after an update. */
    fun prepareTools(): Toolchain
    /** Installs a freshly downloaded and checksum-verified engine file. */
    fun installEngine(download: File, version: String)

    /** Moves a finished file somewhere the user can find it. */
    fun publish(file: File, ringtone: Boolean = false): SavedFile
    fun open(file: SavedFile): Boolean
    fun share(files: List<SavedFile>)
    fun openUrl(url: String)
    fun copyText(text: String)
    fun readClipboard(): String?
    fun pick(kind: PickKind, onPicked: (File) -> Unit, onError: (String) -> Unit)
    /** Kills a process and anything it started (yt-dlp runs ffmpeg as a child). */
    fun killTree(process: Process)
    /** Called when the number of unfinished jobs changes, so Android can keep the app alive in the background. */
    fun onQueueChanged(active: List<Job>)
}

fun mimeOf(name: String) = when (name.substringAfterLast('.').lowercase()) {
    "mp4", "m4v" -> "video/mp4"; "mkv" -> "video/x-matroska"; "webm" -> "video/webm"; "mov" -> "video/quicktime"
    "mp3" -> "audio/mpeg"; "m4a", "m4r" -> "audio/mp4"; "opus", "ogg" -> "audio/ogg"; "wav" -> "audio/x-wav"; "flac" -> "audio/flac"
    "gif" -> "image/gif"; "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"
    "txt" -> "text/plain"; "srt" -> "application/x-subrip"; "vtt" -> "text/vtt"; "csv" -> "text/csv"; "json" -> "application/json"
    else -> "application/octet-stream"
}
