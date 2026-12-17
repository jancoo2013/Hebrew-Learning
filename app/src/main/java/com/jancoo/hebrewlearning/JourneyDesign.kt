package com.jancoo.hebrewlearning

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign

internal val journeyLetters = listOf("א", "ב", "ג", "ד")

/** Only the scenery is shaded. Content and controls are composed above it. */
@Composable
internal fun JerusalemBackdrop(modifier: Modifier = Modifier, route: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    Box(modifier.background(colors.background)) {
        if (dark) {
            // A single image and a matching opaque-to-transparent scrim, never
            // two hard-edged rectangular landscapes. The route artwork is separate.
            Box(Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                .fillMaxHeight(if (route) 1f else .60f)) {
                Image(painterResource(R.drawable.heb_r8_city), null,
                    Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Color(0xFF18191B), .18f to Color(0xE618191B),
                    .48f to Color(0x7518191B), 1f to Color(0x3318191B))))
            }
        } else {
            Image(painterResource(R.drawable.heb_jerusalem_dusk), null,
                Modifier.fillMaxWidth().align(Alignment.BottomCenter).fillMaxHeight(.48f), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                colors.background.copy(alpha = .97f), colors.background.copy(alpha = .85f), colors.background.copy(alpha = .68f)))))
        }
        ReferenceFoliage(Modifier.align(Alignment.TopStart))
    }
}

@Composable
internal fun JourneyHeader(band: Int?, onSettings: () -> Unit, onDifficulty: (() -> Unit)? = null, selfAssessment: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val dark = referenceDark()
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("Мой путь в иврите", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        val shape = RoundedCornerShape(28.dp)
        Row(Modifier.clip(shape).background(referenceSurfaceBrush())
            .border(1.dp, colors.outline, shape).semantics { contentDescription = "Ручная регулировка сложности" }
            .clickable(role = Role.Button, onClick = onDifficulty ?: onSettings)
            .heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("🏆", fontSize = 19.sp)
            Text(if (band == null) "Сложность —" else "Сложность " + band + " из 6",
                color = if (dark) Color(0xFFFFD237) else colors.primary, fontWeight = FontWeight.Bold)
            Text("›", color = colors.onSurface, fontSize = 23.sp)
        }
        JourneyLevelScale(selfAssessment)
    }
}

/** Four declared language levels; independent of task difficulty and mastery. */
@Composable
internal fun JourneyLevelScale(selfAssessment: Int?) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    val current = selfAssessment?.takeIf { it in 1..4 } ?: 0
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth().semantics { contentDescription = if (current == 0) "Самооценка уровня не указана" else "Самооценка: " + AdaptivePlacement.labels[current] },
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (current == 0) "Самооценка: не указана" else "Самооценка: " + AdaptivePlacement.labels[current],
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Row(Modifier.fillMaxWidth()) {
            journeyLetters.forEachIndexed { i, letter ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(letter, color = if (i + 1 == current) colors.primary else colors.onSurfaceVariant,
                        fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.width(1.dp).height(5.dp).background(colors.outline))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(10.dp)
            .shadow(if (dark && current > 0) 5.dp else 0.dp, shape, clip = false,
                ambientColor = colors.primary, spotColor = colors.primary)
            .clip(shape).background(colors.surfaceVariant)
            .border(1.dp, colors.outline, shape).padding(1.dp)) {
            // Highlight the selected declaration only: a continuous filled
            // progress bar would falsely suggest measured language proficiency.
            Row(Modifier.fillMaxSize()) {
                repeat(4) { index ->
                    Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 1.dp)
                        .clip(shape).background(if (current == index + 1) colors.primary else Color.Transparent))
                }
            }
        }
    }
}

/** Owner-approved route art. Fixed stage names/statuses are part of the illustrations.
 * The hit areas and accessible names are live; no dynamic user data is baked into this asset.
 * Never overlay a scrim, retouch, or redraw the stone path or its lights.
 */
@Composable
internal fun JourneyScene(onWords: () -> Unit, wordsActionLabel: String = "Слова — открыть категории") {
    val dark = referenceDark()
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (!dark || fontScale > 1.15f || maxWidth < 280.dp) {
            LegacyJourneyScene(onWords, wordsActionLabel)
        } else {
            val w = maxWidth
            val h = w * (845f / 941f)
            Box(Modifier.fillMaxWidth().height(h)) {
                Image(painterResource(R.drawable.heb_r8_journey), null, Modifier.matchParentSize(),
                    contentScale = ContentScale.FillBounds)
                ArtworkStage("Живой диалог", "Скоро в следующих версиях",
                    Modifier.offset(x = w * .50f, y = h * .015f).width(w * .46f).height(h * .33f))
                ArtworkStage("Фразы", "Скоро в следующих версиях",
                    Modifier.offset(x = w * .19f, y = h * .31f).width(w * .45f).height(h * .31f))
                ArtworkStage("Слова", wordsActionLabel,
                    Modifier.offset(x = w * .075f, y = h * .62f).width(w * .40f).height(h * .33f), onWords)
            }
        }
    }
}

