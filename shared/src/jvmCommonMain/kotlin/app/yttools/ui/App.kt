package app.yttools.ui

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.yttools.core.*

/** True when the window is wide enough for the top bar and side-by-side layouts (the Mac app, or a tablet). */
val LocalWide = staticCompositionLocalOf { false }

private class Dest(val tab: Tab, val label: String, val icon: ImageVector)
private val dests = listOf(Dest(Tab.HOME, "Home", Icons.House), Dest(Tab.QUEUE, "Downloads", Icons.Download), Dest(Tab.CONVERT, "Convert", Icons.RefreshCw), Dest(Tab.SETTINGS, "Settings", Icons.Settings))

/** What the app should show now: the choice in Settings, or the system's mode. */
@Composable
fun AppModel.isDark() = when (settings.theme) { Theme.AUTO -> isSystemInDarkTheme(); Theme.LIGHT -> false; Theme.DARK -> true }

@Composable
fun App(m: AppModel, dark: Boolean = m.isDark()) = AppTheme(dark) {
    BoxWithConstraints(Modifier.fillMaxSize().plate(Tone.canvas, if (dark) 0.6f else 0f)) {
        val wide = maxWidth >= 820.dp
        CompositionLocalProvider(LocalWide provides wide) {
            if (wide) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                TopBar(m)
                Box(Modifier.weight(1f).widthIn(max = 1040.dp).fillMaxWidth()) { Screens(m) }
            } else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Box(Modifier.weight(1f)) { Screens(m) }
                if (m.page == Page.None || m.tab != Tab.HOME) BottomNav(m)
            }
            AnimatedVisibility(m.toast != null, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 92.dp, start = 20.dp, end = 20.dp), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                var last by remember { mutableStateOf("") }
                m.toast?.let { last = it }
                Row(Modifier.clip(Inner).plate(Tone.solid).semantics { liveRegion = LiveRegionMode.Polite }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(Pill).background(Tone.accent)); Spacer(Modifier.width(11.dp))
                    Text(last, color = Tone.onSolid, style = LocalType.current.label)
                }
            }
        }
    }
}

@Composable
private fun Screens(m: AppModel) = AnimatedContent(m.tab to if (m.tab == Tab.HOME) m.page else Page.None, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentKey = { (t, p) -> t to if (p is Page.Loading) p.url else p }) { (tab, page) ->
    when (tab) {
        Tab.HOME -> when (page) {
            Page.None -> HomeScreen(m)
            is Page.Loading -> LoadingScreen(m, page)
            is Page.Failed -> FailedScreen(m, page)
            is Page.Video -> VideoScreen(m, page.info)
            is Page.Listing -> ListingScreen(m, page)
        }
        Tab.QUEUE -> QueueScreen(m)
        Tab.CONVERT -> ConvertScreen(m)
        Tab.SETTINGS -> SettingsScreen(m)
    }
}

private fun AppModel.go(d: Dest) { if (tab == d.tab && d.tab == Tab.HOME) home() else tab = d.tab }

/** Four round buttons, close together in the middle. */
@Composable
private fun BottomNav(m: AppModel) = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
    dests.forEach { d ->
        val on = m.tab == d.tab
        Box(Modifier.size(54.dp).clip(Pill).plate(if (on) Tone.solid else Tone.raised).border(1.dp, if (on) Tone.solid else Tone.hair, Pill).clickable(role = Role.Tab) { m.go(d) }.semantics { selected = on; contentDescription = d.label }, contentAlignment = Alignment.Center) {
            Icon(d.icon, null, Modifier.size(22.dp), if (on) Tone.onSolid else Tone.ink)
            if (d.tab == Tab.QUEUE && m.activeCount > 0) Box(Modifier.align(Alignment.TopEnd).padding(13.dp).size(9.dp).clip(Pill).background(Tone.accent))
        }
    }
}

/** Mark and name on the left, pages on the right. Downloads turns coral while something is running. */
@Composable
private fun TopBar(m: AppModel) = Row(Modifier.widthIn(max = 1040.dp).fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = if (m.p.desktop) 40.dp else 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    BrandMark(30.dp); Spacer(Modifier.width(8.dp))
    Text("YouTube Tools", style = LocalType.current.heading); Spacer(Modifier.weight(1f))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        dests.forEach { d ->
            val on = m.tab == d.tab
            val busy = d.tab == Tab.QUEUE && m.activeCount > 0
            Row(Modifier.heightIn(min = 44.dp).clip(Control).background(if (busy) Tone.accent else if (on) Tone.raised else Color.Transparent).then(if (on) Modifier.border(1.dp, if (busy) Tone.line else Tone.hair, Control) else Modifier)
                .clickable(role = Role.Tab) { m.go(d) }.semantics { selected = on }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(d.label + if (busy) "  ${m.activeCount}" else "", style = LocalType.current.label, color = if (busy) Color.White else if (on) Tone.ink else Tone.soft)
            }
        }
        ThemeBtn(m)
    }
}

/** Flips between light and dark. Settings has the way back to automatic. */
@Composable
fun ThemeBtn(m: AppModel, modifier: Modifier = Modifier) {
    val dark = Tone.dark
    IconBtn(if (dark) Icons.Sun else Icons.Moon, if (dark) "Switch to light mode" else "Switch to dark mode", { m.change { copy(theme = if (dark) Theme.LIGHT else Theme.DARK) } }, modifier)
}

/** Side margins, shared by every page. */
val edge @Composable get() = if (LocalWide.current) 40.dp else 18.dp
val topEdge @Composable get() = if (LocalWide.current) 18.dp else 14.dp

/** Shared page frame: a scrolling body with an optional action bar pinned under it. */
@Composable
fun Frame(m: AppModel, title: String? = null, sub: String? = null, back: Boolean = false, action: (@Composable RowScope.() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = edge, end = edge, top = topEdge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (back) BackBar(m, trailing)
        if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = LocalType.current.display, modifier = Modifier.semantics { heading() })
                if (sub != null) Text(sub, color = Tone.soft, modifier = Modifier.padding(top = 4.dp))
            }
            if (!back) trailing?.invoke()
        }
        body()
    }
    if (action != null) ActionBar(action)
}

@Composable
fun ActionBar(action: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = if (LocalWide.current) 40.dp else 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = action)

@Composable
fun BackBar(m: AppModel, trailing: (@Composable () -> Unit)? = null) = Row(verticalAlignment = Alignment.CenterVertically) {
    IconBtn(Icons.ArrowLeft, "Back", { m.back() }); Spacer(Modifier.weight(1f)); trailing?.invoke()
    if (!LocalWide.current) IconBtn(Icons.Download, "Downloads", { m.tab = Tab.QUEUE }, bg = if (m.activeCount > 0) Tone.accent else Tone.raised, fg = if (m.activeCount > 0) Color.White else Tone.ink)
}
