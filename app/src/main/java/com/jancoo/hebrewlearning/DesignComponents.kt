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
    accent: Color = MaterialTheme.colorScheme.primary,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    val shape = RoundedCornerShape(20.dp)
    val top = if (dark) lerp(colors.surface, Color.White, 0.09f) else lerp(colors.surface, accent, 0.035f)
    Column(modifier.fillMaxWidth()
        .shadow(if (dark) 7.dp else 5.dp, shape, clip = false,
            ambientColor = accent.copy(alpha = if (dark) 0.32f else 0.16f),
            spotColor = accent.copy(alpha = if (dark) 0.36f else 0.20f))
        .clip(shape)
        .background(if (dark) referenceSurfaceBrush(accent) else Brush.verticalGradient(listOf(top, colors.surface)))
        .border(1.dp, if (dark) Color(0xFF929A9F) else accent.copy(alpha = 0.13f), shape)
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
                    .clip(shape).background(Brush.verticalGradient(listOf(if (dark) Color(0xFFA4F6FF) else colors.primary, if (dark) Color(0xFF00A4D5) else colors.primary))))
            }
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(total.coerceIn(1, 10)) { i ->
                val active = i <= index
                Box(Modifier.weight(1f).height(7.dp)
                    .shadow(if (dark && active) 3.dp else 0.dp, shape, clip = false,
                        spotColor = colors.primary, ambientColor = colors.primary)
                    .clip(shape)
                    .background(if (active) Brush.verticalGradient(listOf(colors.primary, lerp(colors.primary, Color(0xFF206DE1), 0.35f)))
                        else Brush.verticalGradient(listOf(colors.surfaceVariant, colors.surfaceVariant))))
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
        else -> colors.primary
    }
    val foreground = if (dark && (success || failure)) Color.White else if (success || failure) accent else colors.onSurface
    val base = if (success || failure) lerp(colors.surface, accent, if (dark) 0.14f else 0.10f) else colors.surface
    val shape = RoundedCornerShape(17.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .then(if (dark && success) Modifier.referenceGlow(Color(0xFFA8F43A), 17.dp, .8f) else Modifier)
        .shadow(if (dark && (success || failure)) 6.dp else 3.dp, shape, clip = false,
            ambientColor = accent.copy(alpha = 0.25f), spotColor = accent.copy(alpha = 0.32f))
        .clip(shape)
        .background(when {
            dark && success -> Brush.verticalGradient(listOf(Color(0xFF99DB1F), Color(0xFF519B06), Color(0xFF265C03)))
            dark && failure -> Brush.verticalGradient(listOf(Color(0xFF914247), Color(0xFF54272B)))
            dark -> referenceSurfaceBrush()
            else -> Brush.verticalGradient(listOf(lerp(base, accent, .06f), base))
        })
        .border(1.dp, if (dark && !success && !failure) Color(0xFF727477) else accent.copy(alpha = if (success || failure) 0.8f else 0.23f), shape)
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
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.width(64.dp)
        .shadow(5.dp, shape, clip = false, ambientColor = colors.primary.copy(alpha = 0.3f),
            spotColor = colors.primary.copy(alpha = 0.4f))
        .clip(shape)
        .background(referenceSurfaceBrush())
        .border(1.dp, colors.primary.copy(alpha = 0.55f), shape)
        .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!compact) Text("Сложность", fontSize = 10.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        TextButton(onClick = { onChange(current + 1) }, enabled = enabled && current < 6,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Повысить сложность на один уровень" },
            contentPadding = PaddingValues(0.dp)) { Text("+", fontSize = 25.sp, fontWeight = FontWeight.Bold) }
        val drum = RoundedCornerShape(8.dp)
        Box(Modifier.width(46.dp).height(if (compact) 38.dp else 62.dp).clip(drum)
            .background(Brush.verticalGradient(listOf(Color(0xFF0E3767), Color(0xFF247BCF), Color(0xFF0C2D57))))
            .border(1.dp, colors.primary.copy(alpha = if (dark) 0.8f else 0.4f), drum)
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
                repeat(11) { Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f))) }
            }
            Text(current.toString(), fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        TextButton(onClick = { onChange(current - 1) }, enabled = enabled && current > 1,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Понизить сложность на один уровень" },
            contentPadding = PaddingValues(0.dp)) { Text("−", fontSize = 25.sp, fontWeight = FontWeight.Bold) }
        if (!compact) Text("из 6", fontSize = 11.sp, color = colors.onSurfaceVariant)
    }
}
