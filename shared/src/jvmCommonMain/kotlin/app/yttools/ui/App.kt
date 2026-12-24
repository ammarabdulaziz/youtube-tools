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

/** True when the window is wide enough for a sidebar (the Mac app, or a tablet). */
val LocalWide = staticCompositionLocalOf { false }

private class Dest(val tab: Tab, val label: String, val icon: ImageVector)
private val dests = listOf(Dest(Tab.HOME, "Home", Icons.House), Dest(Tab.QUEUE, "Downloads", Icons.Download), Dest(Tab.CONVERT, "Convert", Icons.RefreshCw), Dest(Tab.SETTINGS, "Settings", Icons.Settings))

@Composable
fun App(m: AppModel) = AppTheme {
    BoxWithConstraints(Modifier.fillMaxSize().paper()) {
        val wide = maxWidth >= 820.dp
        CompositionLocalProvider(LocalWide provides wide) {
            if (wide) Row(Modifier.fillMaxSize()) {
                Sidebar(m)
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = 920.dp).fillMaxSize()) { Screens(m) } }
            } else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Box(Modifier.weight(1f)) { Screens(m) }
                if (m.page == Page.None || m.tab != Tab.HOME) BottomNav(m)
            }
            AnimatedVisibility(m.toast != null, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 92.dp, start = 20.dp, end = 20.dp), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                var last by remember { mutableStateOf("") }
                m.toast?.let { last = it }
                Row(Modifier.clip(Round).background(Tone.ink).semantics { liveRegion = LiveRegionMode.Polite }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(Pill).background(Tone.accent)); Spacer(Modifier.width(11.dp))
                    Text(last, color = Color.White, style = LocalType.current.label)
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

@Composable
private fun NavItem(d: Dest, m: AppModel, modifier: Modifier, wide: Boolean) {
    val on = m.tab == d.tab
    val fg = if (on) Color.White else Tone.soft
    val content: @Composable () -> Unit = {
        Box { Icon(d.icon, null, Modifier.size(20.dp), fg); if (d.tab == Tab.QUEUE && m.activeCount > 0) Box(Modifier.align(Alignment.TopEnd).offset(5.dp, (-3).dp).size(8.dp).clip(Pill).background(Tone.accent)) }
        if (wide) { Spacer(Modifier.width(12.dp)); Text(d.label, style = LocalType.current.label, color = if (on) Color.White else Tone.ink) }
        else Text(d.label, style = LocalType.current.small, color = fg, maxLines = 1)
    }
    val mod = modifier.clip(if (wide) Pill else Inner).background(if (on) Tone.ink else Color.Transparent).clickable(role = Role.Tab) { if (on && d.tab == Tab.HOME) m.home() else m.tab = d.tab }.semantics { selected = on }
    if (wide) Row(mod.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    else Column(mod.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) { content() }
}

@Composable
private fun BottomNav(m: AppModel) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(Round).background(Tone.raised.copy(alpha = 0.94f)).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
) { dests.forEach { NavItem(it, m, Modifier.weight(1f), false) } }

@Composable
private fun Sidebar(m: AppModel) = Column(Modifier.width(232.dp).fillMaxHeight().padding(start = 14.dp, end = 14.dp, bottom = 14.dp, top = if (m.p.desktop) 40.dp else 14.dp).clip(Round).background(Tone.panel.copy(alpha = 0.8f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text("YouTube Tools", style = LocalType.current.heading, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 18.dp))
    dests.forEach { NavItem(it, m, Modifier.fillMaxWidth(), true) }
}

/** Shared page frame: a scrolling body with an optional action bar pinned under it. */
@Composable
fun Frame(m: AppModel, title: String? = null, sub: String? = null, back: Boolean = false, action: (@Composable RowScope.() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    val pad = if (LocalWide.current) 32.dp else 18.dp
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = pad).padding(top = if (LocalWide.current) 34.dp else 14.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
fun ActionBar(action: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = if (LocalWide.current) 32.dp else 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = action)

@Composable
fun BackBar(m: AppModel, trailing: (@Composable () -> Unit)? = null) = Row(verticalAlignment = Alignment.CenterVertically) {
    IconBtn(Icons.ArrowLeft, "Back", { m.back() }); Spacer(Modifier.weight(1f)); trailing?.invoke()
    if (!LocalWide.current) IconBtn(Icons.Download, "Downloads", { m.tab = Tab.QUEUE }, bg = if (m.activeCount > 0) Tone.accent else Tone.raised)
}