/** Accessible hit region over unmodified illustration. Locked stages have no action. */
@Composable
internal fun ArtworkStage(title: String, description: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val semantics = Modifier.semantics {
        text = AnnotatedString(title)
        contentDescription = description
    }
    val action = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Box(modifier.then(semantics).then(action))
}

@Composable
private fun LegacyJourneyScene(onWords: () -> Unit, wordsActionLabel: String) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.2f
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().clip(shape).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.48f), shape)) {
        JerusalemBackdrop(Modifier.matchParentSize(), route = true)
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val route = Path().apply {
                moveTo(w * 0.20f, h * 0.91f)
                cubicTo(w * 0.95f, h * 0.78f, w * 0.90f, h * 0.65f, w * 0.50f, h * 0.57f)
                cubicTo(w * 0.08f, h * 0.47f, w * 0.22f, h * 0.33f, w * 0.77f, h * 0.16f)
            }
            val baseWidth = 38.dp.toPx()
            drawPath(route, Color(0xFF362E26), style = Stroke(baseWidth + 6.dp.toPx(), cap = StrokeCap.Round))
            drawPath(route, Color(0xFF7D6850), style = Stroke(baseWidth, cap = StrokeCap.Round))
            drawPath(route, Color(0xFFD1AB72), style = Stroke(baseWidth - 5.dp.toPx(), cap = StrokeCap.Round))
            drawPath(route, Color(0xFF9F815C), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            val lights = listOf(.31f to .87f,.46f to .83f,.62f to .78f,.73f to .73f,.74f to .68f,.67f to .63f,
                .47f to .56f,.34f to .52f,.27f to .46f,.31f to .39f,.40f to .33f,.55f to .25f,.66f to .21f)
            lights.forEachIndexed { i, (x,y) ->
                val p = Offset(w*x,h*y)
                val tint = if (i < 5) Color(0xFF83D8E6) else Color(0xFFF0C878)
                drawCircle(tint.copy(alpha = 0.26f), 7.dp.toPx(), p)
                drawCircle(tint, 3.dp.toPx(), p)
            }
        }
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            JourneyStage("Живой диалог", "שיחה", "Скоро в следующих версиях", Color(0xFFB6A06C),
                Modifier.align(Alignment.End).fillMaxWidth(0.77f), null)
            JourneyStage("Фразы", "משפטים", "Скоро в следующих версиях", Color(0xFF85B66A),
                Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.77f), null)
            JourneyStage("Слова", "מילים", "Активный этап", Color(0xFF63B9DF),
                Modifier.align(Alignment.Start).fillMaxWidth(0.77f), onWords, wordsActionLabel)
        }
    }
}

@Composable
private fun JourneyStage(title: String, hebrew: String, detail: String, accent: Color, modifier: Modifier,
                         onClick: (() -> Unit)?, actionLabel: String = "") {
    val shape = RoundedCornerShape(21.dp)
    val active = onClick != null
    val click = if (active) Modifier.semantics { contentDescription = actionLabel }.clickable(role = Role.Button) { onClick?.invoke() } else Modifier
    Column(modifier.shadow(7.dp, shape, clip = false, ambientColor = accent.copy(alpha = 0.4f), spotColor = accent.copy(alpha = 0.5f))
        .clip(shape).background(Brush.verticalGradient(if (active) listOf(Color(0xFF245D75), Color(0xFF173542))
            else listOf(Color(0xFF424344), Color(0xFF272829))))
        .border(1.3.dp, accent.copy(alpha = if (active) 0.95f else 0.60f), shape)
        .then(click).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.weight(1f), color = Color(0xFFF0F0F0), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(if (active) "›" else "🔒", color = accent, fontSize = 18.sp)
        }
        HebrewText(hebrew, Modifier.fillMaxWidth(), 23, Color(0xFFF0F0F0))
        Text(detail, color = Color(0xFFDDDEDF), style = MaterialTheme.typography.labelSmall)
    }
}
