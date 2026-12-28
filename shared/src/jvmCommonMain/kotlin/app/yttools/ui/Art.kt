package app.yttools.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.yttools.core.Tool
import kotlin.math.*

/*
 * The app's drawings: thin outlines, coral shapes set slightly off their outline, and dials that fade from pale to coral.
 * Everything is drawn in code, so it stays sharp at any size and follows the theme.
 */

private val Coral = Color(0xFFE66E6E)

/** Draws in a fixed design size, scaled to fit the canvas width. */
private inline fun DrawScope.design(width: Float, height: Float, crossinline block: DrawScope.() -> Unit) {
    val k = min(size.width / width, size.height / height)
    withTransform({ translate((size.width - width * k) / 2, (size.height - height * k) / 2); scale(k, k, Offset.Zero) }) { block() }
}

/** An outline that stays about one point wide however far the drawing is scaled. */
private fun DrawScope.thin(scale: Float, width: Float = 1.1f, corner: Float = 0f) =
    Stroke(width.dp.toPx() / scale, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (corner > 0) PathEffect.cornerPathEffect(corner) else null)

private fun polygon(points: List<Offset>) = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }

private fun play(c: Offset, r: Float) = polygon(listOf(Offset(c.x - r * 0.62f, c.y - r * 0.9f), Offset(c.x + r * 0.95f, c.y), Offset(c.x - r * 0.62f, c.y + r * 0.9f)))

/** The play mark: a coral triangle with its outline slipped up and to the right. */
private fun DrawScope.playMark(c: Offset, r: Float, line: Color, stroke: Stroke, fill: Color = Coral) {
    val slip = r * 0.17f
    val body = play(c + Offset(-slip, slip), r * 0.8f)
    drawPath(body, fill); drawPath(body, fill, style = Stroke(r * 0.38f, join = StrokeJoin.Round))
    drawPath(play(c + Offset(slip, -slip), r), line, style = Stroke(stroke.width, join = StrokeJoin.Round, pathEffect = PathEffect.cornerPathEffect(r * 0.32f)))
}

/** A pie that starts pale and ends in full color. Angles are fractions of a turn from twelve o'clock. */
private fun DrawScope.sweep(c: Offset, r: Float, from: Float, span: Float, color: Color, pale: Color, grit: Float = 1f, grain: ShaderBrush = app.yttools.ui.grain) {
    if (span <= 0f) return
    val part = span.coerceAtMost(1f)
    rotate(-90f + from * 360f, c) {
        val brush = Brush.sweepGradient(0f to pale, part to color, center = c)
        val box = Offset(c.x - r, c.y - r); val s = Size(r * 2, r * 2)
        drawArc(brush, 0f, 360f * part, true, box, s)
        drawArc(grain, 0f, 360f * part, true, box, s, alpha = grit)
    }
}

// Flat floor, seen from above: w runs up and to the right, h runs down and to the right, z is height.
private fun iso(w: Float, h: Float, z: Float = 0f) = Offset((w + h) * 0.866f, (h - w) * 0.5f - z)

private fun tile(at: Offset, w: Float, h: Float, r: Float, z: Float = 0f): Path {
    val pts = ArrayList<Offset>()
    for ((cx, cy, start) in listOf(Triple(w - r, r, -90), Triple(w - r, h - r, 0), Triple(r, h - r, 90), Triple(r, r, 180)))
        for (i in 0..8) { val a = (start + i * 11.25f) * PI.toFloat() / 180f; pts += at + iso(cx + r * cos(a), cy + r * sin(a), z) }
    return polygon(pts)
}

private fun DrawScope.isoLine(at: Offset, w1: Float, h1: Float, w2: Float, h2: Float, c: Color, s: Stroke) = drawLine(c, at + iso(w1, h1), at + iso(w2, h2), s.width, StrokeCap.Round)

