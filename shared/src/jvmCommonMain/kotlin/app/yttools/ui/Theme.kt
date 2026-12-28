package app.yttools.ui

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.yttools.res.Res
import app.yttools.res.roboto
import kotlin.random.Random
import org.jetbrains.compose.resources.Font

/** Every color in the app. White or black paper, grey grain, thin outlines and one coral. */
@Immutable
class Palette(
    val dark: Boolean,
    val canvas: Color, val panel: Color, val raised: Color, val sunken: Color,
    /** Drawn outlines, and the quieter outline around controls. */
    val line: Color, val hair: Color,
    val ink: Color, val soft: Color, val faint: Color,
    /** The main button and picked tiles: black on white, light grey on black. */
    val solid: Color, val onSolid: Color, val onSolidSoft: Color,
    val accent: Color, val accentText: Color, val wash: Color, val washSoft: Color,
    val bad: Color, val badWash: Color,
    /** The faint floor grid behind the drawings. */
    val grid: Color,
)

val Light = Palette(
    dark = false,
    canvas = Color(0xFFFFFFFF), panel = Color(0xFFF4F4F4), raised = Color(0xFFFFFFFF), sunken = Color(0xFFE8E8E8),
    line = Color(0xFF2D2D2D), hair = Color(0xFFC4C4C4),
    ink = Color(0xFF2D2D2D), soft = Color(0xFF696969), faint = Color(0xFF747474),
    solid = Color(0xFF2D2D2D), onSolid = Color.White, onSolidSoft = Color(0xFFBDBDBD),
    accent = Color(0xFFE66E6E), accentText = Color(0xFFBC3F3F), wash = Color(0xFFF6DDDD), washSoft = Color(0xFFFBEDEC),
    bad = Color(0xFFB3302C), badWash = Color(0xFFFBE9E8), grid = Color(0xFFEFEFEF),
)

val Dark = Palette(
    dark = true,
    canvas = Color(0xFF0E0E0E), panel = Color(0xFF191919), raised = Color(0xFF232323), sunken = Color(0xFF2E2E2E),
    line = Color(0xFF9C9C9C), hair = Color(0xFF4C4C4C),
    ink = Color(0xFFF5F5F5), soft = Color(0xFFA6A6A6), faint = Color(0xFF929292),
    solid = Color(0xFFE6E6E6), onSolid = Color(0xFF1C1C1C), onSolidSoft = Color(0xFF595959),
    accent = Color(0xFFE66E6E), accentText = Color(0xFFF19090), wash = Color(0xFF452727), washSoft = Color(0xFF2B1C1C),
    bad = Color(0xFFFF9C96), badWash = Color(0xFF331C1B), grid = Color(0xFF1D1D1D),
)

private val LocalPalette = staticCompositionLocalOf { Light }
val Tone: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current

class Type(private val family: FontFamily, private val ink: Color) {
    private fun s(size: Int, line: Int, w: FontWeight, track: Double = 0.0) = TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = track.em, color = ink)
    val hero = s(52, 60, FontWeight.Bold, -0.01)
    val display = s(38, 44, FontWeight.Bold, -0.01)
    val title = s(25, 31, FontWeight.Bold)
    val heading = s(18, 24, FontWeight.Bold)
    val body = s(16, 24, FontWeight.Normal)
    val label = s(15, 20, FontWeight.SemiBold)
    val small = s(14, 20, FontWeight.Normal)
}

val LocalType = staticCompositionLocalOf<Type> { error("AppTheme missing") }

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    val tone = if (dark) Dark else Light
    val family = FontFamily(listOf(FontWeight.Normal, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(Res.font.roboto, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    })
    val type = Type(family, tone.ink)
    val scheme = if (dark) darkColorScheme(primary = tone.accent, background = tone.canvas, surface = tone.panel, onSurface = tone.ink, secondary = tone.accent, error = tone.bad)
        else lightColorScheme(primary = tone.accent, background = tone.canvas, surface = tone.panel, onSurface = tone.ink, secondary = tone.accent, error = tone.bad)
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalPalette provides tone,
            LocalType provides type,
            LocalTextStyle provides type.body,
            LocalContentColor provides tone.ink,
            LocalTextSelectionColors provides TextSelectionColors(tone.accent, tone.accent.copy(alpha = 0.3f)),
            content = content,
        )
    }
}

/** Fine speckle, made once and tiled over every grey, black and coral surface. */
val grain: ShaderBrush by lazy { ShaderBrush(ImageShader(speckle, TileMode.Repeated, TileMode.Repeated)) }

private val finer = HashMap<Float, ShaderBrush>()
/** The same grain for a drawing that is scaled up by [k], so the specks keep their size. */
fun grainAt(k: Float) = finer.getOrPut(k) { ShaderBrush(ImageShader(speckle, TileMode.Repeated, TileMode.Repeated)).apply { transform = Matrix().apply { scale(1 / k, 1 / k) } } }

private val speckle by lazy {
    val side = 256
    val tile = ImageBitmap(side, side)
    val canvas = Canvas(tile)
    val random = Random(7)
    for (c in listOf(Color.Black.copy(alpha = 0.045f), Color.White.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.03f), Color.White.copy(alpha = 0.03f))) {
        val dots = List(11_000) { Offset(random.nextInt(side) + 0.5f, random.nextInt(side) + 0.5f) }
        canvas.drawPoints(PointMode.Points, dots, Paint().apply { color = c; strokeWidth = 1.6f })
    }
    tile
}

/** A flat color with grain on it. Clip first. */
fun Modifier.plate(color: Color, grit: Float = 0.6f) = drawBehind { drawRect(color); if (color.alpha > 0f) drawRect(grain, alpha = grit) }
