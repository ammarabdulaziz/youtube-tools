package app.yttools.ui

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.yttools.res.Res
import app.yttools.res.urbanist
import org.jetbrains.compose.resources.Font

/** Every color in the app. Sampled from the reference: warm grey paper, ink, one orange, soft peach and sky light. */
object Tone {
    val canvas = Color(0xFFEBEBEA)
    val panel = Color(0xFFFBFBFA)
    val raised = Color(0xFFFFFFFF)
    val sunken = Color(0xFFF1F1EF)
    val line = Color(0xFFE5E5E2)
    val ink = Color(0xFF0C0C0C)
    val soft = Color(0xFF66655F)
    val faint = Color(0xFF85847D)
    val accent = Color(0xFFFC7830)
    val accentWash = Color(0xFFFCE7DA)
    val accentText = Color(0xFFB04A10)
    val good = Color(0xFF14784B)
    val goodWash = Color(0xFFD9F1E5)
    val bad = Color(0xFFB3301A)
    val badWash = Color(0xFFFBE3DC)
    val peach = Color(0xFFFBDCC8)
    val sky = Color(0xFFDDE8F5)
}

class Type(private val family: FontFamily) {
    private fun s(size: Int, line: Int, w: FontWeight, track: Double = 0.0) = TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = track.em, color = Tone.ink)
    val display = s(36, 40, FontWeight.Medium, -0.02)
    val title = s(24, 29, FontWeight.Medium, -0.01)
    val heading = s(18, 23, FontWeight.SemiBold)
    val body = s(16, 23, FontWeight.Medium)
    val label = s(15, 20, FontWeight.SemiBold)
    val small = s(14, 19, FontWeight.Medium)
}

val LocalType = staticCompositionLocalOf<Type> { error("AppTheme missing") }

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val family = FontFamily(listOf(FontWeight.Medium, FontWeight.SemiBold).map {
        Font(Res.font.urbanist, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    })
    val type = Type(family)
    MaterialTheme(colorScheme = lightColorScheme(primary = Tone.ink, onPrimary = Color.White, background = Tone.canvas, surface = Tone.panel, onSurface = Tone.ink, secondary = Tone.accent, error = Tone.bad)) {
        CompositionLocalProvider(
            LocalType provides type,
            LocalTextStyle provides type.body,
            LocalContentColor provides Tone.ink,
            LocalTextSelectionColors provides TextSelectionColors(Tone.accent, Tone.accent.copy(alpha = 0.25f)),
            content = content,
        )
    }
}

/** The page backdrop: grey paper with warm light from the top right and cool light from below. */
fun Modifier.paper() = drawBehind {
    drawRect(Tone.canvas)
    val r = maxOf(size.width, size.height)
    drawRect(Brush.radialGradient(listOf(Tone.peach.copy(alpha = 0.85f), Tone.peach.copy(alpha = 0f)), Offset(size.width * 0.95f, size.height * 0.06f), r * 0.5f))
    drawRect(Brush.radialGradient(listOf(Tone.sky.copy(alpha = 0.9f), Tone.sky.copy(alpha = 0f)), Offset(0f, size.height * 0.55f), r * 0.45f))
    drawRect(Brush.radialGradient(listOf(Tone.peach.copy(alpha = 0.5f), Tone.peach.copy(alpha = 0f)), Offset(size.width, size.height), r * 0.4f))
}
