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

/** One continuous, approved neutral gradient. The journey art remains a separate content illustration. */
@Composable
internal fun JerusalemBackdrop(modifier: Modifier = Modifier, route: Boolean = false, showFoliage: Boolean = false) {
    GradientBackdrop(modifier)
}

@Composable
internal fun JourneyHeader(band: Int?, onSettings: () -> Unit, onDifficulty: (() -> Unit)? = null, chapter: ChapterProgress? = null) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth()) {
            UiText("Мой путь в иврите", Modifier.fillMaxWidth().padding(horizontal = 40.dp), color = Color.White,
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal, textAlign = TextAlign.Center)
            IconButton(onClick = onSettings, modifier = Modifier.align(Alignment.CenterEnd).size(40.dp)) {
                Icon(painterResource(R.drawable.heb_nav_settings), contentDescription = "Настройки",
                    tint = Color.Unspecified, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(26.dp))
        LayeredPanel(Modifier.fillMaxWidth().testTag("layered-home-progress"), blue = true, corner = 10.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth().semantics { contentDescription = "Ручная регулировка сложности" }
                    .clickable(role = Role.Button, onClick = onDifficulty ?: onSettings)
                    .heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    UiText("Сложность", Modifier.weight(1f), fontSize = 19.sp, color = Color.White)
                    Text(if (band == null) "—" else "${courseLevelForBand(band)} из 3", fontSize = 21.sp, color = layerGold)
                    Text(" ›", fontSize = 23.sp, color = layerGold)
                }
                JourneyChapterScale(chapter, onBlue = true)
            }
        }
    }
}

/** Measured chapter progress, independent of self-assessed ulpan level. */
@Composable
internal fun JourneyChapterScale(chapter: ChapterProgress?, onBlue: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val percent = chapter?.percent
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "Прогресс до следующей главы" },
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            UiText(when {
                chapter == null -> "Следующая глава истории"
                chapter.nextEpisode == null -> "Все главы открыты"
                else -> "Следующая глава: " + chapter.nextEpisode + " из 5"
            }, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = if (onBlue) Color(0xFFE7F4FA) else colors.onSurfaceVariant)
            UiText(if (percent == null) "—" else "$percent%", color = if (onBlue) layerGold else colors.primary, fontWeight = FontWeight.Normal)
        }
        Box(Modifier.fillMaxWidth().height(5.dp).clip(shape).background(if (onBlue) Color(0xFF426DAB) else colors.surfaceVariant)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((percent ?: 0) / 100f).clip(shape).background(if (onBlue) layerGold else colors.primary))
        }
    }
}

/** Three real stages; the locked sections never acquire a click action. */
@Composable
internal fun JourneyScene(onWords: () -> Unit, startEnabled: Boolean = true, dictionaryAction: Boolean = false) {
    Box(Modifier.fillMaxWidth().testTag("learning-route")) {
        Canvas(Modifier.matchParentSize()) {
            val x = 4.dp.toPx()
            val route = Path().apply {
                moveTo(x+8.dp.toPx(), 4.dp.toPx())
                quadraticBezierTo(-x, size.height*.2f, x+8.dp.toPx(), size.height*.34f)
                quadraticBezierTo(-x, size.height*.48f, x+8.dp.toPx(), size.height*.62f)
                quadraticBezierTo(-x, size.height*.73f, x+8.dp.toPx(), size.height*.80f)
            }
            drawPath(route, layerGoldEdge, style = Stroke(width = 1.6.dp.toPx(),
                cap = StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx()))))
        }
        Column(Modifier.fillMaxWidth().padding(start = 9.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            LayeredJourneyStage("Слова", "מילים",
                if (dictionaryAction) "Открыть изученные слова" else "Доступно сейчас",
                Color(0xFF216BC0), layerBlueBack, R.drawable.ic_layered_words,
                active = true, onClick = if (dictionaryAction) onWords else null)
            LayeredJourneyStage("Фразы", "משפטים", "Скоро в следующих версиях",
                Color(0xFF497C61), Color(0xFF739A7F), R.drawable.ic_layered_phrases)
            LayeredJourneyStage("Живой диалог", "שיחה", "Скоро в следующих версиях",
                Color(0xFF9C6B22), Color(0xFFBB9450), R.drawable.ic_layered_dialog)
            if (!dictionaryAction) {
                Spacer(Modifier.height(3.dp))
                JourneyStartButton(onWords, startEnabled, Modifier.fillMaxWidth(.72f))
            }
        }
    }
}

@Composable
private fun LayeredJourneyStage(title: String, hebrew: String, detail: String, ink: Color, backing: Color,
    icon: Int, active: Boolean = false, onClick: (() -> Unit)? = null) {
    LayeredPanel(Modifier.fillMaxWidth(), backing = backing, depth = 6.dp,
        frontModifier = if (onClick != null) Modifier.semantics { contentDescription = detail }
            .clickable(role = Role.Button, onClick = onClick) else Modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 63.dp).padding(start = 13.dp, end = 12.dp, top = 12.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(icon), null, modifier = Modifier.size(32.dp), tint = ink)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 19.sp, fontWeight = FontWeight.Normal, color = Color(0xFF344953))
                Text(detail, fontSize = 12.sp, lineHeight = 14.sp,
                    color = if (active) Color(0xFF36734C) else Color(0xFF56666F))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(hebrew, color = ink, fontSize = 17.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Default)
                if (active) Text("✓", color = Color(0xFF389A44), fontSize = 14.sp)
                else Icon(painterResource(R.drawable.ic_layered_lock), null, modifier = Modifier.size(15.dp), tint = Color(0xFF7B858A))
            }
        }
    }
}

/** Accessible identical route in statistics, opens the dictionary instead of starting a lesson. */
@Composable
internal fun ProgressJourneyScene(onWords: () -> Unit) {
    JourneyScene(onWords, startEnabled = false, dictionaryAction = true)
}

@Composable
private fun JourneyStartButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    ReferenceButton(onClick = onClick, enabled = enabled,
        modifier = modifier.testTag("journey-start").heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
        UiText("Начать обучение", fontSize = 20.sp, lineHeight = 24.sp,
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

