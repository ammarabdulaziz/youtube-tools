package app.yttools.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yttools.core.*

val Tool.icon: ImageVector get() = when (this) {
    Tool.VIDEO -> Icons.FileVideo; Tool.AUDIO -> Icons.Music; Tool.CLIP -> Icons.Scissors; Tool.TRANSCRIPT -> Icons.Captions; Tool.THUMBNAIL -> Icons.Image; Tool.INFO -> Icons.Info
}
private val Tool.promise get() = when (this) {
    Tool.VIDEO -> "MP4 up to 8K"; Tool.AUDIO -> "MP3, M4A, FLAC"; Tool.CLIP -> "Cut, GIF, ringtone"; Tool.TRANSCRIPT -> "Text and subtitles"; Tool.THUMBNAIL -> "Full-size image"; Tool.INFO -> "Tags, stats, comments"
}

@Composable
fun HomeScreen(m: AppModel) = Frame(m) {
    if (LocalWide.current) Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(22.dp)) { Headline(); LinkBox(m) }
        HeroScene(Modifier.padding(start = 20.dp).width(440.dp).height(330.dp))
    } else {
        // The drawing runs off the right edge behind the headline.
        Box(Modifier.fillMaxWidth()) {
            HeroScene(Modifier.align(Alignment.TopEnd).offset(x = 44.dp, y = (-10).dp).requiredSize(272.dp, 204.dp), crowded = true)
            Headline()
            ThemeBtn(m, Modifier.align(Alignment.TopEnd).offset(x = 2.dp))
        }
        LinkBox(m)
    }
    (m.engineState as? EngineState.Broken)?.let { e ->
        Panel(color = Tone.badWash) {
            Text("The download engine did not start", style = LocalType.current.heading); Text(e.message, color = Tone.soft)
            Spacer(Modifier.height(12.dp)); Btn("Try again", { m.checkEngine() }, look = Look.LIGHT)
        }
    }
    Group("Then go straight to") {
        val columns = if (LocalWide.current) 3 else 2
        Tool.entries.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { ToolTile(m, it, Modifier.weight(1f)) } }
        }
    }
    if (m.recents.isNotEmpty()) Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent", style = LocalType.current.small, color = Tone.soft, modifier = Modifier.weight(1f))
            Text("Clear", Modifier.clip(Pill).clickable(role = Role.Button) { m.clearRecents() }.padding(horizontal = 14.dp, vertical = 12.dp), style = LocalType.current.small, color = Tone.soft)
        }
        Panel(padding = 8.dp) { m.recents.take(8).forEach { VideoRow(it, Modifier.clickable(role = Role.Button) { m.open(it.url, false) }) } }
    }
}

@Composable
private fun Headline() {
    val big = if (LocalWide.current) LocalType.current.hero else LocalType.current.display
    Column {
        Column(Modifier.clearAndSetSemantics { heading(); contentDescription = "Paste a link" }) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Paste", style = big); Spacer(Modifier.width(6.dp)); PlayPill(if (LocalWide.current) 38.dp else 28.dp, Modifier.padding(top = 4.dp)) }
            Text("a link", style = big)
        }
        Text("A video, a playlist, a channel, or several links at once.", Modifier.padding(top = 12.dp).widthIn(max = if (LocalWide.current) 420.dp else 140.dp), color = Tone.soft)
    }
}

@Composable
private fun LinkBox(m: AppModel) =
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(m.input, { m.input = it }, "youtube.com/watch?v=…", Modifier.fillMaxWidth(), Icons.Link, lines = 5,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go), actions = KeyboardActions(onGo = { m.openText(m.input) }),
            trailing = { if (m.input.isNotEmpty()) IconBtn(Icons.X, "Clear", { m.input = "" }, bg = Color.Transparent) })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Paste", { val t = m.p.readClipboard(); if (t.isNullOrBlank()) m.say("The clipboard is empty.") else { m.input = t; if (findLinks(t).isNotEmpty()) m.openText(t) } }, Modifier.weight(1f), Icons.ClipboardPaste, Look.LIGHT)
            Btn("Open", { m.openText(m.input) }, Modifier.weight(1f), Icons.ArrowRight, Look.ACCENT, enabled = m.input.isNotBlank())
        }
    }

