package com.mas.alsalah

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/**
 * «نور» — the Al-Salah design language.
 * Near-black canvas, one amber lamp, hairlines instead of cards, wide letter-spaced
 * labels, Amiri for display type and IBM Plex Sans Arabic for everything functional.
 */
object Nur {
    // dark canvas
    val Ink = Color(0xFF08080B)
    val InkSoft = Color(0xFF0C0D11)
    val Cream = Color(0xFFF6F1E7)
    val CreamDim = Color(0x99F4EFE6)   // 60%
    val CreamMute = Color(0x80F4EFE6)  // 50%
    val CreamFaint = Color(0x52F4EFE6) // 32%
    val Amber = Color(0xFFE9B45C)
    val AmberSoft = Color(0xB3E9B45C)  // 70%
    val AmberFaint = Color(0x5EE9B45C) // 37%
    val AmberDeep = Color(0xFFC9972B)
    val Hair = Color(0x1AF4EFE6)       // 10%
    val HairSoft = Color(0x0FF4EFE6)   // 6%
    val OnAmber = Color(0xFF2A1D03)

    // daylight variant of the same system
    val Paper = Color(0xFFF7F3EA)
    val PaperSoft = Color(0xFFFFFDF7)
    val DaylightInk = Color(0xFF17160F)
    val DaylightDim = Color(0x9917160F)
    val DaylightMute = Color(0x8017160F)
    val DaylightFaint = Color(0x5217160F)
    val Bronze = Color(0xFFA9762A)
    val DaylightHair = Color(0x1F17160F)
    val DaylightHairSoft = Color(0x1217160F)
}

val Amiri = FontFamily(
    Font(R.font.amiri_regular, FontWeight.Normal),
    Font(R.font.amiri_bold, FontWeight.Bold)
)

val PlexArabic = FontFamily(
    Font(R.font.plex_light, FontWeight.Light),
    Font(R.font.plex_regular, FontWeight.Normal),
    Font(R.font.plex_medium, FontWeight.Medium),
    Font(R.font.plex_medium, FontWeight.SemiBold),
    Font(R.font.plex_medium, FontWeight.Bold),
    Font(R.font.plex_medium, FontWeight.ExtraBold)
)

@Immutable
data class NurTokens(
    val isDark: Boolean,
    val canvas: Color,
    val canvasSoft: Color,
    val text: Color,
    val dim: Color,
    val mute: Color,
    val faint: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentFaint: Color,
    val hair: Color,
    val hairSoft: Color,
    val onAccent: Color
)

private val DarkNur = NurTokens(
    isDark = true,
    canvas = Nur.Ink, canvasSoft = Nur.InkSoft, text = Nur.Cream,
    dim = Nur.CreamDim, mute = Nur.CreamMute, faint = Nur.CreamFaint,
    accent = Nur.Amber, accentSoft = Nur.AmberSoft, accentFaint = Nur.AmberFaint,
    hair = Nur.Hair, hairSoft = Nur.HairSoft, onAccent = Nur.OnAmber
)

private val LightNur = NurTokens(
    isDark = false,
    canvas = Nur.Paper, canvasSoft = Nur.PaperSoft, text = Nur.DaylightInk,
    dim = Nur.DaylightDim, mute = Nur.DaylightMute, faint = Nur.DaylightFaint,
    accent = Nur.Bronze, accentSoft = Color(0xCCA9762A), accentFaint = Color(0x66A9762A),
    hair = Nur.DaylightHair, hairSoft = Nur.DaylightHairSoft, onAccent = Color(0xFFFDF8EE)
)

val LocalNur = staticCompositionLocalOf { DarkNur }

val nur: NurTokens
    @Composable get() = LocalNur.current

private val NurTypography = Typography(
    displayLarge = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Normal, fontSize = 57.sp, lineHeight = 64.sp),
    displayMedium = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Normal, fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Normal, fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 30.sp),
    titleMedium = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Normal, fontSize = 18.sp, lineHeight = 26.sp),
    titleSmall = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Light, fontSize = 14.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
    bodyMedium = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Light, fontSize = 13.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Light, fontSize = 11.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.6.sp),
    labelMedium = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 10.sp, letterSpacing = 1.4.sp),
    labelSmall = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 8.sp, letterSpacing = 2.4.sp)
)

