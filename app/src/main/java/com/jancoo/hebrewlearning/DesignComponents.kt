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
import androidx.compose.ui.text.font.FontWeight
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
    val dark = referenceDark()
    val shape = RoundedCornerShape(panelCorner)
    val border = if (accent == Color.Unspecified) {
        if (neutral) skyNeutralBorder(dark) else sandstoneBorder(dark)
    } else accent.copy(alpha = .8f)
    Column(modifier.fillMaxWidth()
        .clip(shape)
        .background(if (neutral) androidx.compose.ui.graphics.SolidColor(skyNeutralSurface(dark)) else referenceSurfaceBrush())
        .border(1.dp, border, shape)
        .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
internal fun LessonProgress(index: Int, total: Int, label: String = "Слово", continuous: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    val shape = RoundedCornerShape(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label + " " + (index + 1).coerceAtMost(total) + " из " + total,
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (continuous) {
            Box(Modifier.fillMaxWidth().height(10.dp).clip(shape).background(colors.surfaceVariant)
                .border(1.dp, colors.outline, shape).padding(1.dp)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(((index + 1).toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f))
                    .clip(shape).background(skyAccent(dark)))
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

@Composable
internal fun DesignAnswer(
    label: String, selected: Boolean, correct: Boolean, answered: Boolean,
    showFeedback: Boolean = true, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    val success = showFeedback && answered && correct
    val failure = showFeedback && answered && selected && !correct
    val accent = when {
        success -> if (dark) Color(0xFFA4D66B) else Color(0xFF20864D)
        failure -> if (dark) Color(0xFFFFA0A8) else Color(0xFFBA4156)
        else -> skyAccent(dark)
    }
    val foreground = if (dark && (success || failure)) Color.White else if (success || failure) accent else colors.onSurface
    val base = if (success || failure) lerp(colors.surface, accent, if (dark) 0.14f else 0.10f) else colors.surface
    val shape = RoundedCornerShape(panelCorner)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .clip(shape)
        .background(when {
            dark && success -> androidx.compose.ui.graphics.SolidColor(Color(0xFF344A27))
            dark && failure -> androidx.compose.ui.graphics.SolidColor(Color(0xFF54272B))
            success || failure -> androidx.compose.ui.graphics.SolidColor(base)
            else -> androidx.compose.ui.graphics.SolidColor(skyNeutralSurface(dark))
        })
        .border(1.dp, if (!success && !failure) skyNeutralBorder(dark) else accent.copy(alpha = .8f), shape)
        .selectable(selected = selected, enabled = !answered, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(25.dp).clip(CircleShape)
            .background(if (success || failure) accent else Color.Transparent)
            .border(1.5.dp, accent, CircleShape), contentAlignment = Alignment.Center) {
            if (success || failure) Text(if (success) "✓" else "×",
                color = if (dark) Color(0xFF14253A) else Color.White,
                fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = foreground, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
    }
}

/** Compact tactile one-band difficulty control. */
@Composable
internal fun DifficultyWheel(level: Int, enabled: Boolean, onChange: (Int) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    val current = level.coerceIn(1, 6)
    val currentCallback by rememberUpdatedState(onChange)
    val threshold = with(LocalDensity.current) { 20.dp.toPx() }
    val shape = RoundedCornerShape(panelCorner)
    Column(modifier.width(64.dp)
        .clip(shape)
        .background(skyNeutralSurface(dark))
        .border(1.dp, skyNeutralBorder(dark), shape)
        .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!compact) Text("Сложность", fontSize = 10.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        TextButton(onClick = { onChange(current + 1) }, enabled = enabled && current < 6,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Повысить сложность на один уровень" },
            colors = ButtonDefaults.textButtonColors(contentColor = skyAccent(dark)),
            contentPadding = PaddingValues(0.dp)) { Text("+", fontSize = 25.sp, fontWeight = FontWeight.Bold) }
        val drum = RoundedCornerShape(panelCorner)
        Box(Modifier.width(46.dp).height(if (compact) 38.dp else 62.dp).clip(drum)
            .background(skyAccent(dark))
            .border(1.dp, skyNeutralBorder(dark), drum)
            .semantics { contentDescription = "Сложность " + current + " из 6" }
            .pointerInput(current, enabled, threshold) {
                if (enabled) {
                    var distance = 0f
                    detectVerticalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                        if (distance <= -threshold && current < 6) currentCallback(current + 1)
                        else if (distance >= threshold && current > 1) currentCallback(current - 1)
                    }) { change, dragAmount -> change.consume(); distance += dragAmount }
                }
            }, contentAlignment = Alignment.Center) {
            Column(Modifier.matchParentSize().padding(vertical = 5.dp), verticalArrangement = Arrangement.SpaceBetween) {
                repeat(11) { Box(Modifier.fillMaxWidth().height(1.dp).background((if (dark) Color.Black else Color.White).copy(alpha = 0.10f))) }
            }
            Text(current.toString(), fontSize = 27.sp, fontWeight = FontWeight.Bold, color = if (dark) skyPromptInk else Color.White)
        }
        TextButton(onClick = { onChange(current - 1) }, enabled = enabled && current > 1,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Понизить сложность на один уровень" },
            colors = ButtonDefaults.textButtonColors(contentColor = skyAccent(dark)),
            contentPadding = PaddingValues(0.dp)) { Text("−", fontSize = 25.sp, fontWeight = FontWeight.Bold) }
        if (!compact) Text("из 6", fontSize = 11.sp, color = colors.onSurfaceVariant)
    }
}