/** A small outlined video card lying on the floor. */
private fun DrawScope.floorCard(at: Offset, w: Float, h: Float, tone: Palette, s: Stroke, marked: Boolean = true) {
    val p = tile(at, w, h, w * 0.11f)
    drawPath(p, tone.canvas); drawPath(p, tone.line, style = s)
    if (!marked) return
    isoLine(at, w * 0.12f, h * 0.76f, w * 0.68f, h * 0.76f, tone.line, s)
    val c = at + iso(w * 0.83f, h * 0.76f)
    drawPath(polygon(listOf(c + Offset(-4f, -2f), c + Offset(3.5f, -1.2f), c + Offset(0.8f, 3f))), tone.line, style = s)
}

/** A see-through drum with a dial on top. */
private fun DrawScope.drum(c: Offset, r: Float, height: Float, tone: Palette, color: Color, grain: ShaderBrush, grey: Boolean = false) {
    val flat = 0.6f
    val body = if (grey) tone.ink.copy(alpha = 0.07f) else Coral.copy(alpha = 0.14f)
    if (height > 0) {
        drawRect(Brush.verticalGradient(listOf(body.copy(alpha = body.alpha * 0.35f), body), c.y, c.y + height), Offset(c.x - r, c.y), Size(r * 2, height))
        drawOval(body.copy(alpha = body.alpha * 1.5f), Offset(c.x - r, c.y + height - r * flat), Size(r * 2, r * 2 * flat))
    }
    scale(1f, flat, c) {
        drawCircle(tone.canvas, r, c)
        sweep(c, r, 0.12f, 0.76f, color, color.copy(alpha = 0.28f), 1f, grain)
        sweep(c, r, 0.0f, 0.12f, color.copy(alpha = 0.22f), color.copy(alpha = 0.0f), 0.3f, grain)
    }
}

/** Home: a video card floating over a grid, with dials and more cards around it. [crowded] leaves out the cards that a phone's headline and theme button would cover. */
@Composable
fun HeroScene(modifier: Modifier, crowded: Boolean = false) {
    val tone = Tone
    Canvas(modifier) {
        val k = min(size.width / 440f, size.height / 330f)
        design(440f, 330f) {
            val speck = grainAt(k); val s = thin(k); val fine = thin(k, 0.9f)
            for (i in 0..11) { val o = Offset(120f, 262f); val g = i * 27f; isoLine(o, 0f, g, 300f, g, tone.grid, fine); isoLine(o, g, 0f, g, 300f, tone.grid, fine) }
            floorCard(Offset(182f, 40f), 48f, 36f, tone, s)
            if (!crowded) floorCard(Offset(326f, 58f), 58f, 44f, tone, s)
            if (!crowded) floorCard(Offset(6f, 238f), 66f, 62f, tone, s)
            floorCard(Offset(150f, 288f), 58f, 44f, tone, s)
            if (!crowded) floorCard(Offset(-10f, 142f), 46f, 40f, tone, s, marked = false)
            drum(Offset(398f, 146f), 37f, 82f, tone, Coral, speck)
            drum(Offset(332f, 222f), 20f, 36f, tone, if (tone.dark) Color(0xFFD9D9D9) else Color(0xFF454545), speck, grey = true)
            drum(Offset(262f, 300f), 33f, 0f, tone, Coral, speck)
            // The big card and the coral plate it floats above.
            val at = Offset(72f, 160f); val w = 158f; val h = 124f
            val plate = tile(at + Offset(0f, 38f), w, h, 9f)
            drawPath(plate, Coral.copy(alpha = if (tone.dark) 0.16f else 0.10f)); drawPath(plate, Coral.copy(alpha = 0.8f), style = s)
            val left = at + iso(0f, 9f); val bottom = at + iso(9f, h); val right = at + iso(w, h - 9f)
            drawPath(polygon(listOf(left, bottom, bottom + Offset(0f, 38f), left + Offset(0f, 38f))), Brush.verticalGradient(listOf(Coral.copy(alpha = 0.16f), Coral.copy(alpha = 0.03f)), left.y, bottom.y + 38f))
            drawPath(polygon(listOf(bottom, right, right + Offset(0f, 38f), bottom + Offset(0f, 38f))), Brush.verticalGradient(listOf(Coral.copy(alpha = 0.14f), Coral.copy(alpha = 0.02f)), right.y, bottom.y + 38f))
            val card = tile(at, w, h, 9f)
            drawPath(card, if (tone.dark) Color(0xFF1E1E1E) else Color(0xFFF8F8F8)); drawPath(card, speck, alpha = 0.6f)
            clipPath(card) {
                val sun = at + iso(112f, 78f); val hill = at + iso(42f, 62f)
                scale(1f, 0.6f, hill) { drawCircle(tone.ink.copy(alpha = 0.13f), 42f, hill); drawCircle(speck, 42f, hill) }
                scale(1f, 0.6f, sun) { drawCircle(tone.ink.copy(alpha = 0.10f), 30f, sun); drawCircle(speck, 30f, sun) }
            }
            drawPath(card, tone.line, style = s)
            isoLine(at, 14f, 15f, 76f, 15f, tone.line, s); isoLine(at, 14f, 24f, 46f, 24f, tone.line, s)
            isoLine(at, 18f, 109f, 132f, 109f, tone.hair, s); isoLine(at, 18f, 109f, 74f, 109f, Coral, thin(k, 1.8f))
            // A play mark lying on the card.
            fun tri(z: Float, dx: Float) = polygon(listOf(iso(58f + dx, 38f, z), iso(110f + dx, 62f, z), iso(58f + dx, 86f, z)).map { at + it })
            val base = tri(0f, 0f)
            drawPath(base, Coral); drawPath(base, Coral, style = Stroke(10f, join = StrokeJoin.Round)); drawPath(base, speck)
            drawPath(tri(9f, 1f), tone.line, style = Stroke(s.width, join = StrokeJoin.Round, pathEffect = PathEffect.cornerPathEffect(9f)))
        }
    }
}

