package com.jancoo.hebrewlearning

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun referenceDark() = MaterialTheme.colorScheme.background.luminance() < 0.2f

@Composable
internal fun ReferenceFoliage(modifier: Modifier = Modifier) {
    if (referenceDark()) Image(painterResource(R.drawable.heb_ref_leaves), null,
        modifier.size(78.dp, 82.dp), contentScale = ContentScale.Fit)
}

@Composable
internal fun referenceSurfaceBrush(accent: Color = Color.Unspecified): Brush {
    val colors = MaterialTheme.colorScheme
    return if (referenceDark()) Brush.verticalGradient(listOf(
        Color(0xFF666C71), Color(0xFF353B40), Color(0xFF1A1E22), Color(0xFF252A2F)))
    else Brush.verticalGradient(listOf(colors.surface, if (accent == Color.Unspecified) colors.surfaceVariant else lerp(colors.surface, accent, .08f)))
}

/** Software- and hardware-visible glow, independent of elevation shadows. */
internal fun Modifier.referenceGlow(accent: Color, radius: Dp, strength: Float = .60f): Modifier =
    drawBehind {
        val r = radius.toPx()
        for (i in 8 downTo 1) {
            val spread = i.dp.toPx()
            drawRoundRect(accent.copy(alpha = strength * (9-i) / 72f),
                topLeft = Offset(-spread, -spread),
                size = Size(size.width + 2*spread, size.height + 2*spread),
                cornerRadius = CornerRadius(r + spread),
                style = Stroke(width = 2.dp.toPx()))
        }
    }

@Composable
internal fun DifficultyDialog(band: Int, enabled: Boolean, onChange: (Int) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = { if (enabled) onClose() },
        title = { Text("Сложность обучения") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Изменение применяется к следующим заданиям и новым учебным занятиям.",
                    style = MaterialTheme.typography.bodyMedium)
                DifficultyWheel(band, enabled, onChange)
            }
        },
        confirmButton = { TextButton(onClick = onClose, enabled = enabled) { Text("Готово") } })
}

@Composable
internal fun ReferenceButton(onClick: () -> Unit, modifier: Modifier = Modifier,
                             enabled: Boolean = true, gold: Boolean = false,
                             content: @Composable RowScope.() -> Unit) {
    if (!referenceDark()) {
        Button(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, content = content)
        return
    }
    val shape = RoundedCornerShape(28.dp)
    val accent = if (gold) Color(0xFFFFC947) else Color(0xFF9CA6AC)
    val brush = if (gold && enabled) Brush.verticalGradient(listOf(Color(0xFFFFF0A3), Color(0xFFFFC53E), Color(0xFFDB8D05)))
        else referenceSurfaceBrush()
    Button(onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp).then(if (gold && enabled) Modifier.referenceGlow(accent, 28.dp, .65f) else Modifier)
            .shadow(if (enabled) 7.dp else 0.dp, shape, clip = false,
            ambientColor = accent.copy(alpha = .5f), spotColor = accent.copy(alpha = .65f))
            .clip(shape).background(brush).border(1.dp, accent.copy(alpha = if (enabled) .9f else .35f), shape),
        shape = shape, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent,
            contentColor = if (gold) Color(0xFF201600) else Color.White,
            disabledContainerColor = Color.Transparent, disabledContentColor = Color(0xFF9EA2A5)),
        content = content)
}

