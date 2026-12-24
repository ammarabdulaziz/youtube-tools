package app.yttools.core

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request

/** An error whose message is written for the user. [detail] holds the raw tool output. */
class EngineException(message: String, val detail: String = "") : Exception(message)

class Update(val progress: Float, val stage: String, val speed: String = "")

const val LIST_LIMIT = 500

class Engine(private val p: Platform, private val settings: () -> Settings) {
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private var tools: Toolchain? = null
    val cookiesFile get() = File(p.dataDir, "cookies.txt")

    suspend fun tools(): Toolchain = lock.withLock {
        tools ?: withContext(Dispatchers.IO) {
            if (!p.hasEngine) fetch(latest())
            p.prepareTools()
        }.also { tools = it }
    }

    private suspend fun ytDlp(args: List<String>, keepOutput: Boolean = true, onError: ((String) -> Unit)? = null, onLine: ((String) -> Unit)? = null): String {
        val t = tools()
        val base = buildList {
            addAll(t.ytDlp)
            addAll(listOf("--ignore-config", "--ffmpeg-location", t.binDir.path, "--cache-dir", File(p.dataDir, "yt-cache").path, "--socket-timeout", "25", "--retries", "5", "--encoding", "utf-8"))
            t.jsRuntime?.let { addAll(listOf("--no-js-runtimes", "--js-runtimes", it)) }
            if (settings().cookies && cookiesFile.exists()) addAll(listOf("--cookies", cookiesFile.path))
        }
        val r = p.run(base + args, t.env, keepOutput, onError, onLine)
        if (r.code != 0) throw explain(r.err)
        return r.out
    }

    private suspend fun ffmpeg(args: List<String>, duration: Double, onProgress: (Float) -> Unit) {
        val t = tools()
        val r = p.run(listOf(t.ffmpeg) + args, t.env, keepOutput = false) { line ->
            if (line.startsWith("out_time_us=")) line.substringAfter('=').toDoubleOrNull()?.let { if (duration > 0) onProgress((it / 1e6 / duration).toFloat().coerceIn(0f, 1f)) }
        }
        if (r.code != 0) throw EngineException("This file could not be converted. It may be damaged or use an unsupported format.", r.err.takeLast(3000))
    }

    suspend fun version(): String = ytDlp(listOf("--version")).trim()

    sealed interface Loaded { class Video(val info: VideoInfo) : Loaded; class Listing(val info: ListInfo) : Loaded }

    suspend fun load(url: String, wholeList: Boolean): Loaded {
        val out = ytDlp(listOf("-J", "--flat-playlist", "-I", "1:$LIST_LIMIT", "--extractor-args", "youtube:skip=hls", if (wholeList) "--yes-playlist" else "--no-playlist", "--", url))
        return withContext(Dispatchers.Default) {
            val o = try { Json.parseToJsonElement(out).jsonObject } catch (e: Exception) { throw EngineException("YouTube sent back something unexpected. Try again.", out.take(500)) }
            if (o.str("_type") == "playlist") Loaded.Listing(InfoParser.list(o, LIST_LIMIT)) else {
                val info = InfoParser.video(o)
                withContext(Dispatchers.IO) { infoFile(info.id).apply { parentFile!!.mkdirs() }.writeText(out) }
                Loaded.Video(info)
            }
        }
    }

    /** Raw info kept from [load]. Handing it to yt-dlp skips asking YouTube again, which takes 10 to 20 seconds on a phone. */
    private fun infoFile(id: String) = File(p.workDir, "info/$id.json")

    /** YouTube's media links last about six hours. If one has expired anyway, yt-dlp falls back to the page itself. */
    private fun source(url: String): List<String> {
        val f = videoId(url)?.let(::infoFile)?.takeIf { it.exists() && System.currentTimeMillis() - it.lastModified() < 4 * 3_600_000 }
        return if (f != null) listOf("--load-info-json", f.path) else listOf("--", url)
    }

    /** Title and picture for the loading screen, from YouTube's fast public endpoint. */
    suspend fun preview(url: String): ListItem? {
        val id = videoId(url) ?: return null
        val watch = "https://www.youtube.com/watch?v=$id"
        val o = try { Json.parseToJsonElement(get("https://www.youtube.com/oembed?format=json&url=$watch")).jsonObject } catch (e: CancellationException) { throw e } catch (e: Exception) { return null }
        return ListItem(id, watch, o.str("title") ?: return null, o.str("author_name") ?: "", thumb = "https://i.ytimg.com/vi/$id/mqdefault.jpg")
    }