private val NurShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(2.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(2.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(2.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(2.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
)

@Composable
fun NurTheme(isDark: Boolean, content: @Composable () -> Unit) {
    val tokens = if (isDark) DarkNur else LightNur
    val scheme = if (isDark) {
        darkColorScheme(
            primary = tokens.accent, onPrimary = tokens.onAccent,
            background = tokens.canvas, onBackground = tokens.text,
            surface = tokens.canvasSoft, onSurface = tokens.text,
            surfaceVariant = tokens.canvasSoft, onSurfaceVariant = tokens.mute,
            outline = tokens.hair, secondary = tokens.accent, onSecondary = tokens.onAccent,
            secondaryContainer = tokens.canvasSoft, onSecondaryContainer = tokens.text,
            error = Color(0xFFE08A7A), onError = Nur.OnAmber
        )
    } else {
        lightColorScheme(
            primary = tokens.accent, onPrimary = tokens.onAccent,
            background = tokens.canvas, onBackground = tokens.text,
            surface = tokens.canvasSoft, onSurface = tokens.text,
            surfaceVariant = tokens.canvasSoft, onSurfaceVariant = tokens.mute,
            outline = tokens.hair, secondary = tokens.accent, onSecondary = tokens.onAccent,
            secondaryContainer = tokens.canvasSoft, onSecondaryContainer = tokens.text,
            error = Color(0xFF9C3B2C), onError = Color.White
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalNur provides tokens) {
        MaterialTheme(colorScheme = scheme, typography = NurTypography, shapes = NurShapes, content = content)
    }
}

/** The ink canvas: one amber lamp rising from the bottom, faint star lattice, soft vignette. */
@Composable
fun NurBackdrop(content: @Composable BoxScope.() -> Unit) {
    val t = nur
    Box(Modifier.fillMaxSize().background(t.canvas)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // lamp
            drawRect(
                Brush.radialGradient(
                    colors = listOf(t.accent.copy(alpha = if (t.isDark) 0.20f else 0.13f), Color.Transparent),
                    center = Offset(w / 2f, h * 1.06f), radius = w * 1.30f
                )
            )
            // cool breath from the top
            drawRect(
                Brush.radialGradient(
                    colors = listOf(Color(0x0E8CA0FF), Color.Transparent),
                    center = Offset(w / 2f, -h * 0.08f), radius = w * 0.85f
                )
            )
            // star lattice (76dp tile, 8-point star + dot)
            val tile = 76.dp.toPx()
            val starAlpha = if (t.isDark) 0.075f else 0.05f
            val stroke = Stroke(width = 0.7.dp.toPx())
            val starColor = t.accent.copy(alpha = starAlpha)
            var y = tile / 2f
            while (y < h + tile) {
                var x = tile / 2f
                while (x < w + tile) {
                    drawPath(starPath(x, y, tile * 0.447f, tile * 0.121f), starColor, style = stroke)
                    drawCircle(starColor, radius = tile * 0.045f, center = Offset(x, y), style = stroke)
                    x += tile
                }
                y += tile
            }
            // vignette
            if (t.isDark) drawRect(
                Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0x99000000)),
                    center = Offset(w / 2f, h * 0.38f), radius = w * 1.55f
                )
            )
        }
        content()
    }
}

internal fun starPath(cx: Float, cy: Float, outer: Float, inner: Float): Path {
    val p = Path()
    for (i in 0 until 16) {
        val angle = Math.toRadians((i * 22.5) - 90.0)
        val r = if (i % 2 == 0) outer else inner
        val x = cx + (cos(angle) * r).toFloat()
        val y = cy + (sin(angle) * r).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

/** A 1dp hairline in the current theme. */
@Composable
fun hairlineColor(): Color = nur.hair

fun Modifier.nurHairlineTop(color: Color): Modifier = drawBehind {
    val stroke = 1.dp.toPx()
    drawRect(color, topLeft = Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(size.width, stroke))
}

fun Modifier.nurHairlineBottom(color: Color): Modifier = drawBehind {
    val stroke = 1.dp.toPx()
    drawRect(color, topLeft = Offset(0f, size.height - stroke), size = androidx.compose.ui.geometry.Size(size.width, stroke))
}

/** The eight-point star used as an ornament in «نور». */
@Composable
fun NurStar(diameter: androidx.compose.ui.unit.Dp = 12.dp, color: Color) {
    Canvas(Modifier.size(diameter)) {
        val w = drawContext.size.width
        val h = drawContext.size.height
        val r = kotlin.math.min(w, h) / 2f
        drawPath(starPath(w / 2f, h / 2f, r * 0.95f, r * 0.26f), color, style = Stroke(width = 0.9.dp.toPx()))
    }
}
