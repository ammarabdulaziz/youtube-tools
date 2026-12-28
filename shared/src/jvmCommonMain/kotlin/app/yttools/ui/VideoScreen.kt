package app.yttools.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.yttools.core.*

@Composable
fun VideoScreen(m: AppModel, v: VideoInfo) {
    if (m.tool == Tool.TRANSCRIPT) return TranscriptTool(m, v)
    when (m.tool) {
        Tool.VIDEO -> VideoTool(m, v); Tool.AUDIO -> AudioTool(m, v); Tool.CLIP -> ClipTool(m, v); Tool.THUMBNAIL -> ThumbnailTool(m, v); else -> InfoTool(m, v)
    }
}

@Composable
private fun Head(m: AppModel, v: VideoInfo, compact: Boolean = false) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    val meta = listOfNotNull(v.channel.ifEmpty { null }, v.views?.let { countText(it) + " views" }, dateText(v.uploadDate)).joinToString("  ·  ")
    if (compact || LocalWide.current) Row(verticalAlignment = Alignment.CenterVertically) {
        Thumbnail(v.thumb, Modifier.width(if (compact) 112.dp else 260.dp), v.duration)
        Spacer(Modifier.width(16.dp))
        Column { Text(v.title, style = if (compact) LocalType.current.heading else LocalType.current.title, maxLines = 3, overflow = TextOverflow.Ellipsis); Text(meta, style = LocalType.current.small, color = Tone.soft, modifier = Modifier.padding(top = 4.dp)) }
    } else {
        Thumbnail(v.thumb, Modifier.fillMaxWidth(), v.duration, Round)
        Column { Text(v.title, style = LocalType.current.title, maxLines = 3, overflow = TextOverflow.Ellipsis); Text(meta, color = Tone.soft, modifier = Modifier.padding(top = 4.dp)) }
    }
    if (playlistIdIn(m.source) != null) Btn("Open the whole playlist", { m.open("https://www.youtube.com/playlist?list=" + playlistIdIn(m.source)!!, true) }, icon = Icons.ListVideo, look = Look.LIGHT)
    if (v.live) Panel(color = Tone.washSoft) { Text("This is a live or upcoming stream. Downloads work once it has ended.") }
    Choices(Tool.entries.toList(), m.tool, { it.label }) { m.tool = it }
}

private fun VideoInfo.spec(kind: JobKind, s: Settings) = JobSpec(kind, url, title, thumb, embedInfo = s.embedInfo, skipSponsors = s.skipSponsors, duration = duration)
private fun size(b: Long?) = b?.let { "~" + bytesText(it) }

@Composable
private fun VideoTool(m: AppModel, v: VideoInfo) {
    val s = m.settings
    var q by remember(v.id) { mutableStateOf(v.qualities.firstOrNull { it.res <= s.res } ?: v.qualities.lastOrNull()) }
    var chosen by remember(v.id) { mutableStateOf(false) }
    var container by remember(v.id) { mutableStateOf(s.container) }
    var subs by remember(v.id) { mutableStateOf(false) }
    var split by remember(v.id) { mutableStateOf(false) }
    val track = remember(v.id) { Captions.pick(v.captions.filter { it.kind != CaptionKind.TRANSLATED }) }
    Frame(m, back = true, action = {
        Btn(listOfNotNull("Download", q?.label, size(q?.bytes)).joinToString("  "), {
            // Remember a quality only when it was chosen by hand, so one 240p video does not lower the default.
            m.change { copy(res = if (chosen) q?.res ?: res else res, container = container) }
            m.enqueue(v.spec(JobKind.VIDEO, s).copy(res = q?.res, container = container, subLang = track?.code?.takeIf { subs }, splitChapters = split))
        }, Modifier.weight(1f), Icons.Download, enabled = !v.live)
    }) {
        Head(m, v)
        Panel {
            Group("Quality") { Choices(v.qualities, q, { it?.label ?: "" }, { x -> listOfNotNull(x?.name?.ifEmpty { null }, "HDR".takeIf { x?.hdr == true }).joinToString(" ").ifEmpty { null } }) { q = it; chosen = true } }
            Spacer(Modifier.height(20.dp))
            Group("File type") {
                Choices(listOf("mp4", "mkv", "webm"), container, { it.uppercase() }) { container = it }
                Text(when (container) { "mp4" -> "Plays on phones, TVs and editors."; "mkv" -> "Keeps the best streams exactly as YouTube has them."; else -> "Smaller files for the web." }, style = LocalType.current.small, color = Tone.soft)
            }
        }
        Panel {
            Toggle("Add subtitles", track?.let { "${it.name}, inside the file" } ?: "This video has no captions", subs) { if (track != null) subs = it else m.say("This video has no captions.") }
            if (v.chapters.size > 1) Toggle("Split by chapter", "Saves ${v.chapters.size} separate files", split) { split = it }
            Toggle("Remove sponsor segments", "Uses timings from SponsorBlock", s.skipSponsors) { x -> m.change { copy(skipSponsors = x) } }
        }
    }
}

