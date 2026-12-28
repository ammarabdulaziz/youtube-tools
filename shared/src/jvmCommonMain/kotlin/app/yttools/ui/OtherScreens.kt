package app.yttools.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yttools.core.*

@Composable
fun ListingScreen(m: AppModel, page: Page.Listing) {
    val l = page.info
    val picked = page.picked
    var kind by remember { mutableStateOf(when (m.tool) { Tool.AUDIO -> JobKind.AUDIO; Tool.TRANSCRIPT -> JobKind.TRANSCRIPT; Tool.THUMBNAIL -> JobKind.THUMBNAIL; else -> JobKind.VIDEO }) }
    var res by remember { mutableStateOf(m.settings.res) }
    var fmt by remember { mutableStateOf(m.settings.audioFormat) }
    var find by remember { mutableStateOf("") }
    val shown = l.items.filter { it.title.contains(find.trim(), true) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = edge, end = edge, top = topEdge, bottom = 20.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    BackBar(m) {
                        IconBtn(Icons.FileDown, "Save list as CSV", { m.saveText(safeName(l.title) + ".csv", csv(listOf(listOf("Title", "Channel", "URL", "Seconds", "Views")) + l.items.map { listOf(it.title, it.channel, it.url, it.duration?.toLong(), it.views) })) })
                    }
                    Column { Text(l.title, style = LocalType.current.display, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(listOfNotNull(l.channel.ifEmpty { null }, "${l.items.size} videos").joinToString("  ·  "), color = Tone.soft) }
                    if (l.truncated) Text("Showing the first $LIST_LIMIT videos.", color = Tone.soft, style = LocalType.current.small)
                    if (l.failed.isNotEmpty()) Panel(color = Tone.badWash) { Text("${l.failed.size} links could not be read"); l.failed.forEach { Text(it, style = LocalType.current.small, color = Tone.soft, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                    Panel {
                        Group("Save each one as") { Choices(listOf(JobKind.VIDEO, JobKind.AUDIO, JobKind.TRANSCRIPT, JobKind.THUMBNAIL), kind, { it.name.lowercase().replaceFirstChar(Char::uppercase) }) { kind = it } }
                        if (kind == JobKind.VIDEO) { Spacer(Modifier.height(18.dp)); Group("Quality, up to") { Choices(listOf(2160, 1440, 1080, 720, 480), res, { "${it}p" }) { res = it } } }
                        if (kind == JobKind.AUDIO) { Spacer(Modifier.height(18.dp)); Group("Format") { Choices(listOf("mp3", "m4a", "opus", "flac", "wav"), fmt, { it.uppercase() }) { fmt = it } } }
                    }
                    if (l.items.size > 8) Field(find, { find = it }, "Filter by title", Modifier.fillMaxWidth(), Icons.Search)
                    val all = shown.isNotEmpty() && shown.all { it.id in picked }
                    Row(Modifier.clip(Inner).clickable(role = Role.Checkbox) { val ids = shown.map { it.id }; picked.removeAll(ids); if (!all) picked.addAll(ids) }.semantics { toggleableState = ToggleableState(all) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) { Check(all); Spacer(Modifier.width(12.dp)); Text(if (find.isBlank()) "Select all" else "Select all ${shown.size} shown", style = LocalType.current.label) }
                }
            }
            items(shown, key = { it.id }) { v ->
                val on = v.id in picked
                VideoRow(v, Modifier.padding(vertical = 2.dp).clip(Inner).background(if (on) Tone.panel else androidx.compose.ui.graphics.Color.Transparent).clickable(role = Role.Checkbox) { if (on) picked.remove(v.id) else picked.add(v.id) }.semantics { toggleableState = ToggleableState(on) }) { Check(on) }
            }
        }
        ActionBar {
            Btn(if (picked.isEmpty()) "Select videos to download" else "Download ${picked.size} ${if (picked.size == 1) "video" else "videos"}".let { if (kind == JobKind.VIDEO) it else "Save ${picked.size} as ${if (kind == JobKind.AUDIO) fmt.uppercase() else kind.name.lowercase() + if (picked.size == 1) "" else "s"}" }, {
                val s = m.settings
                m.enqueue(*l.items.filter { it.id in picked }.map { JobSpec(kind, it.url, it.title, it.thumb, res = res, container = s.container, audioFormat = fmt, audioQuality = s.audioQuality, embedInfo = s.embedInfo, skipSponsors = s.skipSponsors, duration = it.duration ?: 0.0) }.toTypedArray())
                m.tab = Tab.QUEUE
            }, Modifier.weight(1f), Icons.Download, enabled = picked.isNotEmpty())
        }
    }
}

@Composable
fun QueueScreen(m: AppModel) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = edge, end = edge, top = topEdge, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(bottom = 6.dp)) {
                Text("Downloads", style = LocalType.current.display)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (m.activeCount > 0) "${m.activeCount} in progress" else "Saved to ${m.p.saveLocation}", Modifier.weight(1f), color = Tone.soft)
                    if (m.jobs.any { !it.active }) Text("Clear list", Modifier.clip(Pill).clickable(role = Role.Button) { m.clearFinished() }.padding(horizontal = 14.dp, vertical = 12.dp), style = LocalType.current.label, color = Tone.soft)
                }
            }
        }
        if (m.jobs.isEmpty()) item { Feature("Nothing here yet", if (m.p.desktop) "Open a video and choose a format." else "Open a video and choose a format. Downloads keep going when you leave the app.", true, { PhoneAndArrow(it) }) { Btn("Paste a link", { m.home() }, look = Look.ACCENT) } }
        items(m.jobs, key = { it.id }) { JobCard(m, it) }
    }
}

