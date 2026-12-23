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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign

import com.jancoo.hebrewlearning.adaptive.ChapterProgress

/** Only the scenery is shaded. Content and controls are composed above it. */
@Composable
internal fun JerusalemBackdrop(modifier: Modifier = Modifier, route: Boolean = false, showFoliage: Boolean = true) {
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
                    .48f to Color(0xA418191B), .80f to Color(0x5018191B), 1f to Color(0xD618191B))))
            }
        } else {
            Image(painterResource(R.drawable.heb_jerusalem_dusk), null,
                Modifier.fillMaxWidth().align(Alignment.BottomCenter).fillMaxHeight(.48f), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                colors.background.copy(alpha = .97f), colors.background.copy(alpha = .85f), colors.background.copy(alpha = .68f)))))
        }
        if (showFoliage) ReferenceFoliage(Modifier.align(Alignment.TopStart))
    }
}

@Composable
internal fun JourneyHeader(band: Int?, onSettings: () -> Unit, onDifficulty: (() -> Unit)? = null, chapter: ChapterProgress? = null) {
    val colors = MaterialTheme.colorScheme
    val dark = referenceDark()
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("Мой путь в иврите", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Normal, textAlign = TextAlign.Center)
        val shape = RoundedCornerShape(panelCorner)
        Row(Modifier.background(skyNeutralSurface(dark))
            .openCorner(skyAccent(dark), 1f).semantics { contentDescription = "Ручная регулировка сложности" }
            .clickable(role = Role.Button, onClick = onDifficulty ?: onSettings)
            .heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("🏆", fontSize = 19.sp)
            Text(if (band == null) "Сложность —" else "Сложность " + band + " из 6",
                color = skyAccent(dark), fontWeight = FontWeight.Normal)
            Text("›", color = colors.onSurface, fontSize = 23.sp)
        }
        JourneyChapterScale(chapter)
    }
}

/** Measured chapter progress, independent of self-assessed ulpan level. */
@Composable
internal fun JourneyChapterScale(chapter: ChapterProgress?) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val percent = chapter?.percent
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "Прогресс до следующей главы" },
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(when {
                chapter == null -> "Следующая глава истории"
                chapter.nextEpisode == null -> "Все главы открыты"
                else -> "Следующая глава: " + chapter.nextEpisode + " из 5"
            }, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(if (percent == null) "—" else "$percent%", color = colors.primary, fontWeight = FontWeight.Normal)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(shape).background(colors.surfaceVariant)
            .border(1.dp, colors.outline, shape).padding(1.dp)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((percent ?: 0) / 100f).clip(shape).background(colors.primary))
        }
    }
}

/** Owner-approved route art. Fixed stage names/statuses are part of the illustrations.
 * The hit areas and accessible names are live; no dynamic user data is baked into this asset.
 * Never overlay a scrim, retouch, or redraw the stone path or its lights.
 */
@Composable
internal fun JourneyScene(onWords: () -> Unit, startEnabled: Boolean = true, dictionaryAction: Boolean = false) {
    val dark = referenceDark()
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (!dark || fontScale > 1.15f || maxWidth < 280.dp) {
            LegacyJourneyScene(onWords, startEnabled, dictionaryAction)
        } else {
            val w = maxWidth
            val h = w * (845f / 941f)
            Box(Modifier.fillMaxWidth().height(h).testTag("learning-route")) {
                Image(painterResource(R.drawable.heb_r8_journey), null, Modifier.matchParentSize(),
                    contentScale = ContentScale.FillBounds)
                ArtworkStage("Живой диалог", "Скоро в следующих версиях",
                    Modifier.offset(x = w * .50f, y = h * .015f).width(w * .46f).height(h * .33f))
                ArtworkStage("Фразы", "Скоро в следующих версиях",
                    Modifier.offset(x = w * .19f, y = h * .31f).width(w * .45f).height(h * .31f))
                ArtworkStage("Слова", if (dictionaryAction) "Открыть изученные слова" else "Активный этап",
                    Modifier.offset(x = w * .075f, y = h * .62f).width(w * .40f).height(h * .33f),
                    if (dictionaryAction) onWords else null)
                // Preserve the approved art and place the compact control beside the cards.
                if (!dictionaryAction) JourneyStartButton(onWords, startEnabled,
                    Modifier.offset(x = w * .47f, y = h * .645f).width(w * .32f))
            }
        }
    }
}

/** Accessible fallback for the statistics route, never a lesson launch. */
@Composable
internal fun ProgressJourneyScene(onWords: () -> Unit) {
    JourneyScene(onWords, startEnabled = false, dictionaryAction = true)
}

/** The only primary learning action, with the stage-one cyan accent and shared theme. */
@Composable
private fun JourneyStartButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    val dark = referenceDark()
    val shape = RoundedCornerShape(panelCorner)
    val accent = Color(0xFF63D9F7)
    val base = modifier.testTag("journey-start").heightIn(min = 48.dp)
    val styled = if (dark && enabled) base.referenceGlow(accent, 24.dp, .65f)
        .shadow(5.dp, shape, clip = false, ambientColor = accent, spotColor = accent)
        .clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF185C86), Color(0xFF123C58))))
        .openCorner(accent, 1f)
        else base
    Button(onClick = onClick, enabled = enabled, modifier = styled, shape = shape,
        colors = if (dark && enabled) ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White)
            else ButtonDefaults.buttonColors(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
        Text("Обучение", style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center, fontWeight = FontWeight.Normal)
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
private fun LegacyJourneyScene(onWords: () -> Unit, startEnabled: Boolean, dictionaryAction: Boolean = false) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.2f
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().testTag("learning-route").clip(shape).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.48f), shape)) {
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
            if (!dictionaryAction) JourneyStartButton(onWords, startEnabled, Modifier.align(Alignment.Start).widthIn(min = 96.dp, max = 128.dp))
            JourneyStage("Слова", "מילים", "Активный этап", Color(0xFF63B9DF),
                Modifier.align(Alignment.Start).fillMaxWidth(0.77f),
                if (dictionaryAction) onWords else null,
                actionLabel = if (dictionaryAction) "Открыть изученные слова" else "", activeStage = true)
        }
    }
}

@Composable
private fun JourneyStage(title: String, hebrew: String, detail: String, accent: Color, modifier: Modifier,
                         onClick: (() -> Unit)?, actionLabel: String = "", activeStage: Boolean = onClick != null) {
    val shape = RoundedCornerShape(panelCorner)
    val active = activeStage
    val click = if (onClick != null) Modifier.semantics { contentDescription = actionLabel }.clickable(role = Role.Button) { onClick?.invoke() } else Modifier
    Column(modifier.shadow(7.dp, shape, clip = false, ambientColor = accent.copy(alpha = 0.4f), spotColor = accent.copy(alpha = 0.5f))
        .clip(shape).background(Brush.verticalGradient(if (active) listOf(Color(0xFF245D75), Color(0xFF173542))
            else listOf(Color(0xFF424344), Color(0xFF272829))))
        .openCorner(accent.copy(alpha = if (active) 0.95f else 0.60f), 1f)
        .then(click).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.weight(1f), color = Color(0xFFF0F0F0), fontWeight = FontWeight.Normal, style = MaterialTheme.typography.titleMedium)
            Text(if (active) "›" else "🔒", color = accent, fontSize = 18.sp)
        }
        HebrewText(hebrew, Modifier.fillMaxWidth(), 23, Color(0xFFF0F0F0))
        Text(detail, color = Color(0xFFDDDEDF), style = MaterialTheme.typography.labelSmall)
    }
}