@Composable
private fun AudioTool(m: AppModel, v: VideoInfo) {
    val s = m.settings
    var fmt by remember(v.id) { mutableStateOf(s.audioFormat) }
    var rate by remember(v.id) { mutableStateOf(s.audioQuality) }
    var split by remember(v.id) { mutableStateOf(false) }
    val est = when (fmt) { "mp3" -> (v.duration * rate.removeSuffix("K").toInt() * 125).toLong(); "wav" -> (v.duration * 192_000).toLong(); "flac" -> null; else -> v.audioBytes }
    Frame(m, back = true, action = {
        Btn(listOfNotNull("Download", fmt.uppercase(), size(est)).joinToString("  "), {
            m.change { copy(audioFormat = fmt, audioQuality = rate) }
            m.enqueue(v.spec(JobKind.AUDIO, s).copy(audioFormat = fmt, audioQuality = rate, splitChapters = split))
        }, Modifier.weight(1f), Icons.Download, enabled = !v.live)
    }) {
        Head(m, v)
        Panel {
            Group("Format") {
                Choices(listOf("mp3", "m4a", "opus", "flac", "wav"), fmt, { it.uppercase() }) { fmt = it }
                Text(when (fmt) { "mp3" -> "Plays everywhere."; "m4a" -> "YouTube's own audio, not re-encoded. Best match for iPhone and Mac."; "opus" -> "YouTube's best audio, not re-encoded."; else -> "Large file for editing. It cannot sound better than YouTube's original." }, style = LocalType.current.small, color = Tone.soft)
            }
            if (fmt == "mp3") { Spacer(Modifier.height(20.dp)); Group("Bitrate") { Choices(listOf("320K", "256K", "192K", "128K"), rate, { it.removeSuffix("K") + " kbps" }) { rate = it } } }
        }
        Panel {
            Toggle("Add title, artist and cover", "Shows properly in music apps", s.embedInfo) { x -> m.change { copy(embedInfo = x) } }
            if (v.chapters.size > 1) Toggle("Split by chapter", "Saves ${v.chapters.size} separate tracks", split) { split = it }
            Toggle("Remove sponsor segments", "Uses timings from SponsorBlock", s.skipSponsors) { x -> m.change { copy(skipSponsors = x) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RangePicker(duration: Double, start: Double, end: Double, onChange: (Double, Double) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val tone = Tone
    val whole = duration.toFloat().coerceAtLeast(1f)
    Stopwatch(start.toFloat() / whole, end.toFloat() / whole, if (LocalWide.current) 124.dp else 132.dp, Modifier.align(Alignment.CenterHorizontally))
    // The track and knobs are drawn here. The clear slider on top of them handles touch, keys and screen readers.
    Box(Modifier.drawBehind { rangeTrack(tone, start.toFloat() / whole, end.toFloat() / whole) }) {
        val clear = Color.Transparent
        RangeSlider(
            start.toFloat()..end.toFloat(), { r -> if (r.endInclusive - r.start >= 0.5f) onChange(r.start.toDouble(), r.endInclusive.toDouble()) }, valueRange = 0f..whole,
            colors = SliderDefaults.colors(clear, clear, clear, clear, clear),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TimeField("Start", start, Modifier.weight(1f)) { onChange(it.coerceIn(0.0, end - 0.5), end) }
        TimeField("End", end, Modifier.weight(1f)) { onChange(start, it.coerceIn(start + 0.5, duration)) }
    }
}

private fun DrawScope.rangeTrack(tone: Palette, from: Float, to: Float) {
    // Material keeps its two-point-wide knobs inside the track, so positions start and end one point in.
    val inset = 2.dp.toPx(); val span = size.width - inset * 2; val a = inset + span * from; val b = inset + span * to
    val h = 14.dp.toPx(); val y = center.y - h / 2; val r = CornerRadius(h / 2); val hair = 1.1.dp.toPx()
    drawRoundRect(tone.raised, Offset(0f, y), Size(size.width, h), r); drawRoundRect(tone.hair, Offset(0f, y), Size(size.width, h), r, style = Stroke(hair))
    drawRoundRect(tone.accent, Offset(a, y), Size(b - a, h), r); drawRoundRect(grain, Offset(a, y), Size(b - a, h), r)
    val knob = 12.dp.toPx()
    for (x in listOf(a, b)) { val c = Offset(x.coerceIn(knob, size.width - knob), center.y); drawCircle(Color.White, knob, c); drawCircle(if (tone.dark) Light.ink else tone.line, knob, c, style = Stroke(hair)); drawCircle(tone.accent, knob * 0.3f, c) }
}

@Composable
private fun TimeField(label: String, value: Double, modifier: Modifier, onSet: (Double) -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    var text by remember { mutableStateOf(clock(value)) }
    // Rewrite the text when the slider moves, but never while the typed value already means the same time.
    LaunchedEffect(value) { if (parseClock(text)?.toLong() != value.toLong()) text = clock(value) }
    Text(label, style = LocalType.current.small, color = Tone.soft)
    Field(text, { t -> text = t; parseClock(t)?.let(onSet) }, "$label time", Modifier.fillMaxWidth(), bg = Tone.raised, keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Choice("−1s", false, { onSet(value - 1) }, Modifier.weight(1f)); Choice("+1s", false, { onSet(value + 1) }, Modifier.weight(1f)) }
}

@Composable
private fun ClipTool(m: AppModel, v: VideoInfo) {
    var start by remember(v.id) { mutableStateOf(0.0) }
    var end by remember(v.id) { mutableStateOf(minOf(v.duration, 30.0)) }
    var fmt by remember(v.id) { mutableStateOf(ClipFormat.MP4) }
    var res by remember(v.id) { mutableStateOf(v.qualities.firstOrNull { it.res <= 1080 }?.res) }
    val len = end - start
    val limit = when (fmt) { ClipFormat.GIF -> 30.0; ClipFormat.RINGTONE -> 40.0; else -> Double.MAX_VALUE }
    Frame(m, back = true, action = {
        Btn("Save ${fmt.label.lowercase().replace("mp3", "MP3").replace("gif", "GIF")}, ${clock(len)} long", { m.enqueue(v.spec(JobKind.CLIP, m.settings).copy(start = start, end = end, clipFormat = fmt, res = res)) }, Modifier.weight(1f), Icons.Scissors, enabled = !v.live && len in 0.5..limit)
    }) {
        Head(m, v, compact = true)
        Panel {
            RangePicker(v.duration, start, end) { a, b -> start = a; end = b }
            if (len > limit) Text("${fmt.label}s can be up to ${limit.toInt()} seconds. This one is ${clock(len)}.", Modifier.padding(top = 12.dp), color = Tone.bad, style = LocalType.current.small)
        }
        Panel {
            Group("Save as") { Choices(ClipFormat.entries.toList(), fmt, { it.label }) { fmt = it; if (it == ClipFormat.GIF && end - start > 30) end = start + 10; if (it == ClipFormat.RINGTONE && end - start > 40) end = start + 30 } }
            if (fmt == ClipFormat.MP4) { Spacer(Modifier.height(20.dp)); Group("Quality") { Choices(v.qualities.filter { it.res <= 2160 }.map { it.res }, res, { "${it}p" }) { res = it } } }
            if (fmt == ClipFormat.RINGTONE) Text("Fades in and out.", Modifier.padding(top = 10.dp), style = LocalType.current.small, color = Tone.soft)
        }
        if (v.chapters.isNotEmpty()) Panel {
            Group("Use a chapter") {
                Column { v.chapters.forEach { c -> TimeRow(c.start, c.title, Modifier.clickable(role = Role.Button) { start = c.start; end = minOf(c.end, v.duration) }) } }
            }
        }
    }
}

@Composable
private fun TimeRow(t: Double, text: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().padding(vertical = 10.dp)) {
    Text(clock(t), Modifier.width(64.dp), color = Tone.accentText, style = LocalType.current.label); Text(text, Modifier.weight(1f))
}

@Composable
private fun ThumbnailTool(m: AppModel, v: VideoInfo) = Frame(m, back = true) {
    Head(m, v, compact = true)
    v.thumbnails.firstOrNull()?.let { t ->
        Panel(padding = 10.dp) {
            Thumbnail(t.url, Modifier.fillMaxWidth()); Spacer(Modifier.height(10.dp))
            Btn("Save full size  ${t.width} × ${t.height}", { m.saveImage(safeName(v.title), t.url) }, Modifier.fillMaxWidth(), Icons.Download)
        }
    }
    val rest = v.thumbnails.drop(1).filter { it.width >= 120 }
    if (rest.isNotEmpty()) Panel {
        Group("Other sizes") {
            Column { rest.forEach { t -> Row(Modifier.fillMaxWidth().clip(Inner).clickable(role = Role.Button) { m.saveImage(safeName(v.title) + " ${t.width}x${t.height}", t.url) }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) { Text("${t.width} × ${t.height}", Modifier.weight(1f)); Icon(Icons.Download, "Save", Modifier.size(19.dp)) } } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoTool(m: AppModel, v: VideoInfo) {
    var comments by remember(v.id) { mutableStateOf<List<Comment>?>(null) }
    var busy by remember(v.id) { mutableStateOf(false) }
    var ask by remember(v.id) { mutableStateOf(0) }
    LaunchedEffect(ask) {
        if (ask > 0) { busy = true; try { comments = m.engine.comments(v.url) } catch (e: EngineException) { m.say(e.message!!) } finally { busy = false } }
    }
    Frame(m, back = true) {
        Head(m, v, compact = true)
        Panel {
            val stats = listOfNotNull(v.views?.let { "Views" to countText(it) }, v.likes?.let { "Likes" to countText(it) }, v.commentCount?.let { "Comments" to countText(it) }, v.subscribers?.let { "Subscribers" to countText(it) })
            stats.chunked(2).forEachIndexed { i, row -> if (i > 0) Spacer(Modifier.height(16.dp)); Row { row.forEach { (k, n) -> Column(Modifier.weight(1f)) { Text(n, style = LocalType.current.title); Text(k, style = LocalType.current.small, color = Tone.soft) } } } }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("JSON", { m.saveText(safeName(v.title) + ".json", v.toJson()) }, Modifier.weight(1f), Icons.FileDown, Look.SUNKEN)
                Btn("CSV", {
                    m.saveText(safeName(v.title) + ".csv", csv(listOf(listOf("Title", "Channel", "URL", "Uploaded", "Seconds", "Views", "Likes", "Comments", "Subscribers", "Tags", "Description"), listOf(v.title, v.channel, v.url, dateText(v.uploadDate), v.duration.toLong(), v.views, v.likes, v.commentCount, v.subscribers, v.tags.joinToString("; "), v.description))))
                }, Modifier.weight(1f), Icons.FileDown, Look.SUNKEN)
            }
        }
        if (v.tags.isNotEmpty()) Panel {
            CopyHead("Tags") { m.copy(v.tags.joinToString(", "), "Tags") }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { v.tags.forEach { Tag(it, Tone.sunken, Tone.ink) } }
        }
        if (v.chapters.isNotEmpty()) Panel {
            CopyHead("Chapters") { m.copy(v.chapters.joinToString("\n") { "${clock(it.start)} ${it.title}" }, "Chapters") }
            v.chapters.forEach { TimeRow(it.start, it.title) }
        }
        if (v.description.isNotBlank()) Panel {
            var open by remember { mutableStateOf(false) }
            CopyHead("Description") { m.copy(v.description, "Description") }
            SelectionContainer { Text(v.description, maxLines = if (open) Int.MAX_VALUE else 6, overflow = TextOverflow.Ellipsis) }
            if (v.description.length > 240) Text(if (open) "Show less" else "Show all", Modifier.clip(Pill).clickable(role = Role.Button) { open = !open }.padding(vertical = 12.dp), style = LocalType.current.label, color = Tone.accentText)
        }
        Panel {
            val c = comments
            if (c == null) { Text("Top comments", style = LocalType.current.heading); Spacer(Modifier.height(10.dp)); Btn("Load comments", { ask++ }, look = Look.SUNKEN, icon = Icons.MessageSquare, busy = busy) }
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (c.isEmpty()) "No comments, or they are turned off" else "Top ${c.size} comments", style = LocalType.current.heading, modifier = Modifier.weight(1f))
                    if (c.isNotEmpty()) IconBtn(Icons.FileDown, "Save comments as CSV", { m.saveText(safeName(v.title) + " comments.csv", csv(listOf(listOf("Author", "Comment", "Likes", "When")) + c.map { listOf(it.author, it.text, it.likes, it.time) })) })
                }
                c.forEachIndexed { i, x ->
                    if (i > 0) Rule()
                    Column(Modifier.padding(vertical = 12.dp)) {
                        Text(listOfNotNull(x.author, x.time.ifEmpty { null }, "Pinned".takeIf { x.pinned }).joinToString("  ·  "), style = LocalType.current.small, color = Tone.soft)
                        SelectionContainer { Text(x.text, Modifier.padding(vertical = 3.dp)) }
                        if (x.likes > 0) Text("${countText(x.likes)} likes", style = LocalType.current.small, color = Tone.soft)
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyHead(title: String, onCopy: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) { Text(title, style = LocalType.current.heading, modifier = Modifier.weight(1f)); IconBtn(Icons.Copy, "Copy ${title.lowercase()}", onCopy) }

@Composable
private fun TranscriptTool(m: AppModel, v: VideoInfo) {
    var track by remember(v.id) { mutableStateOf(Captions.pick(v.captions)) }
    var cues by remember(v.id) { mutableStateOf<List<Cue>?>(null) }
    var error by remember(v.id) { mutableStateOf<String?>(null) }
    var attempt by remember(v.id) { mutableStateOf(0) }
    var find by remember(v.id) { mutableStateOf("") }
    var times by remember { mutableStateOf(true) }
    var langs by remember { mutableStateOf(false) }
    LaunchedEffect(track, attempt) {
        cues = null; error = null
        track?.let { t -> try { cues = m.engine.cues(v.url, t) } catch (e: EngineException) { error = e.message } }
    }
    val paras = remember(cues) { cues?.let(Captions::paragraphs).orEmpty() }
    val shown = remember(cues, find) { if (find.isBlank()) paras else cues.orEmpty().filter { it.text.contains(find.trim(), true) } }
    val name = safeName(v.title) + (track?.code?.let { " ($it)" } ?: "")
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = edge, end = edge, top = topEdge, bottom = 24.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                    BackBar(m); Head(m, v, compact = true)
                    if (track == null) Panel { Empty(Icons.Captions, "No captions on this video", "The creator has not added any, and YouTube has not made automatic ones.") }
                    else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Btn(track!!.name + if (track!!.kind == CaptionKind.AUTO) " (auto)" else if (track!!.kind == CaptionKind.TRANSLATED) " (translated)" else "", { langs = !langs }, Modifier.weight(1f, fill = false), Icons.ChevronDown, Look.LIGHT)
                            Choice("Times", times, { times = !times }, Modifier.heightIn(min = 48.dp))
                        }
                        if (langs) LanguagePicker(v.captions, track) { track = it; langs = false }
                        Field(find, { find = it }, "Search the transcript", Modifier.fillMaxWidth(), Icons.Search, trailing = { if (find.isNotEmpty()) IconBtn(Icons.X, "Clear search", { find = "" }, bg = Color.Transparent) })
                        if (find.isNotBlank() && cues != null) Text("${shown.size} matches", style = LocalType.current.small, color = Tone.soft)
                    }
                    error?.let { Panel(color = Tone.badWash) { Text(it); Spacer(Modifier.height(12.dp)); Btn("Try again", { attempt++ }, look = Look.LIGHT) } }
                    if (track != null && cues == null && error == null) Row(verticalAlignment = Alignment.CenterVertically) { Spinner(); Spacer(Modifier.width(12.dp)); Text("Getting the transcript", color = Tone.soft) }
                }
            }
            items(shown) { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    if (times) Text(clock(c.start), Modifier.clip(Pill).clickable(role = Role.Button, onClickLabel = "Play from here") { m.p.openUrl("https://youtu.be/${v.id}?t=${c.start.toInt()}") }.width(62.dp), color = Tone.accentText, style = LocalType.current.label)
                    SelectionContainer(Modifier.weight(1f)) { Text(highlight(c.text, find.trim(), Tone.wash)) }
                }
            }
        }
        if (!cues.isNullOrEmpty()) ActionBar {
            val c = cues!!
            Btn("Copy", { m.copy(Captions.txt(c, times), "Transcript") }, Modifier.weight(1.7f), Icons.Copy)
            Btn("TXT", { m.saveText("$name.txt", Captions.txt(c, times)) }, Modifier.weight(1f), look = Look.LIGHT)
            Btn("SRT", { m.saveText("$name.srt", Captions.srt(c)) }, Modifier.weight(1f), look = Look.LIGHT)
            Btn("VTT", { m.saveText("$name.vtt", Captions.vtt(c)) }, Modifier.weight(1f), look = Look.LIGHT)
        }
    }
}

private fun highlight(text: String, q: String, mark: Color) = buildAnnotatedString {
    var i = 0
    while (q.isNotEmpty()) {
        val at = text.indexOf(q, i, true); if (at < 0) break
        append(text.substring(i, at)); withStyle(SpanStyle(background = mark)) { append(text.substring(at, at + q.length)) }; i = at + q.length
    }
    append(text.substring(i))
}

@Composable
private fun LanguagePicker(tracks: List<CaptionTrack>, current: CaptionTrack?, onPick: (CaptionTrack) -> Unit) = Panel {
    var q by remember { mutableStateOf("") }
    Field(q, { q = it }, "Find a language", Modifier.fillMaxWidth(), Icons.Search)
    LazyColumn(Modifier.heightIn(max = 320.dp).padding(top = 8.dp)) {
        items(tracks.filter { it.name.contains(q, true) || it.code.startsWith(q, true) }) { t ->
            Row(Modifier.fillMaxWidth().clip(Inner).clickable(role = Role.Button) { onPick(t) }.padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t.name, Modifier.weight(1f)); if (t == current) Icon(Icons.Check, "Selected", Modifier.size(18.dp))
                else Text(when (t.kind) { CaptionKind.MANUAL -> "By creator"; CaptionKind.AUTO -> "Automatic"; else -> "Translated" }, style = LocalType.current.small, color = Tone.soft)
            }
        }
    }
}