@Composable
private fun JobCard(m: AppModel, j: Job) = Panel(padding = 12.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (j.spec.kind == JobKind.LOCAL) Box(Modifier.size(56.dp).clip(Inner).background(Tone.sunken), contentAlignment = Alignment.Center) { Icon(Icons.RefreshCw, null, Modifier.size(22.dp)) }
        else Thumbnail(j.spec.thumb, Modifier.width(96.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(j.spec.title, style = LocalType.current.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(j.spec.summary, style = LocalType.current.small, color = Tone.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (j.status == JobStatus.DONE) Text((if (j.files.size > 1) "${j.files.size} files, " else "Saved, ") + bytesText(j.files.sumOf { it.bytes }), style = LocalType.current.small, color = Tone.soft)
        }
        if (j.active) IconBtn(Icons.X, "Cancel", { m.cancel(j.id) }) else IconBtn(Icons.Trash2, "Remove from list", { m.remove(j.id) })
    }
    Spacer(Modifier.height(12.dp))
    when (j.status) {
        JobStatus.RUNNING -> Row(Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(j.progress, 0f..1f) }, verticalAlignment = Alignment.CenterVertically) {
            Dial(j.progress, 72.dp); Spacer(Modifier.width(16.dp))
            Column { Text("${(j.progress * 100).toInt()}%", style = LocalType.current.title); Text(listOf(j.stage, j.speed).filter { it.isNotEmpty() }.joinToString("  ·  "), style = LocalType.current.small, color = Tone.soft) }
        }
        JobStatus.QUEUED -> Text("Waiting", style = LocalType.current.small, color = Tone.soft)
        JobStatus.DONE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val even = if (m.p.desktop) Modifier else Modifier.weight(1f)
            j.files.firstOrNull()?.let { f -> Btn(if (m.p.desktop) "Show" else "Open", { m.openFile(f) }, even, icon = if (m.p.desktop) Icons.FolderOpen else Icons.Play, look = Look.SUNKEN) }
            if (!m.p.desktop) Btn("Share", { m.p.share(j.files) }, even, icon = Icons.Share2, look = Look.SUNKEN)
        }
        JobStatus.FAILED, JobStatus.CANCELLED -> {
            if (j.error != null) { Text(j.error, color = Tone.bad, style = LocalType.current.small); Spacer(Modifier.height(10.dp)) }
            Btn(if (j.status == JobStatus.FAILED) "Retry" else "Start again", { m.retry(j.id) }, icon = Icons.RotateCcw, look = Look.SUNKEN)
        }
    }
}

private enum class Size(val label: String, val crf: Int, val res: Int?) { ORIGINAL("Best quality", 19, null), MEDIUM("Smaller", 25, 1080), SMALL("Smallest", 29, 720) }

