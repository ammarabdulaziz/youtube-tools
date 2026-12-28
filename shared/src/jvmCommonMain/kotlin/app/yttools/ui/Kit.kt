package app.yttools.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.yttools.core.clock
import coil3.compose.AsyncImage

val Pill = CircleShape
val Round = RoundedCornerShape(30.dp)
val Inner = RoundedCornerShape(16.dp)
val Control = RoundedCornerShape(12.dp)

@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 18.dp, color: Color = Tone.panel, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(Round).plate(color).padding(padding), content = content)

@Composable
private fun Modifier.press(source: MutableInteractionSource, enabled: Boolean, role: Role, shape: Shape, onClick: () -> Unit): Modifier {
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f)
    return scale(scale).then(if (focused) Modifier.border(2.dp, Tone.accent, shape) else Modifier).clip(shape).clickable(source, LocalIndication.current, enabled, role = role, onClick = onClick)
}

enum class Look { INK, LIGHT, SUNKEN, ACCENT }

@Composable
fun Btn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, look: Look = Look.INK, enabled: Boolean = true, busy: Boolean = false) {
    val quiet = look == Look.LIGHT || look == Look.SUNKEN
    val bg = when { quiet -> Tone.raised; !enabled -> if (look == Look.ACCENT) Tone.wash else Tone.sunken; look == Look.ACCENT -> Tone.accent; else -> Tone.solid }
    val fg = when { !enabled -> Tone.soft; quiet -> Tone.ink; look == Look.ACCENT -> Color.White; else -> Tone.onSolid }
    Row(
        modifier.heightIn(min = 48.dp).press(remember { MutableInteractionSource() }, enabled && !busy, Role.Button, Control, onClick).plate(bg, if (quiet) 0f else 0.5f)
            .then(if (quiet) Modifier.border(1.dp, Tone.hair, Control) else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) { Spinner(if (quiet) Tone.accent else fg, 18.dp); Spacer(Modifier.width(10.dp)) } else if (icon != null) { Icon(icon, null, Modifier.size(18.dp), fg); Spacer(Modifier.width(9.dp)) }
        Text(text, style = LocalType.current.label, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A square icon button. With a clear background it has no outline either. */
@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, bg: Color = Tone.raised, fg: Color = Tone.ink, size: Dp = 44.dp) =
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        val outlined = bg.alpha > 0f && bg != Tone.accent
        Box(Modifier.size(size).press(remember { MutableInteractionSource() }, true, Role.Button, Control, onClick).background(bg).then(if (outlined) Modifier.border(1.dp, Tone.hair, Control) else Modifier).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), fg)
        }
    }

/** One option. The picked one is a grained pink pill with a coral outline. */
@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null) = Row(
    modifier.heightIn(min = 44.dp).press(remember { MutableInteractionSource() }, true, Role.RadioButton, Pill, onClick)
        .plate(if (selected) Tone.wash else Tone.raised, if (selected) 1f else 0f).border(if (selected) 1.5.dp else 1.dp, if (selected) Tone.accent else Tone.hair, Pill)
        .semantics { this.selected = selected }.padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
) {
    Text(text, style = LocalType.current.label, maxLines = 1)
    if (note != null) { Spacer(Modifier.width(7.dp)); Text(note, style = LocalType.current.small, color = if (selected) Tone.ink else Tone.soft, maxLines = 1) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, note: (T) -> String? = { null }, onPick: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { Choice(label(it), it == selected, { onPick(it) }, note = note(it)) }
    }

@Composable
fun Group(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(title, style = LocalType.current.small, color = Tone.soft, modifier = Modifier.semantics { heading() }); content()
}

@Composable
fun Toggle(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(Inner).toggleRow(on, onChange).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) { Text(title, style = LocalType.current.label); Text(detail, style = LocalType.current.small, color = Tone.soft) }
    Spacer(Modifier.width(14.dp))
    Switch(on)
}

/** The headline's play pill as a switch: outlined and empty when off, coral with its outline slipped aside when on. */
@Composable
private fun Switch(on: Boolean) {
    val x by animateFloatAsState(if (on) 1f else 0f)
    val tone = Tone
    Box(Modifier.size(56.dp, 32.dp).drawBehind {
        val slip = 3.dp.toPx() * x; val w = size.width - 3.dp.toPx(); val h = size.height - 2.dp.toPx(); val r = CornerRadius(h / 2); val hair = 1.1.dp.toPx(); val top = 1.dp.toPx()
        drawRoundRect(tone.raised, Offset(0f, top), Size(w, h), r)
        drawRoundRect(tone.accent, Offset(0f, top), Size(w, h), r, alpha = x); drawRoundRect(grain, Offset(0f, top), Size(w, h), r, alpha = x)
        val knob = h / 2 - 3.5.dp.toPx(); val at = Offset(h / 2 + (w - h) * x, center.y)
        drawCircle(Color.White, knob, at); drawCircle(tone.line, knob, at, style = Stroke(hair), alpha = 1f - x)
        drawRoundRect(tone.line, Offset(slip, top), Size(w - hair / 2, h), r, style = Stroke(hair))
    })
}

