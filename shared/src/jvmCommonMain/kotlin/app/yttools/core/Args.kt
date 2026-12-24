package app.yttools.core

/** Builds yt-dlp and ffmpeg command lines, without the source link. Pure functions, covered by CoreTest. */
object Args {
    const val PROGRESS = "@@P"

    fun download(s: JobSpec): List<String> = buildList {
        val audio = s.kind == JobKind.AUDIO || s.kind == JobKind.CLIP && s.clipFormat in listOf(ClipFormat.MP3, ClipFormat.RINGTONE)
        addAll(listOf("--newline", "--progress", "--no-mtime", "--windows-filenames"))
        addAll(listOf("--progress-template", "download:$PROGRESS|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s"))
        if (audio) {
            val fmt = if (s.kind == JobKind.CLIP) "mp3" else s.audioFormat
            addAll(listOf("-f", "ba/b"))
            // "lang" first keeps the original audio ahead of YouTube's auto-dubbed tracks.
            if (fmt == "m4a") addAll(listOf("-S", "lang,acodec:aac"))
            addAll(listOf("-x", "--audio-format", fmt))
            if (fmt == "mp3") addAll(listOf("--audio-quality", s.audioQuality))
        } else {
            val res = if (s.kind == JobKind.CLIP && s.clipFormat == ClipFormat.GIF) 480 else s.res
            val r = res?.let { "res:$it" } ?: "res"
            when (s.container) {
                "webm" -> addAll(listOf("-f", "bv*[ext=webm]+ba[ext=webm]/bv*+ba/b", "-S", "lang,$r,fps", "--merge-output-format", "webm/mkv"))
                "mkv" -> addAll(listOf("-f", "bv*+ba/b", "-S", "lang,$r,fps", "--merge-output-format", "mkv", "--remux-video", "mkv"))
                else -> addAll(listOf("-f", "bv*+ba/b", "-S", "lang,$r,fps,vcodec:h264,acodec:aac", "--merge-output-format", "mp4", "--remux-video", "mp4"))
            }
            if (s.subLang != null) addAll(listOf("--write-subs", "--write-auto-subs", "--sub-langs", s.subLang, "--embed-subs"))
        }
        if (s.kind == JobKind.CLIP) {
            addAll(listOf("--download-sections", "*${s.start ?: 0.0}-${s.end ?: 0.0}", "--force-keyframes-at-cuts"))
            // x264's defaults hold dozens of frames in memory, and at 4K that is enough for Android to kill the app.
            if (!audio) addAll(listOf("--downloader-args", "ffmpeg_o:-preset veryfast -crf 21 -x264-params rc-lookahead=10:threads=4:sync-lookahead=0"))
            addAll(listOf("-o", "%(title).90B ${span(s)}.%(ext)s"))
        } else {
            if (s.embedInfo) {
                addAll(listOf("--embed-metadata", "--embed-chapters"))
                if (audio && s.audioFormat != "wav" || !audio && s.container != "webm") addAll(listOf("--embed-thumbnail", "--convert-thumbnails", "jpg"))
                // Album art is square, so crop the 16:9 thumbnail to its middle.
                if (audio) addAll(listOf("--ppa", "ThumbnailsConvertor+ffmpeg_o:-c:v mjpeg -qmin 1 -qscale:v 1 -vf crop=\"'min(iw,ih)':'min(iw,ih)'\""))
            }
            if (s.skipSponsors) addAll(listOf("--sponsorblock-remove", "sponsor,selfpromo"))
            if (s.splitChapters) addAll(listOf("--split-chapters", "-o", "chapter:chapters/%(section_number)02d %(section_title).90B.%(ext)s"))
            addAll(listOf("-o", "%(title).150B.%(ext)s"))
        }
    }

    private fun span(s: JobSpec) = "(${clock(s.start ?: 0.0)}-${clock(s.end ?: 0.0)})".replace(':', '.')

    private val ffBase = listOf("-hide_banner", "-nostdin", "-y", "-progress", "pipe:1", "-nostats")
    private fun gifFilter(width: Int) = "fps=12,scale='min($width,iw)':-2:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=4"

    fun gif(input: String, output: String, width: Int = 480) = ffBase + listOf("-i", input, "-filter_complex", gifFilter(width), "-loop", "0", output)

    fun ringtone(input: String, output: String, length: Double) = ffBase + listOf(
        "-i", input, "-vn", "-af", "afade=t=in:d=0.3,afade=t=out:st=${(length - 1.2).coerceAtLeast(0.0)}:d=1.2",
    ) + (if (output.endsWith(".m4r")) listOf("-c:a", "aac", "-b:a", "192k", "-f", "ipod") else listOf("-c:a", "libmp3lame", "-b:a", "256k")) + output

    fun local(s: JobSpec, output: String, hasAudio: Boolean): List<String> = buildList {
        addAll(ffBase)
        s.start?.let { addAll(listOf("-ss", "$it")) }
        addAll(listOf("-i", s.input!!))
        s.end?.let { addAll(listOf("-t", "${it - (s.start ?: 0.0)}")) }
        // Caps the short side without upscaling, and keeps both sides even as H.264 requires.
        val scale = s.res?.let { "scale='if(gt(iw,ih),-2,min($it,trunc(iw/2)*2))':'if(gt(iw,ih),min($it,trunc(ih/2)*2),-2)'" } ?: "scale=trunc(iw/2)*2:trunc(ih/2)*2"
        when (s.target) {
            "mp4", "mkv" -> {
                addAll(listOf("-map", "0:v:0", "-map", "0:a:0?", "-c:v", "libx264", "-preset", "veryfast", "-x264-params", "rc-lookahead=10:sync-lookahead=0", "-crf", "${s.crf}", "-pix_fmt", "yuv420p", "-vf", scale))
                if (hasAudio) addAll(listOf("-c:a", "aac", "-b:a", "160k"))
                if (s.target == "mp4") addAll(listOf("-movflags", "+faststart"))
            }
            "webm" -> addAll(listOf("-map", "0:v:0", "-map", "0:a:0?", "-c:v", "libvpx-vp9", "-crf", "${s.crf + 8}", "-b:v", "0", "-row-mt", "1", "-deadline", "realtime", "-cpu-used", "6", "-vf", scale, "-c:a", "libopus", "-b:a", "128k"))
            "gif" -> addAll(listOf("-filter_complex", gifFilter(s.res ?: 480), "-loop", "0"))
            "mp3" -> addAll(listOf("-vn", "-c:a", "libmp3lame", "-b:a", s.audioQuality.lowercase()))
            "m4a" -> addAll(listOf("-vn", "-c:a", "aac", "-b:a", "256k"))
            "opus" -> addAll(listOf("-vn", "-c:a", "libopus", "-b:a", "160k"))
            "flac" -> addAll(listOf("-vn", "-c:a", "flac"))
            else -> addAll(listOf("-vn", "-c:a", "pcm_s16le"))
        }
        add(output)
    }
}