@Composable
private fun ToolTile(m: AppModel, t: Tool, modifier: Modifier) {
    val on = m.tool == t
    val art: @Composable () -> Unit = { ToolArt(t, if (LocalWide.current) 54.dp else 46.dp, line = if (on) Tone.onSolid else Tone.line, paper = if (on) Tone.solid else Tone.raised) }
    val words: @Composable () -> Unit = { Column { Text(t.label, style = LocalType.current.heading, color = if (on) Tone.onSolid else Tone.ink); Text(t.promise, style = LocalType.current.small, color = if (on) Tone.onSolidSoft else Tone.soft, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    val tile = modifier.clip(RoundedCornerShape(22.dp)).plate(if (on) Tone.solid else Tone.panel).clickable(role = Role.RadioButton) { m.tool = t }.semantics { selected = on }.padding(16.dp)
    if (LocalWide.current) Row(tile, verticalAlignment = Alignment.CenterVertically) { art(); Spacer(Modifier.width(16.dp)); words() }
    else Column(tile, verticalArrangement = Arrangement.spacedBy(12.dp)) { art(); words() }
}

@Composable
fun VideoRow(v: ListItem, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null) = Row(modifier.fillMaxWidth().clip(Inner).then(Modifier.padding(8.dp)), verticalAlignment = Alignment.CenterVertically) {
    if (lead != null) { lead(); Spacer(Modifier.width(12.dp)) }
    Thumbnail(v.thumb, Modifier.width(104.dp), v.duration, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
        Text(v.title, style = LocalType.current.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val meta = listOfNotNull(v.channel.ifEmpty { null }, v.views?.let { countText(it) + " views" }).joinToString("  ·  ")
        if (meta.isNotEmpty()) Text(meta, style = LocalType.current.small, color = Tone.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LoadingScreen(m: AppModel, p: Page.Loading) = Frame(m, back = true) {
    p.preview?.let { v ->
        Thumbnail(v.thumb, if (LocalWide.current) Modifier.width(420.dp) else Modifier.fillMaxWidth(), shape = Round)
        Column { Text(v.title, style = LocalType.current.title, maxLines = 3, overflow = TextOverflow.Ellipsis); Text(v.channel, color = Tone.soft, modifier = Modifier.padding(top = 4.dp)) }
    }
    Panel {
        val links = p.url.lines().size
        WaitingWatch(84.dp); Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) { Text(if (links > 1) "Reading $links links" else if (isListUrl(p.url)) "Reading the list" else "Finding formats", style = LocalType.current.heading) }
        Spacer(Modifier.height(6.dp))
        Text(if (m.engineState == EngineState.Starting) "Setting up the engine. This only happens once." else if (p.preview == null) p.url.lines().first() else if (m.p.desktop) "This usually takes a few seconds." else "This usually takes 10 to 20 seconds. Downloads start right away after it.", color = Tone.soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun FailedScreen(m: AppModel, p: Page.Failed) = Frame(m, back = true) {
    var more by remember { mutableStateOf(false) }
    Panel {
        Icon(Icons.TriangleAlert, null, Modifier.size(26.dp), Tone.bad); Spacer(Modifier.height(10.dp))
        Text("Could not open that link", style = LocalType.current.title); Spacer(Modifier.height(6.dp))
        Text(p.message, color = Tone.soft); Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Try again", { m.openText(p.url) }, icon = Icons.RotateCcw)
            if (p.detail.isNotBlank()) Btn(if (more) "Hide details" else "Details", { more = !more }, look = Look.SUNKEN)
        }
        if (more) { Spacer(Modifier.height(14.dp)); androidx.compose.foundation.text.selection.SelectionContainer { Text(p.detail, style = LocalType.current.small, color = Tone.soft) } }
    }
}
