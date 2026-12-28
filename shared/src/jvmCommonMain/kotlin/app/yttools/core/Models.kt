package app.yttools.core

import kotlinx.serialization.Serializable

@Serializable data class Chapter(val title: String, val start: Double, val end: Double)

@Serializable data class Thumb(val url: String, val width: Int, val height: Int)

/** One downloadable resolution. [res] is the short side, so vertical videos read as 1080p too. */
@Serializable data class Quality(val res: Int, val fps: Int, val hdr: Boolean, val bytes: Long?) {
    val label get() = "${res}p" + if (fps > 30) "$fps" else ""
    val name get() = when { res >= 4320 -> "8K"; res >= 2160 -> "4K"; res >= 1440 -> "2K"; res >= 1080 -> "Full HD"; res >= 720 -> "HD"; else -> "" }
}

enum class CaptionKind { MANUAL, AUTO, TRANSLATED }

@Serializable data class CaptionTrack(val code: String, val name: String, val kind: CaptionKind, val url: String?)

@Serializable data class VideoInfo(
    val id: String,
    val url: String,
    val title: String,
    val channel: String,
    val channelUrl: String? = null,
    val subscribers: Long? = null,
    val duration: Double = 0.0,
    val views: Long? = null,
    val likes: Long? = null,
    val commentCount: Long? = null,
    val uploadDate: String? = null,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val thumbnails: List<Thumb> = emptyList(),
    val qualities: List<Quality> = emptyList(),
    val audioBytes: Long? = null,
    val captions: List<CaptionTrack> = emptyList(),
    val live: Boolean = false,
) {
    val thumb get() = thumbnails.firstOrNull { it.width in 480..1280 }?.url ?: thumbnails.firstOrNull()?.url
}

@Serializable data class ListItem(
    val id: String, val url: String, val title: String, val channel: String = "",
    val duration: Double? = null, val views: Long? = null, val thumb: String? = null,
)

data class ListInfo(val title: String, val channel: String, val items: List<ListItem>, val truncated: Boolean = false, val failed: List<String> = emptyList())

data class Cue(val start: Double, val end: Double, val text: String)

data class Comment(val author: String, val text: String, val likes: Long, val time: String, val pinned: Boolean, val byUploader: Boolean)

data class MediaProbe(val duration: Double, val width: Int, val height: Int, val hasVideo: Boolean, val hasAudio: Boolean, val bytes: Long)

enum class JobKind { VIDEO, AUDIO, CLIP, TRANSCRIPT, THUMBNAIL, LOCAL }
enum class ClipFormat(val label: String) { MP4("Video"), MP3("MP3"), GIF("GIF"), RINGTONE("Ringtone") }

/** Everything needed to run (or re-run) a job. Persisted with the queue so retry works after a restart. */
@Serializable data class JobSpec(
    val kind: JobKind,
    val url: String = "",
    val title: String,
    val thumb: String? = null,
    val res: Int? = null,
    val container: String = "mp4",
    val audioFormat: String = "mp3",
    val audioQuality: String = "320K",
    val start: Double? = null,
    val end: Double? = null,
    val clipFormat: ClipFormat = ClipFormat.MP4,
    val subLang: String? = null,
    val splitChapters: Boolean = false,
    val skipSponsors: Boolean = false,
    val embedInfo: Boolean = true,
    val input: String? = null,
    val target: String = "mp4",
    val crf: Int = 23,
    val duration: Double = 0.0,
) {
    val summary get() = when (kind) {
        JobKind.VIDEO -> container.uppercase() + (res?.let { " ${it}p" } ?: " best") + if (splitChapters) ", by chapter" else ""
        JobKind.AUDIO -> audioFormat.uppercase() + (if (audioFormat == "mp3") " ${audioQuality.removeSuffix("K")} kbps" else "") + if (splitChapters) ", by chapter" else ""
        JobKind.CLIP -> "${clipFormat.label} clip, ${clock(start ?: 0.0)} to ${clock(end ?: 0.0)}"
        JobKind.TRANSCRIPT -> "Transcript"
        JobKind.THUMBNAIL -> "Thumbnail"
        JobKind.LOCAL -> "Converted to ${target.uppercase()}"
    }
}

enum class JobStatus { QUEUED, RUNNING, DONE, FAILED, CANCELLED }

@Serializable data class SavedFile(val name: String, val ref: String, val bytes: Long, val mime: String)

@Serializable data class Job(
    val id: String,
    val spec: JobSpec,
    val status: JobStatus = JobStatus.QUEUED,
    val progress: Float = 0f,
    val stage: String = "Waiting",
    val speed: String = "",
    val error: String? = null,
    val files: List<SavedFile> = emptyList(),
) {
    val active get() = status == JobStatus.QUEUED || status == JobStatus.RUNNING
}

/** AUTO follows the phone or the Mac. */
@Serializable enum class Theme(val label: String) { AUTO("Automatic"), LIGHT("Light"), DARK("Dark") }

@Serializable data class Settings(
    val parallel: Int = 2,
    val embedInfo: Boolean = true,
    val skipSponsors: Boolean = false,
    val cookies: Boolean = false,
    val res: Int = 1080,
    val container: String = "mp4",
    val audioFormat: String = "mp3",
    val audioQuality: String = "320K",
    val theme: Theme = Theme.AUTO,
)

@Serializable data class Saved(val settings: Settings = Settings(), val jobs: List<Job> = emptyList(), val recents: List<ListItem> = emptyList())
