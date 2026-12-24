package com.jancoo.hebrewlearning

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/** Approved 24 December preview: darker top, low transition and a light (not white) foot. */
internal val gradientStops = arrayOf(
    0f to Color(0xFF23272C), .30f to Color(0xFF363B40),
    .52f to Color(0xFF777C81), .64f to Color(0xFFA4A8AC),
    .87f to Color(0xFFB9BDC1), 1f to Color(0xFFC2C6CA)
)
internal val gradientRelatedSurface = Color(0xFFCDD0D3)
internal val gradientPronounceSurface = Color(0xFFCFD2D6)
internal val gradientInkDark = Color(0xFF18232A)
internal val gradientInkLight = Color(0xFFF7F8FA)
internal val LocalGradientHeight = compositionLocalOf { 0f }
internal val LocalHomeGraphite = compositionLocalOf { false }
private val LocalGradientSurface = compositionLocalOf { Color.Unspecified }

internal fun gradientColorAt(fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    for (i in 1 until gradientStops.size) {
        val (end, right) = gradientStops[i]
        val (start, left) = gradientStops[i - 1]
        if (f <= end) return lerp(left, right, (f - start) / (end - start))
    }
    return gradientStops.last().second
}

internal fun contrastRatio(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
}

/** Hold hue for an accent, darkening or lightening only as required for readability. */
internal fun gradientContrastInk(preferred: Color, background: Color): Color {
    if (preferred == Color.Transparent) return preferred
    val darkChoice = contrastRatio(gradientInkDark, background)
    val lightChoice = contrastRatio(gradientInkLight, background)
    val dark = darkChoice >= lightChoice
    val alternate = if (dark) Color.Black else Color.White
    val neutral = maxOf(preferred.red, preferred.green, preferred.blue) -
        minOf(preferred.red, preferred.green, preferred.blue) < .13f
    val source = if (neutral) (if (dark) gradientInkDark else gradientInkLight) else preferred.copy(alpha = 1f)
    if (contrastRatio(source, background) >= 4.5f) return source.copy(alpha = preferred.alpha)
    for (step in 1..20) {
        val candidate = lerp(source, alternate, step / 20f)
        if (contrastRatio(candidate, background) >= 4.5f) return candidate.copy(alpha = preferred.alpha)
    }
    // Mid-tone backgrounds can have an accessible ink only on the opposite extreme.
    val best = if (contrastRatio(Color.Black, background) >= contrastRatio(Color.White, background)) Color.Black else Color.White
    return best.copy(alpha = preferred.alpha)
}

@Composable
internal fun GradientEnvironment(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = with(LocalDensity.current) { maxHeight.toPx() }
        CompositionLocalProvider(LocalGradientHeight provides height) { content() }
    }
}

@Composable
internal fun GradientBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.background(Brush.verticalGradient(*gradientStops)))
}

/** Filled surfaces have a fixed ink policy even when a scrolling row crosses the page gradient. */
@Composable
internal fun OnGradientSurface(surface: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalGradientSurface provides surface) { content() }
}

@Composable
internal fun gradientTextBackdrop(modifier: Modifier): Pair<Modifier, Color> {
    val height = LocalGradientHeight.current
    val fixed = LocalGradientSurface.current
    val home = LocalHomeGraphite.current
    if (fixed != Color.Unspecified) return modifier to fixed
    if (home) return modifier to homeGraphite
    if (height <= 0f) return modifier to Color.Unspecified
    var y by remember { mutableFloatStateOf(0f) }
    return modifier.onGloballyPositioned { layout ->
        y = (layout.positionInRoot().y + layout.size.height / 2f) / height
    } to gradientColorAt(y)
}

@Composable
private fun gradientTextStyle(style: TextStyle, backdrop: Color): TextStyle {
    if (backdrop == Color.Unspecified || style.shadow != null) return style
    val density = LocalDensity.current
    val offset = with(density) { 1.dp.toPx() }
    val blur = with(density) { .82.dp.toPx() }
    return style.copy(shadow = Shadow(Color.Black.copy(alpha = if (backdrop.luminance() < .20f) .36f else .23f),
        Offset(0f, offset), blur))
}

@Composable
internal fun UiText(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified, fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null, fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1, onTextLayout: (TextLayoutResult) -> Unit = {}, style: TextStyle = LocalTextStyle.current,
) {
    val (tracked, background) = gradientTextBackdrop(modifier)
    val requested = when {
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> LocalContentColor.current
    }
    val actual = if (background == Color.Unspecified) color else gradientContrastInk(requested, background)
    Text(text, tracked, color = actual, fontSize = fontSize, fontStyle = fontStyle, fontWeight = fontWeight,
        fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration, textAlign = textAlign,
        lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines,
        onTextLayout = onTextLayout, style = gradientTextStyle(style, background))
}

@Composable
internal fun UiText(
    text: AnnotatedString, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified, fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null, fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1, onTextLayout: (TextLayoutResult) -> Unit = {}, style: TextStyle = LocalTextStyle.current,
) {
    val (tracked, background) = gradientTextBackdrop(modifier)
    val requested = when {
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> LocalContentColor.current
    }
    val actual = if (background == Color.Unspecified) color else gradientContrastInk(requested, background)
    Text(text, tracked, color = actual, fontSize = fontSize, fontStyle = fontStyle, fontWeight = fontWeight,
        fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration, textAlign = textAlign,
        lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines,
        onTextLayout = onTextLayout, style = gradientTextStyle(style, background))
}
