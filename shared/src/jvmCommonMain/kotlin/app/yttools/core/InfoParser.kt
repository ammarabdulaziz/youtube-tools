package app.yttools.core

import kotlinx.serialization.json.*

internal fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull
internal fun JsonObject.arr(k: String) = this[k] as? JsonArray
internal fun JsonObject.obj(k: String) = this[k] as? JsonObject

/** Turns yt-dlp's --dump-single-json output into the app's models. */
object InfoParser {
    fun video(o: JsonObject): VideoInfo {
        val id = o.str("id") ?: ""
        val formats = o.arr("formats").orEmpty().map { it.jsonObject }
        fun size(f: JsonObject) = (f.num("filesize") ?: f.num("filesize_approx"))?.toLong()
        val audio = formats.filter { it.str("vcodec") == "none" && (it.str("acodec") ?: "none") != "none" }
        val audioBytes = (audio.filter { it.str("ext") == "m4a" }.ifEmpty { audio }).mapNotNull(::size).maxOrNull()
        val qualities = formats.filter { (it.str("vcodec") ?: "none") != "none" && it.num("height") != null }
            .groupBy { f -> minOf(f.num("height")!!, f.num("width") ?: Double.MAX_VALUE).toInt() }
            .map { (res, fs) ->
                val fps = fs.maxOf { it.num("fps") ?: 0.0 }.toInt()
                val top = fs.filter { (it.num("fps") ?: 0.0).toInt() == fps }
                // Matches the engine's preference for H.264 when it exists at this size.
                val chosen = top.filter { it.str("vcodec")!!.startsWith("avc") }.ifEmpty { top }
                Quality(res, fps, fs.any { (it.str("dynamic_range") ?: "SDR") != "SDR" }, chosen.mapNotNull(::size).maxOrNull()?.plus(audioBytes ?: 0))
            }.filter { it.res >= 100 }.sortedByDescending { it.res }
        return VideoInfo(
            id = id,
            url = o.str("webpage_url") ?: "https://www.youtube.com/watch?v=$id",
            title = o.str("title") ?: id,
            channel = o.str("channel") ?: o.str("uploader") ?: "",
            channelUrl = o.str("channel_url"),
            subscribers = o.num("channel_follower_count")?.toLong(),
            duration = o.num("duration") ?: 0.0,
            views = o.num("view_count")?.toLong(),
            likes = o.num("like_count")?.toLong(),
            commentCount = o.num("comment_count")?.toLong(),
            uploadDate = o.str("upload_date"),
            description = o.str("description") ?: "",
            tags = o.arr("tags").orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            categories = o.arr("categories").orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            chapters = o.arr("chapters").orEmpty().map { it.jsonObject }.map { Chapter(it.str("title") ?: "", it.num("start_time") ?: 0.0, it.num("end_time") ?: 0.0) },
            thumbnails = thumbs(o),
            qualities = qualities,
            audioBytes = audioBytes,
            captions = captions(o),
            live = o.str("live_status") in listOf("is_live", "is_upcoming") || o.str("is_live") == "true",
        )
    }

    private fun thumbs(o: JsonObject) = o.arr("thumbnails").orEmpty().map { it.jsonObject }
        .mapNotNull { t -> Thumb(t.str("url") ?: return@mapNotNull null, t.num("width")?.toInt() ?: return@mapNotNull null, t.num("height")?.toInt() ?: 0) }
        .sortedWith(compareByDescending<Thumb> { it.width }.thenBy { if (".webp" in it.url) 1 else 0 }).distinctBy { it.width to it.height }

    private fun captions(o: JsonObject): List<CaptionTrack> {
        fun url(e: JsonElement) = (e as? JsonArray)?.map { it.jsonObject }?.firstOrNull { it.str("ext") == "json3" }?.str("url")
        fun name(e: JsonElement, code: String) = (e as? JsonArray)?.firstNotNullOfOrNull { it.jsonObject.str("name") } ?: code
        val manual = o.obj("subtitles").orEmpty().filterKeys { it != "live_chat" }.map { (c, e) -> CaptionTrack(c, name(e, c), CaptionKind.MANUAL, url(e)) }
        val auto = o.obj("automatic_captions").orEmpty()
        val spoken = auto.keys.filter { it.endsWith("-orig") }.ifEmpty { listOfNotNull(o.str("language")?.takeIf { it in auto }) }
        val original = spoken.map { CaptionTrack(it, name(auto.getValue(it), it).removeSuffix(" (Original)"), CaptionKind.AUTO, url(auto.getValue(it))) }
        val skip = spoken.flatMap { listOf(it, it.removeSuffix("-orig")) }.toSet() + manual.map { it.code }
        val translated = auto.filterKeys { it !in skip }.map { (c, e) -> CaptionTrack(c, name(e, c), CaptionKind.TRANSLATED, url(e)) }.sortedBy { it.name }
        return manual + original + translated
    }

    /** Channels nest their tabs (Videos, Shorts, Live) as playlists inside a playlist, so this flattens them. */
    fun list(o: JsonObject, limit: Int): ListInfo {
        val items = mutableListOf<ListItem>()
        fun walk(entries: JsonArray?) {
            for (e in entries.orEmpty()) {
                val x = e as? JsonObject ?: continue
                if (x.arr("entries") != null) { walk(x.arr("entries")); continue }
                val id = x.str("id") ?: continue
                items += ListItem(
                    id, x.str("url") ?: "https://www.youtube.com/watch?v=$id", x.str("title") ?: id, x.str("channel") ?: x.str("uploader") ?: "",
                    x.num("duration"), x.num("view_count")?.toLong(), x.arr("thumbnails")?.lastOrNull()?.jsonObject?.str("url"),
                )
            }
        }
        walk(o.arr("entries"))
        val unique = items.distinctBy { it.id }
        return ListInfo(o.str("title") ?: "Playlist", o.str("channel") ?: o.str("uploader") ?: "", unique, truncated = unique.size >= limit)
    }

    fun comments(o: JsonObject) = o.arr("comments").orEmpty().map { it.jsonObject }.filter { it.str("parent") == "root" }.map {
        Comment(it.str("author") ?: "", it.str("text") ?: "", it.num("like_count")?.toLong() ?: 0, it.str("_time_text") ?: "", it.str("is_pinned") == "true", it.str("author_is_uploader") == "true")
    }
}
