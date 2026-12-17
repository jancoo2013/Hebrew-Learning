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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign

internal val journeyLetters = listOf("א", "ב", "ג", "ד", "ה", "ו")

/** Only the scenery is shaded. Content and controls are composed above it. */
@Composable
internal fun JerusalemBackdrop(modifier: Modifier = Modifier, route: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    Box(modifier.background(colors.background)) {
        Image(painterResource(if (dark) R.drawable.heb_jerusalem_reference else R.drawable.heb_jerusalem_dusk), null,
            Modifier.fillMaxWidth().align(if (route) Alignment.Center else Alignment.BottomCenter)
                .fillMaxHeight(if (route) 1f else 0.48f), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            if (dark && route) listOf(Color(0x8018191B), Color(0x4518191B), Color(0xB318191B))
            else if (dark) listOf(colors.background, colors.background.copy(alpha = 0.93f), colors.background.copy(alpha = 0.55f))
            else listOf(colors.background.copy(alpha = 0.97f), colors.background.copy(alpha = 0.85f), colors.background.copy(alpha = 0.68f)))))
        if (dark) Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
            Color.Black.copy(alpha = 0.27f), Color.Transparent, Color.Black.copy(alpha = 0.27f)))))
        ReferenceFoliage(Modifier.align(Alignment.TopStart))
    }
}

@Composable
internal fun JourneyHeader(band: Int?, onSettings: () -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Мой путь в иврите", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Text(if (band == null) "Уровень: —" else "Уровень: " + journeyLetters[(band - 1).coerceIn(0,5)],
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onSettings) {
                Icon(painterResource(R.drawable.ic_settings), "Настройки", modifier = Modifier.size(24.dp))
            }
        }
        JourneyLevelScale(band)
    }
}

/** These are the six internal difficulty bands, not certified language proficiency. */
@Composable
internal fun JourneyLevelScale(band: Int?) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.2f
    val current = band?.coerceIn(1, 6) ?: 0
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth().semantics { contentDescription = if (current == 0) "Уровень пока неизвестен" else "Сложность ${current} из 6" },
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
            if (current > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(current / 6f)
                .clip(shape).background(Brush.verticalGradient(listOf(
                    if (dark) Color(0xFFA4F6FF) else colors.primary,
                    if (dark) Color(0xFF00A4D5) else colors.primary))))
        }
    }
}

/** Actual artwork from the owner-approved reference; all stage labels and actions are live Compose. */
@Composable
internal fun JourneyScene(onWords: () -> Unit, wordsActionLabel: String = "Слова — открыть категории") {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.2f
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (!dark || fontScale > 1.15f || maxWidth < 280.dp) {
            LegacyJourneyScene(onWords, wordsActionLabel)
        } else {
            val w = maxWidth
            val h = w * (298f / 335f)
            Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(13.dp))) {
                Image(painterResource(R.drawable.heb_journey_reference), null,
                    Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                ReferenceStage("Живой диалог", "שיחה", "Скоро в следующих версиях",
                    Color(0xFFEAC57B), Color(0xFF282724), Color(0xFF56514A),
                    Modifier.offset(x = w * .49f, y = h * .185f).width(w * .48f).height(h * .195f),
                    null, "")
                ReferenceStage("Фразы", "משפטים", "Скоро в следующих версиях",
                    Color(0xFFB8E755), Color(0xFF173514), Color(0xFF486E24),
                    Modifier.offset(x = w * .17f, y = h * .465f).width(w * .48f).height(h * .195f),
                    null, "")
                ReferenceStage("Слова", "מילים", null,
                    Color(0xFF7DEEFF), Color(0xFF0053A8), Color(0xFF0098E1),
                    Modifier.offset(x = w * .035f, y = h * .793f).width(w * .40f).height(h * .18f),
                    onWords, wordsActionLabel)
            }
        }
    }
}

@Composable
private fun ReferenceStage(title: String, hebrew: String, detail: String?, accent: Color,
                           bottom: Color, top: Color, modifier: Modifier, onClick: (() -> Unit)?,
                           actionLabel: String) {
    val active = onClick != null
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 13.dp, bottomEnd = 13.dp)
    val action = if (active) Modifier.semantics { contentDescription = actionLabel }
        .clickable(role = Role.Button) { onClick?.invoke() } else Modifier
    Box(modifier.shadow(7.dp, shape, clip = false, ambientColor = accent, spotColor = accent)
        .clip(shape).background(Brush.verticalGradient(listOf(top, bottom, bottom)))
        .border(1.4.dp, accent, shape).then(action).padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(end = 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 1)
            Text(hebrew, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                lineHeight = 15.sp, textAlign = TextAlign.Center, maxLines = 1)
            if (detail != null) Text(detail, color = Color(0xFFF3F0E8), fontSize = 8.sp,
                lineHeight = 9.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
        Box(Modifier.align(Alignment.CenterEnd).size(21.dp)
            .clip(RoundedCornerShape(50)).background(if (active) Color(0xFF66B72D) else Color(0xFF252A2C))
            .border(1.dp, if (active) Color(0xFFC4FF91) else Color(0xFF8A9394), RoundedCornerShape(50)),
            contentAlignment = Alignment.Center) {
            Text(if (active) "✓" else "🔒", color = Color.White, fontSize = 12.sp, lineHeight = 13.sp)
        }
    }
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
