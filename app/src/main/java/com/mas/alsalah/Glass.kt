package com.mas.alsalah

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * «نور» primitives. The old glass/gold vocabulary is kept as names so every screen
 * keeps compiling, but nothing here draws a filled card any more: surfaces are the
 * ink canvas plus hairlines, and the only saturated colour is the amber lamp.
 */
internal object Lux {
    val Gold = Nur.Amber
    val GoldSoft = Color(0xFFF2C978)
    val GoldDeep = Color(0xFFA9762A)
    val Emerald = Nur.Amber
    val EmeraldDeep = Nur.Ink
    val Night = Nur.Ink
    val OnGold = Nur.OnAmber
    val goldBrush: Brush get() = Brush.linearGradient(listOf(Nur.Amber, Nur.Amber))
}

@Composable
internal fun isDarkTheme(): Boolean = nur.isDark

/** In «نور» a "glass" surface is simply the canvas: no fill, no shadow, no radius. */
@Composable
internal fun Modifier.glass(shape: Shape = RoundedCornerShape(2.dp), emphasis: Boolean = false): Modifier =
    this.clip(RoundedCornerShape(2.dp))

@Composable
internal fun AuroraBackground(content: @Composable BoxScope.() -> Unit) {
    NurBackdrop(content)
}

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

/** A section of content separated by a hairline above it, never a card. */
@Composable
internal fun GlassCard(modifier: Modifier = Modifier, emphasis: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val t = nur
    Column(
        modifier.fillMaxWidth().nurHairlineTop(if (emphasis) t.accentFaint else t.hair)
            .padding(top = 14.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

/** Bare glyph: no circle, no fill. */
@Composable
internal fun GlassIconButton(
    icon: ImageVector, desc: String?, onClick: () -> Unit, modifier: Modifier = Modifier,
    size: Dp = 44.dp, tint: Color = Color.Unspecified, active: Boolean = false
) {
    val t = nur
    val color = when {
        tint != Color.Unspecified -> tint
        active -> t.accent
        else -> t.dim
    }
    Box(
        modifier.size(size).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = color, modifier = Modifier.size(size * 0.42f)) }
}

/** Back affordance: the one place «نور» keeps a hairline circle. */
@Composable
internal fun BackGlyph(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val t = nur
    Box(
        modifier.size(36.dp).clip(CircleShape).border(1.dp, t.hair, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Outlined.ArrowBack, "رجوع", tint = t.dim, modifier = Modifier.size(15.dp)) }
}

@Composable
internal fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = Color.Unspecified) {
    val t = nur
    val color = if (tint == Color.Unspecified) t.accent else tint
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.46f))
    }
}

/** Primary action: amber hairline frame with amber label, no fill. */
@Composable
internal fun GoldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, height: Dp = 52.dp) {
    val t = nur
    Box(
        modifier.height(height).border(1.dp, t.accent.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (icon != null) Icon(icon, null, tint = t.accent, modifier = Modifier.size(17.dp))
            Text(text, color = t.accent, fontFamily = PlexArabic, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 1.2.sp)
        }
    }
}

/** Secondary action: hairline frame, quiet label. */
@Composable
internal fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val t = nur
    Box(
        modifier.heightIn(min = 44.dp).border(1.dp, t.hair, RoundedCornerShape(2.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (icon != null) Icon(icon, null, tint = t.dim, modifier = Modifier.size(15.dp))
            Text(text, color = t.text, fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 12.sp, letterSpacing = 0.6.sp)
        }
    }
}

/** Tabs: letter-spaced labels with an amber underline when selected. */
@Composable
internal fun PillTab(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val t = nur
    Column(
        modifier.clickable(onClick = onClick).padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(
            text, color = if (selected) t.accent else t.mute,
            fontFamily = PlexArabic, fontWeight = if (selected) FontWeight.Medium else FontWeight.Light,
            fontSize = 12.sp, letterSpacing = 1.sp, maxLines = 1
        )
        Box(Modifier.height(1.dp).fillMaxWidth().background(if (selected) t.accent.copy(alpha = 0.85f) else Color.Transparent))
    }
}

@Composable
internal fun ProgressRing(progress: Float, modifier: Modifier = Modifier, stroke: Dp = 9.dp, color: Color = Nur.Amber, track: Color = Color.White.copy(alpha = 0.14f)) {
    Canvas2(modifier, progress, stroke, color, track)
}

@Composable
private fun Canvas2(modifier: Modifier, progress: Float, stroke: Dp, color: Color, track: Color) {
    androidx.compose.foundation.Canvas(modifier) {
        val s = stroke.toPx()
        val d = size.minDimension - s
        drawArc(
            color = track, startAngle = -90f, sweepAngle = 360f, useCenter = false,
            topLeft = Offset(s / 2f, s / 2f), size = Size(d, d), style = Stroke(s, cap = StrokeCap.Round)
        )
        val sweep = 360f * progress.coerceIn(0f, 1f)
        if (sweep > 0.5f) drawArc(
            color = color, startAngle = -90f, sweepAngle = sweep, useCenter = false,
            topLeft = Offset(s / 2f, s / 2f), size = Size(d, d), style = Stroke(s, cap = StrokeCap.Round)
        )
    }
}

/** Section header: wide letter-spaced amber label on the right, action on the left. */
@Composable
internal fun SectionTitle(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val t = nur
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        if (actionLabel != null && onAction != null) {
            Text(actionLabel, color = t.accent, fontSize = 9.sp, letterSpacing = 1.6.sp,
                fontFamily = PlexArabic, modifier = Modifier.clickable(onClick = onAction).padding(4.dp))
        } else Spacer(Modifier.width(1.dp))
        Text(title, color = t.mute, fontSize = 9.sp, letterSpacing = 3.2.sp, fontFamily = PlexArabic)
    }
}

/** Screen header: Amiri title on the right, back circle on the left, wide label under it. */
@Composable
internal fun Header(title: String, subtitle: String? = null, back: (() -> Unit)? = null) {
    val t = nur
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        if (back != null) BackGlyph(back)
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = t.text, fontFamily = Amiri, fontSize = 24.sp, textAlign = TextAlign.End)
            if (subtitle != null) Text(
                subtitle, color = t.faint, fontSize = 8.5.sp, letterSpacing = 2.2.sp,
                fontFamily = PlexArabic, textAlign = TextAlign.End
            )
        }
    }
}

/** Grid cell: hairline frame, bare amber glyph, Amiri label. */
@Composable
internal fun FeatureTile(title: String, subtitle: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = nur
    Column(
        modifier.heightIn(min = 118.dp).border(1.dp, t.hair, RoundedCornerShape(2.dp)).clickable(onClick = onClick).padding(14.dp),
        horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = t.accent, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(1.dp))
        Text(title, color = t.text, fontFamily = Amiri, fontSize = 17.sp, textAlign = TextAlign.End)
        Text(subtitle, color = t.faint, fontSize = 8.5.sp, letterSpacing = 1.4.sp, fontFamily = PlexArabic, textAlign = TextAlign.End)
    }
}