/** A stopwatch face. [from] and [to] are fractions of the full turn; the hands point at both. */
private fun DrawScope.watch(c: Offset, r: Float, from: Float, to: Float, tone: Palette, s: Stroke, knob: Boolean = true, hands: Boolean = true, grain: ShaderBrush = app.yttools.ui.grain) {
    if (knob) {
        val w = r * 0.36f; val top = c.y - r * 1.27f
        drawRoundRect(tone.raised, Offset(c.x - w / 2, top), Size(w, r * 0.17f), CornerRadius(r * 0.07f))
        drawRoundRect(tone.line, Offset(c.x - w / 2, top), Size(w, r * 0.17f), CornerRadius(r * 0.07f), style = s)
    }
    drawCircle(tone.raised, r, c); drawCircle(tone.line, r, c, style = s)
    val inner = r * 0.87f
    drawCircle(tone.washSoft, inner, c); drawCircle(grain, inner, c, alpha = 0.6f)
    sweep(c, inner, from, to - from, Coral, if (tone.dark) Color(0xFF5A3131) else Color(0xFFF6DADA), 1f, grain)
    for (i in 0..3) { val a = i * PI.toFloat() / 2; drawCircle(Color.White, r * 0.034f, c + Offset(cos(a), sin(a)) * (r * 0.75f)) }
    if (hands) {
        val hand = if (tone.dark) Color.White else tone.line
        for ((at, len) in listOf(from to 0.55f, to to 0.7f)) { val a = (at - 0.25f) * 2 * PI.toFloat(); drawLine(hand, c, c + Offset(cos(a), sin(a)) * (r * len), s.width, StrokeCap.Round) }
        drawCircle(Color.White, r * 0.04f, c); drawCircle(tone.line, r * 0.04f, c, style = s)
    }
}

/** The part of a video or file that will be kept. */
@Composable
fun Stopwatch(from: Float, to: Float, size: Dp, modifier: Modifier = Modifier) {
    val tone = Tone
    Canvas(modifier.size(size, size * 1.14f)) { val r = this.size.width / 2 - 1.dp.toPx(); watch(Offset(this.size.width / 2, this.size.height - r - 1.dp.toPx()), r, from, to, tone, thin(1f)) }
}

