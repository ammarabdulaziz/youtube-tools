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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.yttools.core.clock
import coil3.compose.AsyncImage

val Pill = CircleShape
val Round = RoundedCornerShape(26.dp)
val Inner = RoundedCornerShape(18.dp)

@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 18.dp, color: Color = Tone.panel.copy(alpha = 0.86f), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(Round).background(color).border(1.dp, Color.White.copy(alpha = 0.9f), Round).padding(padding), content = content)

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
    val bg = when (look) { Look.INK -> Tone.ink; Look.LIGHT -> Tone.raised; Look.SUNKEN -> Tone.sunken; Look.ACCENT -> Tone.accent }
    val fg = if (look == Look.INK) Color.White else Tone.ink
    val on = enabled && !busy
    Row(
        modifier.heightIn(min = 48.dp).press(remember { MutableInteractionSource() }, on, Role.Button, Pill, onClick).background(if (on) bg else bg.copy(alpha = 0.45f)).padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) { Spinner(fg, 16.dp); Spacer(Modifier.width(10.dp)) } else if (icon != null) { Icon(icon, null, Modifier.size(18.dp), fg); Spacer(Modifier.width(9.dp)) }
        Text(text, style = LocalType.current.label, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, bg: Color = Tone.raised, fg: Color = Tone.ink, size: Dp = 44.dp) =
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).press(remember { MutableInteractionSource() }, true, Role.Button, Pill, onClick).background(bg).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), fg)
        }
    }

@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null) = Row(
    modifier.heightIn(min = 44.dp).press(remember { MutableInteractionSource() }, true, Role.RadioButton, Pill, onClick)
        .background(if (selected) Tone.ink else Tone.raised).semantics { this.selected = selected }.padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
) {
    Text(text, style = LocalType.current.label, color = if (selected) Color.White else Tone.ink, maxLines = 1)
    if (note != null) { Spacer(Modifier.width(7.dp)); Text(note, style = LocalType.current.small, color = if (selected) Color.White.copy(alpha = 0.72f) else Tone.soft, maxLines = 1) }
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
    val x by animateFloatAsState(if (on) 1f else 0f)
    Box(Modifier.size(50.dp, 30.dp).clip(Pill).background(if (on) Tone.ink else Color(0xFFCFCFCB)).padding(3.dp)) {
        Box(Modifier.offset(x = 20.dp * x).size(24.dp).clip(Pill).background(Color.White))
    }
}

@Composable
private fun Modifier.toggleRow(on: Boolean, onChange: (Boolean) -> Unit) = clickable(role = Role.Switch) { onChange(!on) }.semantics { toggleableState = androidx.compose.ui.state.ToggleableState(on) }

@Composable
fun Check(on: Boolean) = Box(
    Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Tone.ink else Tone.raised).border(1.dp, if (on) Tone.ink else Color(0xFFC9C9C4), RoundedCornerShape(8.dp)),
    contentAlignment = Alignment.Center,
) { if (on) Icon(Icons.Check, null, Modifier.size(15.dp), Color.White) }

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, icon: ImageVector? = null, lines: Int = 1, bg: Color = Tone.raised, keyboard: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, trailing: @Composable (() -> Unit)? = null) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(26.dp)
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = hint }, textStyle = LocalType.current.body, singleLine = lines == 1, maxLines = lines, keyboardOptions = keyboard, keyboardActions = actions,
        cursorBrush = SolidColor(Tone.accent), interactionSource = source,
        decorationBox = { inner ->
            Row(Modifier.heightIn(min = 52.dp).clip(shape).background(bg).border(1.5.dp, if (focused) Tone.ink else Color.Transparent, shape).padding(start = 18.dp, end = if (trailing != null) 4.dp else 18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) { Icon(icon, null, Modifier.size(19.dp), Tone.soft); Spacer(Modifier.width(11.dp)) }
                Box(Modifier.weight(1f).padding(vertical = 13.dp)) { if (value.isEmpty()) Text(hint, color = Tone.faint, maxLines = 1, overflow = TextOverflow.Ellipsis); inner() }
                trailing?.invoke()
            }
        },
    )
}

@Composable
fun Thumbnail(url: String?, modifier: Modifier, duration: Double? = null, shape: Shape = Inner) = Box(modifier.aspectRatio(16f / 9f).clip(shape).background(Color(0xFFDADAD6))) {
    AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    if (duration != null && duration > 0) Text(clock(duration), Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(Pill).background(Tone.ink.copy(alpha = 0.82f)).padding(horizontal = 8.dp, vertical = 1.dp), color = Color.White, style = LocalType.current.small)
}

@Composable
fun Bar(progress: Float, modifier: Modifier = Modifier) {
    val v by animateFloatAsState(progress.coerceIn(0f, 1f))
    Box(modifier.fillMaxWidth().height(6.dp).clip(Pill).background(Tone.line).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(v).clip(Pill).background(Tone.accent))
    }
}

@Composable
fun Tag(text: String, bg: Color, fg: Color) = Text(text, Modifier.clip(Pill).background(bg).padding(horizontal = 11.dp, vertical = 3.dp), color = fg, style = LocalType.current.small, maxLines = 1)

@Composable
fun Spinner(color: Color = Tone.accent, size: Dp = 22.dp) = CircularProgressIndicator(Modifier.size(size), color, strokeWidth = 2.5.dp, trackColor = Color.Transparent)

@Composable
fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(Tone.line))

@Composable
fun Empty(icon: ImageVector, title: String, body: String, action: (@Composable () -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(vertical = 44.dp, horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(64.dp).clip(Pill).background(Tone.raised), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(26.dp)) }
    Spacer(Modifier.height(18.dp))
    Text(title, style = LocalType.current.heading)
    Spacer(Modifier.height(4.dp))
    Text(body, color = Tone.soft, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(max = 340.dp))
    if (action != null) { Spacer(Modifier.height(18.dp)); action() }
}