@Composable
internal fun ReferenceMic(label: String, enabled: Boolean = true, recording: Boolean = false,
                          onClick: () -> Unit) {
    val dark = referenceDark()
    val accent = if (recording) Color(0xFFFF827A) else Color(0xFF6FEAFF)
    Column(Modifier.fillMaxWidth().semantics { contentDescription = label }
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(118.dp)
            .then(if (dark && enabled) Modifier.referenceGlow(accent, 59.dp, 1f) else Modifier)
            .shadow(if (dark && enabled) 16.dp else 2.dp, CircleShape, clip = false,
                ambientColor = accent, spotColor = accent)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF315D79), Color(0xFF142B40), Color(0xFF081A2B), Color(0xFF00A9F0))))
            .border(2.dp, accent.copy(alpha = if (enabled) .95f else .35f), CircleShape),
            contentAlignment = Alignment.Center) {
            if (recording) Box(Modifier.size(28.dp).background(Color.White, RoundedCornerShape(5.dp)))
            else Icon(painterResource(R.drawable.ic_assessment), null,
                modifier = Modifier.size(57.dp), tint = if (enabled) Color.White else Color(0xFF8A969E))
        }
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ReferenceWordPrompt(word: String) {
    if (!referenceDark()) {
        DesignPanel { HebrewText(word, Modifier.fillMaxWidth().padding(vertical = 18.dp), 40) }
    } else {
        val shape = RoundedCornerShape(23.dp)
        val glow = Color(0xFFFFCF80)
        Box(Modifier.fillMaxWidth().referenceGlow(glow, 23.dp, .65f)
            .shadow(9.dp, shape, clip = false, ambientColor = glow, spotColor = glow)
            .clip(shape).background(Brush.radialGradient(listOf(Color(0xFFFFF4DE), Color(0xFFFFD39A), Color(0xFFE5AB64))))
            .border(1.5.dp, Color(0xFFFFE0AD), shape).padding(vertical = 17.dp, horizontal = 8.dp)) {
            HebrewText(word, Modifier.fillMaxWidth(), 40, Color(0xFF1F2526))
        }
    }
}

@Composable
internal fun WelcomeScreen(initialName: String, onContinue: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    val dark = referenceDark()
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        val screenHeight = maxHeight
        if (dark) {
            // Images are scenery layers, not cards. Both edges fade into the same charcoal.
            Box(Modifier.fillMaxWidth().height(screenHeight * .48f).offset(y = screenHeight * .10f)) {
                Image(painterResource(R.drawable.heb_r8_city), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to colors.background, .22f to Color(0x4018191B),
                    .67f to Color(0x3018191B), 1f to colors.background)))
            }
            Box(Modifier.fillMaxWidth().align(Alignment.BottomCenter).height(screenHeight * .25f)) {
                Image(painterResource(R.drawable.heb_r8_welcome_path), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to colors.background, .35f to Color(0x7018191B), 1f to Color(0x3018191B))))
            }
            ReferenceFoliage(Modifier.align(Alignment.TopStart))
        } else JerusalemBackdrop(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(20.dp))
            HebrewText("ברוכים הבאים", Modifier.fillMaxWidth(), 32)
            Text("Добро пожаловать!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height((screenHeight * .24f).coerceAtMost(180.dp)))
            Text("Введите своё имя", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("Имя (необязательно)") },
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface))
            Spacer(Modifier.height(14.dp))
            ReferenceButton(onClick = { onContinue(name.trim()) }, modifier = Modifier.fillMaxWidth(.78f), gold = true) {
                Text("Начать", fontWeight = FontWeight.Bold); Spacer(Modifier.width(12.dp)); Text("›", fontSize = 23.sp)
            }
            Text("Имя хранится только на этом устройстве.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun ReferenceProgressRoute(onWords: () -> Unit) {
    if (!referenceDark() || LocalDensity.current.fontScale > 1.15f) {
        JourneyScene(onWords, "Открыть изученные слова")
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = maxWidth
        val h = w * (290f / 312f)
        Box(Modifier.fillMaxWidth().height(h)) {
            Image(painterResource(R.drawable.heb_r8_progress), null, Modifier.matchParentSize(),
                contentScale = ContentScale.FillBounds)
            ArtworkStage("Слова (א)", "Открыть изученные слова",
                Modifier.offset(x = w * .16f, y = h * .045f).width(w * .78f).height(h * .24f), onWords)
            ArtworkStage("Фразы", "Скоро",
                Modifier.offset(x = w * .16f, y = h * .40f).width(w * .76f).height(h * .21f))
            ArtworkStage("Диалог", "Скоро",
                Modifier.offset(x = w * .16f, y = h * .73f).width(w * .78f).height(h * .24f))
        }
    }
}