/** Download progress. */
@Composable
fun Dial(progress: Float, size: Dp, modifier: Modifier = Modifier) {
    val tone = Tone
    val v by animateFloatAsState(progress.coerceIn(0f, 1f))
    Canvas(modifier.size(size)) { watch(center, this.size.width / 2 - 1.dp.toPx(), 0f, v, tone, thin(1f), knob = false) }
}

/** Waiting, with no known end. */
@Composable
fun Turning(size: Dp, color: Color, modifier: Modifier = Modifier) {
    val turn by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)))
    Canvas(modifier.size(size)) { sweep(center, this.size.width / 2, turn, 0.97f, color, color.copy(alpha = 0f), 0.5f) }
}

@Composable
fun WaitingWatch(size: Dp, modifier: Modifier = Modifier) {
    val turn by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)))
    Stopwatch(turn, turn + 0.8f, size, modifier)
}

private fun DrawScope.bars(x: Float, y: Float, widths: List<Float>, c: Color, s: Stroke, gap: Float = 13f) = widths.forEachIndexed { i, w -> drawLine(c, Offset(x, y + i * gap), Offset(x + w, y + i * gap), s.width, StrokeCap.Round) }

/** Convert: a phone and a stopwatch, cut off by the panel's lower edge. */
@Composable
fun PhoneAndWatch(modifier: Modifier) {
    val tone = Tone
    Canvas(modifier) {
        val k = min(size.width / 300f, size.height / 262f)
        design(300f, 262f) {
            val speck = grainAt(k); val s = thin(k)
            val shell = Path().apply { addRoundRect(RoundRect(Rect(20f, 8f, 212f, 330f), CornerRadius(22f))) }
            clipRect(0f, 0f, 300f, 262f) {
                drawPath(shell, tone.raised); drawPath(shell, tone.line, style = s)
                drawRoundRect(tone.raised, Offset(208f, 46f), Size(9f, 32f), CornerRadius(3f)); drawRoundRect(tone.line, Offset(212f, 46f), Size(5f, 32f), CornerRadius(3f), style = s); drawRect(tone.raised, Offset(206f, 48f), Size(5.4f, 28f))
                val grey = if (tone.dark) Color(0xFF303030) else Color(0xFFEDEDED); val deep = if (tone.dark) Color(0xFF2B2B2B) else Color(0xFFE2E2E2)
                for ((box, c) in listOf(Rect(31f, 25f, 201f, 88f) to grey, Rect(31f, 101f, 201f, 254f) to deep)) { drawRoundRect(c, box.topLeft, box.size, CornerRadius(12f)); drawRoundRect(speck, box.topLeft, box.size, CornerRadius(12f)) }
                val ash = if (tone.dark) Color(0xFF8A8A8A) else Color(0xFFBDBDBD); val coal = if (tone.dark) Color(0xFFE0E0E0) else Color(0xFF444444)
                sweep(Offset(63f, 56f), 16f, 0.42f, 1f, ash, ash.copy(alpha = 0.25f), 1f, speck); sweep(Offset(116f, 56f), 16f, 0f, 1f, Coral, Coral.copy(alpha = 0.15f), 1f, speck); sweep(Offset(169f, 56f), 16f, 0.25f, 1f, coal, coal.copy(alpha = 0.12f), 1f, speck)
                bars(100f, 114f, listOf(58f), tone.line, s); bars(82f, 125f, listOf(36f), tone.line, s); bars(64f, 136f, listOf(70f), tone.line, s)
                playMark(Offset(92f, 186f), 11f, tone.line, s)
                bars(92f, 222f, listOf(24f), tone.line, s); bars(72f, 232f, listOf(40f), tone.line, s)
                watch(Offset(212f, 182f), 66f, 0.875f, 1.875f, tone, s, hands = false, grain = speck)
                val c = Offset(212f, 182f); val hand = if (tone.dark) Color.White else tone.line
                drawLine(hand, c, c + Offset(0f, -36f), s.width, StrokeCap.Round); drawLine(hand, c, c + Offset(31f, 34f), s.width, StrokeCap.Round); drawCircle(Color.White, 2.6f, c); drawCircle(tone.line, 2.6f, c, style = s)
            }
        }
    }
}