@Composable
private fun Modifier.toggleRow(on: Boolean, onChange: (Boolean) -> Unit) = clickable(role = Role.Switch) { onChange(!on) }.semantics { toggleableState = androidx.compose.ui.state.ToggleableState(on) }

@Composable
fun Check(on: Boolean) = Box(
    Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (on) Tone.accent else Tone.raised).border(1.dp, if (on) Tone.accent else Tone.faint, RoundedCornerShape(7.dp)),
    contentAlignment = Alignment.Center,
) { if (on) Icon(Icons.Check, null, Modifier.size(16.dp), Color.White) }

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, icon: ImageVector? = null, lines: Int = 1, bg: Color = Tone.raised, keyboard: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, trailing: @Composable (() -> Unit)? = null) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = Inner
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = hint }, textStyle = LocalType.current.body, singleLine = lines == 1, maxLines = lines, keyboardOptions = keyboard, keyboardActions = actions,
        cursorBrush = SolidColor(Tone.accent), interactionSource = source,
        decorationBox = { inner ->
            Row(Modifier.heightIn(min = 52.dp).clip(shape).background(bg).border(if (focused) 1.5.dp else 1.dp, if (focused) Tone.line else Tone.hair, shape).padding(start = 18.dp, end = if (trailing != null) 4.dp else 18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) { Icon(icon, null, Modifier.size(19.dp), Tone.soft); Spacer(Modifier.width(11.dp)) }
                Box(Modifier.weight(1f).padding(vertical = 13.dp)) { if (value.isEmpty()) Text(hint, color = Tone.faint, maxLines = 1, overflow = TextOverflow.Ellipsis); inner() }
                trailing?.invoke()
            }
        },
    )
}

@Composable
fun Thumbnail(url: String?, modifier: Modifier, duration: Double? = null, shape: Shape = Inner) = Box(modifier.aspectRatio(16f / 9f).clip(shape).background(Tone.sunken).border(1.dp, Tone.line, shape)) {
    AsyncImage(url, null, Modifier.fillMaxSize().padding(1.dp).clip(shape), contentScale = ContentScale.Crop)
    if (duration != null && duration > 0) Text(clock(duration), Modifier.align(Alignment.BottomEnd).padding(7.dp).clip(Pill).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 9.dp, vertical = 1.dp), color = Light.ink, style = LocalType.current.small)
}

@Composable
fun Tag(text: String, bg: Color, fg: Color) = Text(text, Modifier.clip(Pill).background(bg).padding(horizontal = 9.dp, vertical = 3.dp), color = fg, style = LocalType.current.small, maxLines = 1)

@Composable
fun Spinner(color: Color = Tone.accent, size: Dp = 22.dp) = Turning(size, color)

@Composable
fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(Tone.sunken))

@Composable
fun Empty(icon: ImageVector, title: String, body: String, action: (@Composable () -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(vertical = 44.dp, horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(icon, null, Modifier.size(32.dp), Tone.accent)
    Spacer(Modifier.height(16.dp))
    Text(title, style = LocalType.current.heading)
    Spacer(Modifier.height(4.dp))
    Text(body, color = Tone.soft, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(max = 340.dp))
    if (action != null) { Spacer(Modifier.height(18.dp)); action() }
}

/** A big rounded section with a drawing running off its lower edge: beside the text when there is room, under it on a phone. */
@Composable
fun Feature(title: String, body: String, black: Boolean, art: @Composable (Modifier) -> Unit, action: @Composable () -> Unit) {
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(title, style = LocalType.current.title, color = if (black) Color.White else Tone.ink)
            Text(body, Modifier.padding(top = 8.dp, bottom = 22.dp).widthIn(max = 360.dp), color = if (black) Color(0xFFA6A6A6) else Tone.soft)
            action()
        }
    }
    val shape = RoundedCornerShape(if (LocalWide.current) 56.dp else 36.dp)
    val base = Modifier.fillMaxWidth().clip(shape).plate(if (!black) Tone.panel else if (Tone.dark) Tone.panel else Color(0xFF0E0E0E), 1f)
    if (LocalWide.current) Row(base.height(380.dp), verticalAlignment = Alignment.CenterVertically) {
        art(Modifier.padding(start = 48.dp, top = 44.dp).width(384.dp).fillMaxHeight()); Spacer(Modifier.width(44.dp)); words(Modifier.weight(1f).padding(end = 36.dp))
    } else Column(base) {
        words(Modifier.padding(start = 26.dp, end = 26.dp, top = 32.dp)); Spacer(Modifier.height(30.dp)); art(Modifier.padding(start = 18.dp, end = 10.dp).fillMaxWidth().aspectRatio(300f / 262f))
    }
}