@Composable
fun ConvertScreen(m: AppModel) {
    val f = m.localFile
    val probe = m.localProbe
    if (f == null || probe == null) return Frame(m, "Convert a file", "Change the format, shrink it, or cut it down. Nothing leaves this device.") {
        Feature("Choose a video or audio file", "MP4, MOV, MKV, MP3, WAV and most other formats.", false, { PhoneAndWatch(it) }) { Btn("Choose file", { m.pickMedia() }, icon = Icons.FolderOpen, busy = m.picking) }
    }
    var target by remember(f) { mutableStateOf(if (probe.hasVideo) "mp4" else "mp3") }
    var size by remember(f) { mutableStateOf(Size.MEDIUM) }
    var rate by remember { mutableStateOf("192K") }
    var start by remember(f) { mutableStateOf(0.0) }
    var end by remember(f) { mutableStateOf(probe.duration) }
    val gifTooLong = target == "gif" && end - start > 60
    val video = target in listOf("mp4", "webm", "mkv")
    Frame(m, "Convert a file", action = {
        Btn("Convert to ${target.uppercase()}", {
            val cut = start > 0.05 || end < probe.duration - 0.05
            m.enqueue(JobSpec(JobKind.LOCAL, title = f.nameWithoutExtension, input = f.path, target = target, crf = size.crf, res = if (video) size.res else null, audioQuality = rate, start = start.takeIf { cut }, end = end.takeIf { cut }, duration = probe.duration))
            m.tab = Tab.QUEUE
        }, Modifier.weight(1f), Icons.RefreshCw, enabled = !gifTooLong)
    }) {
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (probe.hasVideo) Icons.FileVideo else Icons.FileAudio, null, Modifier.size(24.dp)); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = LocalType.current.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(clock(probe.duration), "${probe.width} × ${probe.height}".takeIf { probe.hasVideo }, bytesText(probe.bytes)).joinToString("  ·  "), style = LocalType.current.small, color = Tone.soft)
                }
                IconBtn(Icons.X, "Choose a different file", { m.clearLocal() })
            }
        }
        Panel {
            if (probe.hasVideo) { Group("Video") { Choices(listOf("mp4", "webm", "mkv", "gif"), target, { it.uppercase() }) { target = it } }; Spacer(Modifier.height(18.dp)) }
            if (probe.hasAudio) Group("Audio only") { Choices(listOf("mp3", "m4a", "opus", "flac", "wav"), target, { it.uppercase() }) { target = it } }
            if (video) { Spacer(Modifier.height(18.dp)); Group("File size") { Choices(Size.entries.toList(), size, { it.label }, { it.res?.let { r -> "${r}p" } }) { size = it } } }
            if (target == "mp3") { Spacer(Modifier.height(18.dp)); Group("Bitrate") { Choices(listOf("320K", "192K", "128K"), rate, { it.removeSuffix("K") + " kbps" }) { rate = it } } }
        }
        if (probe.duration > 1) Panel {
            Text("Trim", style = LocalType.current.heading); Spacer(Modifier.height(6.dp))
            RangePicker(probe.duration, start, end) { a, b -> start = a; end = b }
            if (gifTooLong) Text("GIFs can be up to 60 seconds. Shorten the selection.", Modifier.padding(top = 10.dp), color = Tone.bad, style = LocalType.current.small)
        }
    }
}

@Composable
fun SettingsScreen(m: AppModel) = Frame(m, "Settings") {
    val s = m.settings
    Panel { Group("Appearance") { Choices(Theme.entries.toList(), s.theme, { it.label }) { x -> m.change { copy(theme = x) } } } }
    Panel {
        Text("Download engine", style = LocalType.current.heading)
        Text(when (val e = m.engineState) { is EngineState.Ready -> "yt-dlp ${e.version}"; is EngineState.Broken -> e.message; else -> "Starting" }, color = Tone.soft)
        Spacer(Modifier.height(8.dp)); Text("YouTube changes often. If downloads start failing, update this first.", color = Tone.soft, style = LocalType.current.small)
        Spacer(Modifier.height(14.dp)); Btn("Check for update", { m.updateEngine() }, icon = Icons.RefreshCw, look = Look.SUNKEN, busy = m.updating)
    }
    Panel {
        Text("Downloads", style = LocalType.current.heading); Text("Saved to ${m.p.saveLocation}", color = Tone.soft); Spacer(Modifier.height(16.dp))
        Group("At the same time") { Choices(listOf(1, 2, 3, 4), s.parallel, { "$it" }) { x -> m.change { copy(parallel = x) } } }
        Spacer(Modifier.height(10.dp))
        Toggle("Add title, artist and cover", "Stored inside each file", s.embedInfo) { x -> m.change { copy(embedInfo = x) } }
        Toggle("Remove sponsor segments", "Uses timings from SponsorBlock", s.skipSponsors) { x -> m.change { copy(skipSponsors = x) } }
    }
    Panel {
        Text("YouTube cookies", style = LocalType.current.heading)
        Text("Only needed for age-restricted or members-only videos, or if YouTube asks you to sign in. Export a cookies.txt file from your browser and add it here. It stays on this device and gives access to your account, so keep it private.", color = Tone.soft)
        Spacer(Modifier.height(14.dp))
        if (s.cookies) Btn("Remove cookies", { m.removeCookies() }, icon = Icons.Trash2, look = Look.SUNKEN) else Btn("Add cookies.txt", { m.pickCookies() }, icon = Icons.Cookie, look = Look.SUNKEN)
    }
    Text("YouTube Tools ${m.p.appVersion}. Save only videos you own or have permission to keep.", style = LocalType.current.small, color = Tone.soft)
}