    /** Titles for a pasted batch. oEmbed answers in milliseconds, so 50 links do not need 50 yt-dlp runs. */
    suspend fun batch(urls: List<String>): ListInfo = coroutineScope {
        val gate = kotlinx.coroutines.sync.Semaphore(6)
        val results = urls.map { u ->
            async {
                gate.acquire()
                try {
                    if (isListUrl(u)) return@async runCatching { (load(u, true) as? Loaded.Listing)?.info?.items }.onFailure { if (it is CancellationException) throw it }.getOrNull() to u
                    val id = videoId(u) ?: return@async listOf(ListItem(u, u, u)) to u
                    val watch = "https://www.youtube.com/watch?v=$id"
                    listOf(preview(watch) ?: ListItem(id, watch, watch, thumb = "https://i.ytimg.com/vi/$id/mqdefault.jpg")) to u
                } finally { gate.release() }
            }
        }.awaitAll()
        ListInfo("Pasted links", "", results.flatMap { it.first.orEmpty() }.distinctBy { it.id }, failed = results.filter { it.first == null }.map { it.second })
    }

    suspend fun comments(url: String): List<Comment> {
        val out = ytDlp(listOf("-J", "--no-playlist", "--write-comments", "--extractor-args", "youtube:comment_sort=top;max_comments=60,60,0,0", "--", url))
        return withContext(Dispatchers.Default) { InfoParser.comments(Json.parseToJsonElement(out).jsonObject) }
    }

    suspend fun cues(videoUrl: String, track: CaptionTrack): List<Cue> {
        val direct = track.url?.let { u -> runCatching { Captions.parse(get(u)) }.onFailure { if (it is CancellationException) throw it }.getOrNull() }
        if (!direct.isNullOrEmpty()) return direct
        // YouTube sometimes refuses the direct link; yt-dlp knows how to ask again.
        val dir = File(p.workDir, "captions-${System.nanoTime()}").apply { mkdirs() }
        try {
            ytDlp(listOf("--skip-download", "--no-playlist", if (track.kind == CaptionKind.MANUAL) "--write-subs" else "--write-auto-subs", "--sub-langs", track.code, "--sub-format", "json3", "-P", dir.path, "-o", "c.%(ext)s", "--", videoUrl))
            val f = dir.listFiles()?.firstOrNull { it.extension == "json3" } ?: throw EngineException("YouTube did not return captions for this language. Try again in a minute.")
            return withContext(Dispatchers.IO) { Captions.parse(f.readText()) }
        } finally { dir.deleteRecursively() }
    }

    suspend fun probe(file: File): MediaProbe {
        val t = tools()
        val r = p.run(listOf(t.ffprobe, "-v", "error", "-print_format", "json", "-show_format", "-show_streams", file.path), t.env)
        val o = runCatching { Json.parseToJsonElement(r.out).jsonObject }.getOrNull()
        val streams = o?.arr("streams").orEmpty().map { it.jsonObject }
        val v = streams.firstOrNull { it.str("codec_type") == "video" && it.obj("disposition")?.num("attached_pic") != 1.0 }
        val a = streams.any { it.str("codec_type") == "audio" }
        if (v == null && !a) throw EngineException("That file has no video or audio in it.", r.err)
        return MediaProbe(o?.obj("format")?.num("duration") ?: 0.0, v?.num("width")?.toInt() ?: 0, v?.num("height")?.toInt() ?: 0, v != null, a, file.length())
    }