/** Downloads, empty: a phone filling up, always drawn on black. */
@Composable
fun PhoneAndArrow(modifier: Modifier) {
    val tone = Tone
    Canvas(modifier) {
        val k = min(size.width / 300f, size.height / 262f)
        design(300f, 262f) {
            val speck = grainAt(k); val s = thin(k); val ink = Color(0xFF2D2D2D); val pale = Color(0xFFB8B8B8)
            clipRect(0f, 0f, 300f, 262f) {
                drawRoundRect(pale, Offset(14f, 4f), Size(200f, 340f), CornerRadius(24f), style = s)
                drawRoundRect(Color(0xFFE2E2E2), Offset(22f, 12f), Size(184f, 330f), CornerRadius(22f)); drawRoundRect(speck, Offset(22f, 12f), Size(184f, 330f), CornerRadius(22f))
                for ((i, y) in listOf(30f, 140f).withIndex()) {
                    drawRoundRect(Color(0xFFF7F7F7), Offset(32f, y), Size(164f, 98f), CornerRadius(12f)); drawRoundRect(speck, Offset(32f, y), Size(164f, 98f), CornerRadius(12f), alpha = 0.6f)
                    drawRoundRect(ink, Offset(32f, y), Size(164f, 98f), CornerRadius(12f), style = s)
                    bars(48f, y + 15f, listOf(56f), ink, s); bars(48f, y + 76f, listOf(35f, 66f), ink, s, 9f)
                    playMark(Offset(114f, y + 48f), 10f, ink, s, if (i == 0) Coral else Color.White)
                }
                drawCircle(Color(0xFFB4B4B4), 13f, Offset(24f, 14f))
                val c = Offset(206f, 128f)
                drawCircle(Color(0xFFEDEDED), 41f, c); drawCircle(speck, 41f, c); drawCircle(ink, 41f, c, style = s)
                sweep(c, 33f, 0.12f, 1f, Color(0xFFEFB9B9), Color(0xFFEDEDED), 1f, speck); drawCircle(ink, 33f, c, style = s)
                val arrow = Path().apply { moveTo(c.x, c.y - 15f); lineTo(c.x, c.y + 13f); moveTo(c.x - 11f, c.y + 3f); lineTo(c.x, c.y + 14f); lineTo(c.x + 11f, c.y + 3f) }
                drawPath(arrow, Coral, style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val big = Path().apply { moveTo(259f, 80f); lineTo(259f, 176f); lineTo(247f, 176f); lineTo(268f, 200f); lineTo(289f, 176f); lineTo(277f, 176f); lineTo(277f, 108f) }
                drawPath(big, pale, style = Stroke(s.width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.cornerPathEffect(4f)))
                drawLine(pale, Offset(268f, 70f), Offset(268f, 104f), s.width, StrokeCap.Round); drawLine(pale, Offset(277f, 52f), Offset(277f, 84f), s.width, StrokeCap.Round)
            }
        }
    }
}

/** The pill in the headline: a coral play switch sliding in from the left. */
@Composable
fun PlayPill(height: Dp, modifier: Modifier = Modifier) {
    val tone = Tone
    Canvas(modifier.size(height * 2.35f, height)) {
        val h = size.height; val r = h / 2; val slip = h * 0.13f; val x = h * 0.42f; val w = size.width - x - slip
        drawRoundRect(Brush.horizontalGradient(listOf(Coral.copy(alpha = 0f), Coral.copy(alpha = 0.55f), Coral), 0f, x + r), Offset(0f, 0f), Size(x + r * 1.4f, h), CornerRadius(r * 0.5f))
        drawRoundRect(Coral, Offset(x, 0f), Size(w, h), CornerRadius(r)); drawRoundRect(grain, Offset(x, 0f), Size(w, h), CornerRadius(r))
        drawCircle(Color.White.copy(alpha = 0.24f), r, Offset(x + r, r))
        val t = play(Offset(x + w * 0.56f, r), h * 0.17f); drawPath(t, Color.White); drawPath(t, Color.White, style = Stroke(h * 0.06f, join = StrokeJoin.Round))
        drawRoundRect(tone.line, Offset(x + slip, 0.5.dp.toPx()), Size(w - 1.dp.toPx(), h - 1.dp.toPx()), CornerRadius(r), style = thin(1f))
    }
}

@Composable
fun BrandMark(size: Dp, modifier: Modifier = Modifier, line: Color = Tone.line) = Canvas(modifier.size(size)) { playMark(center, this.size.width * 0.42f, line, thin(1f)) }

/** One small drawing for each tool. */
@Composable
fun ToolArt(tool: Tool, size: Dp, modifier: Modifier = Modifier, line: Color = Tone.line, paper: Color = Tone.raised) = Canvas(modifier.size(size)) {
    val k = this.size.width / 48f
    design(48f, 48f) {
        val s = thin(k); val c = Offset(24f, 24f); val shade = line.copy(alpha = 0.16f)
        fun card() { drawRoundRect(paper, Offset(3f, 8f), Size(42f, 32f), CornerRadius(7f)); drawRoundRect(line, Offset(3f, 8f), Size(42f, 32f), CornerRadius(7f), style = s) }
        when (tool) {
            Tool.VIDEO -> { card(); playMark(c, 8.5f, line, s) }
            Tool.AUDIO -> {
                drawCircle(paper, 21f, c); drawCircle(line, 21f, c, style = s)
                sweep(c, 17f, 0f, 1f, Coral, Coral.copy(alpha = 0.12f)); drawCircle(paper, 4.6f, c); drawCircle(line, 4.6f, c, style = s)
            }
            Tool.CLIP -> {
                val w = Offset(24f, 27f)
                drawRoundRect(line, Offset(19.5f, 1.8f), Size(9f, 4.4f), CornerRadius(2f), style = s)
                drawCircle(paper, 18.5f, w); drawCircle(line, 18.5f, w, style = s); drawCircle(shade, 14.8f, w); sweep(w, 14.8f, 0f, 0.62f, Coral, Coral.copy(alpha = 0.2f))
                drawLine(line, w, w + Offset(0f, -10f), s.width, StrokeCap.Round); drawLine(line, w, w + Offset(8f, 8.4f), s.width, StrokeCap.Round); drawCircle(Color.White, 1.7f, w); drawCircle(line, 1.7f, w, style = s)
            }
            Tool.TRANSCRIPT -> {
                card(); drawRoundRect(Coral, Offset(9f, 21f), Size(24f, 6.5f), CornerRadius(3.25f)); drawRoundRect(grain, Offset(9f, 21f), Size(24f, 6.5f), CornerRadius(3.25f)); drawRoundRect(line, Offset(11f, 19.6f), Size(24f, 6.5f), CornerRadius(3.25f), style = s)
                drawLine(line, Offset(10f, 15f), Offset(38f, 15f), s.width, StrokeCap.Round); drawLine(line, Offset(10f, 33f), Offset(29f, 33f), s.width, StrokeCap.Round)
            }
            Tool.THUMBNAIL -> {
                card(); drawCircle(Coral, 5f, Offset(15f, 19.5f)); drawCircle(grain, 5f, Offset(15f, 19.5f)); drawCircle(line, 5f, Offset(16.8f, 18f), style = s)
                val hills = Path().apply { moveTo(9f, 34f); lineTo(20f, 27f); lineTo(25f, 30f); lineTo(33f, 20f); lineTo(40f, 27f) }
                drawPath(hills, line, style = Stroke(s.width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.cornerPathEffect(4f)))
            }
            Tool.INFO -> {
                drawCircle(paper, 21f, c); drawCircle(line, 21f, c, style = s); sweep(c, 17f, 0.14f, 1f, Coral.copy(alpha = 0.55f), Coral.copy(alpha = 0.08f)); drawCircle(line, 17f, c, style = s)
                val eye = Path().apply { moveTo(12f, 24f); quadraticTo(24f, 12.5f, 36f, 24f); quadraticTo(24f, 35.5f, 12f, 24f); close() }
                drawPath(eye, Color.White); drawPath(eye, line, style = s); drawCircle(Coral, 3f, c, style = Stroke(2.6f))
            }
        }
    }
}
