package com.jancoo.hebrewlearning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun DesignPanel(
    modifier: Modifier = Modifier,
    accent: Color = Color.Unspecified,
    neutral: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    LayeredPanel(modifier.fillMaxWidth(), backing = if (accent == Color.Unspecified) layerBlueBack else accent,
        depth = 5.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
internal fun LessonProgress(index: Int, total: Int, label: String = "Слово", continuous: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    val shape = RoundedCornerShape(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        UiText(label + " " + (index + 1).coerceAtMost(total) + " из " + total,
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Normal)
        if (continuous) {
            Box(Modifier.fillMaxWidth().height(4.dp).background(colors.surfaceVariant)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(((index + 1).toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f))
                    .background(skyAccent(dark)))
            }
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(total.coerceIn(1, 10)) { i ->
                val active = i <= index
                Box(Modifier.weight(1f).height(7.dp)
                    .shadow(if (dark && active) 3.dp else 0.dp, shape, clip = false,
                        spotColor = skyAccent(dark), ambientColor = skyAccent(dark))
                    .clip(shape)
                    .background(if (active) skyAccent(dark) else colors.surfaceVariant))
            }
        }
    }
}

/** An open upper-left corner, with the horizontal accent fading unobtrusively. */
internal fun Modifier.openCorner(accent: Color, leftFraction: Float = .75f): Modifier = drawBehind {
    val x = 1.dp.toPx()
    val y = 1.dp.toPx()
    val radius = panelCorner.toPx().coerceAtMost(minOf(size.width, size.height) / 3)
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(x, (size.height * leftFraction).coerceAtLeast(radius))
        lineTo(x, radius)
        quadraticBezierTo(x, y, radius, y)
    }
    drawPath(path, accent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()))
    drawLine(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = .30f))),
        Offset(radius, y), Offset((size.width - radius).coerceAtLeast(radius), y), strokeWidth = 1.4.dp.toPx())
}

internal fun answerSky(dark: Boolean) = if (dark) Color(0xFF55B2FA) else Color(0xFF19599D)
internal fun answerGold(dark: Boolean) = if (dark) Color(0xFFEBAD4D) else Color(0xFF8C5A0B)

@Composable
internal fun DesignAnswer(
    label: String, selected: Boolean, correct: Boolean, answered: Boolean,
    showFeedback: Boolean = true, onClick: () -> Unit,
) {
    val success = showFeedback && answered && correct
    val failure = showFeedback && answered && selected && !correct
    val ink = when {
        success -> Color(0xFF164D2A)
        failure -> Color(0xFF7F1C2D)
        else -> layerInk
    }
    val surface = when {
        success -> Color(0xFFCCEDBD)
        failure -> Color(0xFFF7D0D3)
        else -> null
    }
    val backing = when {
        success -> Color(0xFF65BB4F)
        failure -> Color(0xFFCA5B68)
        else -> layerBlueBack
    }
    LayeredPanel(Modifier.fillMaxWidth().padding(horizontal = 4.dp), backing = backing,
        surface = surface, mark = !success && !failure,
        frontModifier = Modifier.selectable(selected = selected, enabled = !answered,
            role = Role.RadioButton, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, color = ink, fontSize = 23.sp, fontWeight = FontWeight.Normal,
                fontFamily = if (label.any { it in '\u0590'..'\u05FF' }) FontFamily.Default else russianUiFont,
                lineHeight = 29.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            if (success || failure) Text(if (success) "✓" else "×", color = ink, fontSize = 22.sp)
        }
    }
}

/** Compact assessment counter; distinct from the lesson progress strip. */
@Composable
internal fun AssessmentProgress(index: Int, total: Int) {
    val dark = referenceDark()
    val count = (index + 1).coerceAtMost(total)
    Row(Modifier.fillMaxWidth().heightIn(min = 38.dp).openCorner(skyAccent(dark), 1f)
        .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        UiText(buildAnnotatedString {
            append("ВОПРОС ")
            withStyle(SpanStyle(color = answerSky(dark), fontSize = 16.sp)) { append(count.toString().padStart(2, '0')) }
            append(" / " + total.toString().padStart(2, '0'))
        }, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val segments = total.coerceIn(1, 10)
            val completed = kotlin.math.ceil(count.toFloat() * segments / total.coerceAtLeast(1)).toInt()
            repeat(segments) { i ->
                Box(Modifier.weight(1f).height(3.dp).background(
                    if (i < completed) skyAccent(dark) else MaterialTheme.colorScheme.surfaceVariant))
            }
        }
    }
}

/** Compact horizontal difficulty control. Hidden swipe action remains available for old installations. */
@Composable
internal fun DifficultyWheel(level: Int, enabled: Boolean, onChange: (Int) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val dark = referenceDark()
    val current = courseLevelForBand(level)
    fun bandFor(target: Int) = courseBandForLevelChange(level, target)
    val currentCallback by rememberUpdatedState(onChange)
    val threshold = with(LocalDensity.current) { 20.dp.toPx() }
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        UiText(if (compact) "Сложность следующего урока" else "Сложность", Modifier.weight(1f),
            fontSize = 12.sp, color = colors.onSurfaceVariant)
        Box(Modifier.width(53.dp).height(48.dp)
            .semantics { contentDescription = "Сложность " + current + " из 3" }
            .pointerInput(level, enabled, threshold) {
                if (enabled) {
                    var distance = 0f
                    detectVerticalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                        if (distance <= -threshold && current < 3) currentCallback(bandFor(current + 1))
                        else if (distance >= threshold && current > 1) currentCallback(bandFor(current - 1))
                    }) { change, dragAmount -> change.consume(); distance += dragAmount }
                }
            }, contentAlignment = Alignment.Center) {
            UiText("$current / 3", fontSize = 14.sp, color = answerSky(dark), fontWeight = FontWeight.Normal)
        }
        TextButton(onClick = { onChange(bandFor(current - 1)) }, enabled = enabled && current > 1,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Понизить сложность на один уровень" },
            colors = ButtonDefaults.textButtonColors(contentColor = answerGold(dark)),
            contentPadding = PaddingValues(0.dp)) { UiText("−", fontSize = 24.sp, fontWeight = FontWeight.Normal) }
        TextButton(onClick = { onChange(bandFor(current + 1)) }, enabled = enabled && current < 3,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Повысить сложность на один уровень" },
            colors = ButtonDefaults.textButtonColors(contentColor = answerGold(dark)),
            contentPadding = PaddingValues(0.dp)) { UiText("+", fontSize = 24.sp, fontWeight = FontWeight.Normal) }
    }
}