    /** Runs one job in its own folder and returns the finished files. The folder is kept on failure so a retry can resume. */
    suspend fun execute(job: Job, onUpdate: (Update) -> Unit): List<File> {
        val s = job.spec
        val dir = File(p.workDir, "job-${job.id}").apply { mkdirs() }
        return when (s.kind) {
            JobKind.TRANSCRIPT -> {
                onUpdate(Update(0.1f, "Reading captions"))
                val info = (load(s.url, false) as? Loaded.Video)?.info ?: throw EngineException("This link is not a single video.")
                val track = Captions.pick(info.captions.filter { it.kind != CaptionKind.TRANSLATED }) ?: throw EngineException("This video has no captions, so there is no transcript to save.")
                onUpdate(Update(0.7f, "Saving"))
                listOf(File(dir, safeName(info.title) + ".txt").apply { writeText(info.title + "\n" + info.url + "\n\n" + Captions.txt(cues(info.url, track), times = false)) })
            }
            JobKind.THUMBNAIL -> {
                onUpdate(Update(0.2f, "Downloading"))
                val id = videoId(s.url) ?: throw EngineException("This link is not a YouTube video.")
                val bytes = listOf("maxresdefault", "sddefault", "hqdefault").firstNotNullOfOrNull { n -> runCatching { bytes("https://i.ytimg.com/vi/$id/$n.jpg") }.getOrNull() }
                    ?: throw EngineException("No thumbnail was found for this video.")
                listOf(File(dir, safeName(s.title) + ".jpg").apply { writeBytes(bytes) })
            }
            JobKind.LOCAL -> {
                val input = File(s.input!!)
                if (!input.exists()) throw EngineException("The original file is no longer available. Pick it again.")
                val out = File(dir, safeName(s.title) + "." + s.target)
                val length = (s.end ?: s.duration) - (s.start ?: 0.0)
                ffmpeg(Args.local(s, out.path, probe(input).hasAudio), length) { onUpdate(Update(it, "Converting")) }
                listOf(out)
            }
            else -> download(s, dir, onUpdate)
        }
    }

    private suspend fun download(s: JobSpec, dir: File, onUpdate: (Update) -> Unit): List<File> {
        val twoStreams = s.kind == JobKind.VIDEO
        var stream = 0
        var progress = 0f
        var stage = "Starting"
        onUpdate(Update(0f, stage))
        ytDlp(listOf("--no-playlist", "-P", dir.path) + Args.download(s) + source(s.url), keepOutput = false, onError = { line ->
            // Clips are cut by ffmpeg while they download, and it reports its position on stderr.
            if (s.kind == JobKind.CLIP) Regex("time=(\\d+):(\\d+):([\\d.]+)").find(line)?.destructured?.let { (h, m, sec) ->
                val at = h.toInt() * 3600 + m.toInt() * 60 + sec.toDouble()
                progress = maxOf(progress, (at / ((s.end ?: 0.0) - (s.start ?: 0.0)).coerceAtLeast(0.1)).toFloat().coerceIn(0f, 1f) * 0.9f)
                onUpdate(Update(progress, "Cutting clip"))
            }
        }) { line ->
            when {
                line.startsWith(Args.PROGRESS) -> {
                    val f = line.split('|')
                    val done = f.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    val total = f.getOrNull(2)?.toDoubleOrNull() ?: f.getOrNull(3)?.toDoubleOrNull()
                    val part = if (total != null && total > 0) (done / total).toFloat().coerceIn(0f, 1f) else 0f
                    // Video and audio arrive as separate downloads; video is nearly all of the bytes.
                    val now = if (!twoStreams) part * 0.9f else if (stream <= 1) part * 0.8f else 0.8f + part * 0.12f
                    progress = maxOf(progress, now)
                    stage = if (twoStreams && stream > 1) "Downloading audio" else "Downloading"
                    onUpdate(Update(progress, stage, f.getOrNull(4)?.toDoubleOrNull()?.let { bytesText(it.toLong()) + "/s" } ?: ""))
                }
                line.startsWith("[download] Destination:") -> { if (!line.endsWith(".vtt") && !line.endsWith(".srt")) stream++; if (s.kind == JobKind.CLIP) onUpdate(Update(progress, "Cutting clip")) }
                line.startsWith("[Merger]") -> { progress = 0.93f; onUpdate(Update(progress, "Joining video and audio")) }
                line.startsWith("[ExtractAudio]") -> { progress = 0.92f; onUpdate(Update(progress, "Converting audio")) }
                line.startsWith("[SponsorBlock]") || line.startsWith("[ModifyChapters]") -> { progress = maxOf(progress, 0.94f); onUpdate(Update(progress, "Removing sponsors")) }
                line.startsWith("[SplitChapters]") -> { progress = 0.96f; onUpdate(Update(progress, "Splitting chapters")) }
                line.startsWith("[Metadata]") || line.startsWith("[EmbedThumbnail]") -> { progress = 0.97f; onUpdate(Update(progress, "Adding details")) }
            }
        }
        val split = File(dir, "chapters").listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()
        val junk = setOf("part", "ytdl", "temp", "jpg", "webp", "png", "vtt", "srt", "json3")
        val files = split.ifEmpty { dir.listFiles()?.filter { it.isFile && it.extension.lowercase() !in junk && ".temp." !in it.name }.orEmpty() }
        if (files.isEmpty()) throw EngineException("The download finished but produced no file. Update the engine in Settings and try again.")
        if (s.kind != JobKind.CLIP || s.clipFormat == ClipFormat.MP4 || s.clipFormat == ClipFormat.MP3) return files
        val length = (s.end ?: 0.0) - (s.start ?: 0.0)
        val src = files.first()
        val gif = s.clipFormat == ClipFormat.GIF
        val out = File(File(dir, "out").apply { mkdirs() }, src.nameWithoutExtension + if (gif) ".gif" else if (p.desktop) ".m4r" else ".mp3")
        ffmpeg(if (gif) Args.gif(src.path, out.path) else Args.ringtone(src.path, out.path, length), length) { onUpdate(Update(0.9f + it * 0.1f, if (gif) "Making GIF" else "Making ringtone")) }
        return listOf(out)
    }

    fun clean(jobId: String) { File(p.workDir, "job-$jobId").deleteRecursively() }

    private suspend fun latest(): String {
        val release = Json.parseToJsonElement(get("https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest")).jsonObject
        return release.str("tag_name") ?: throw EngineException("Could not read the latest engine version.")
    }

    /** Downloads one yt-dlp release, checks its published SHA-256, and installs it. */
    private suspend fun fetch(tag: String) {
        val base = "https://github.com/yt-dlp/yt-dlp/releases/download/$tag"
        val expected = get("$base/SHA2-256SUMS").lines().map { it.trim().split(Regex("\\s+")) }.firstOrNull { it.getOrNull(1) == p.engineAsset }?.first()
            ?: throw EngineException("The engine update has no checksum, so it was not installed.")
        val data = bytes("$base/${p.engineAsset}")
        val actual = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        if (actual != expected) throw EngineException("The engine update did not match its checksum, so it was not installed.")
        withContext(Dispatchers.IO) {
            val f = File(p.workDir.apply { mkdirs() }, "engine-update")
            f.writeBytes(data)
            p.installEngine(f, tag)
            f.delete()
        }
    }

    /** Returns the new version, or null when already current. */
    suspend fun updateEngine(): String? {
        val tag = latest()
        if (runCatching { version() }.getOrNull() == tag) return null
        lock.withLock { fetch(tag); tools = null }
        return tag
    }

    suspend fun bytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()).execute().use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            (it.body ?: throw IOException("Empty response")).bytes()
        }
    }

    private suspend fun get(url: String) = String(bytes(url))

    companion object {
        /** Turns yt-dlp's stderr into one sentence that says what to do next. */
        fun explain(err: String): EngineException {
            val line = err.lines().lastOrNull { it.startsWith("ERROR:") } ?: err.lines().lastOrNull { it.isNotBlank() } ?: ""
            fun has(vararg s: String) = s.any { it.lowercase() in err.lowercase().replace('’', '\'') }
            val msg = when {
                has("not a bot") -> "YouTube is asking for a sign-in check. Add your cookies in Settings, or try again on a different network."
                has("confirm your age", "age-restricted") -> "This video is age-restricted. Add your YouTube cookies in Settings to open it."
                has("private video") -> "This video is private."
                has("members-only", "join this channel") -> "This video is for channel members only."
                has("available in your country", "blocked it in your country") -> "This video is blocked in your country."
                has("live event will begin", "premieres in") -> "This video has not started yet."
                has("requested format is not available") -> "That quality is not available for this video. Pick another one."
                has("copyright", "has been removed", "video unavailable", "video is unavailable", "this video is not available", "account associated with this video has been terminated") -> "This video is unavailable. It may have been removed."
                has("no space left") -> "There is not enough free storage to finish this."
                has("name resolution", "failed to resolve", "network is unreachable", "no address associated", "timed out", "connection reset", "connection refused") -> "No connection to YouTube. Check your internet and try again."
                has("http error 403", "http error 429") -> "YouTube refused the download. Update the engine in Settings, then try again."
                has("unsupported url", "is not a valid url", "incomplete youtube id", "truncated") -> "That link is not a YouTube video, playlist or channel."
                else -> "Something went wrong: " + line.removePrefix("ERROR:").trim().replace(Regex("^\\[[^]]+] ?[\\w-]*:? ?"), "").take(180)
            }
            return EngineException(msg, err.takeLast(3000))
        }
    }
}
