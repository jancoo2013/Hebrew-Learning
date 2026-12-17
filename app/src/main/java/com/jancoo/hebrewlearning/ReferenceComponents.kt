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
        Color(0xFF4A4D50), Color(0xFF2D3032), Color(0xFF202224)))
    else Brush.verticalGradient(listOf(colors.surface, if (accent == Color.Unspecified) colors.surfaceVariant else lerp(colors.surface, accent, .08f)))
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
        modifier = modifier.heightIn(min = 48.dp).shadow(if (enabled) 7.dp else 0.dp, shape, clip = false,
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
        Box(Modifier.size(92.dp)
            .shadow(if (dark && enabled) 16.dp else 2.dp, CircleShape, clip = false,
                ambientColor = accent, spotColor = accent)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF49626F), Color(0xFF263E49), Color(0xFF14232C))))
            .border(2.dp, accent.copy(alpha = if (enabled) .95f else .35f), CircleShape),
            contentAlignment = Alignment.Center) {
            if (recording) Box(Modifier.size(28.dp).background(Color.White, RoundedCornerShape(5.dp)))
            else Icon(painterResource(R.drawable.ic_assessment), null,
                modifier = Modifier.size(45.dp), tint = if (enabled) Color.White else Color(0xFF8A969E))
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
        Box(Modifier.fillMaxWidth().shadow(9.dp, shape, clip = false, ambientColor = glow, spotColor = glow)
            .clip(shape).background(Brush.verticalGradient(listOf(Color(0xFFFFE9C9), Color(0xFFDDB78B))))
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
    Box(Modifier.fillMaxSize()) {
        JerusalemBackdrop(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(14.dp))
            HebrewText("ברוכים הבאים", Modifier.fillMaxWidth(), 32)
            Text("Добро пожаловать!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Image(painterResource(R.drawable.heb_ref_welcome_city), null,
                Modifier.fillMaxWidth().aspectRatio(267f / 138f).clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop)
            Text("Введите своё имя", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("Имя (необязательно)") },
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface))
            ReferenceButton(onClick = { onContinue(name.trim()) }, modifier = Modifier.fillMaxWidth(.78f), gold = true) {
                Text("Начать", fontWeight = FontWeight.Bold); Spacer(Modifier.width(12.dp)); Text("›", fontSize = 23.sp)
            }
            if (dark) Image(painterResource(R.drawable.heb_ref_welcome_path), null,
                Modifier.fillMaxWidth().aspectRatio(262f / 103f).clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop)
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
        val h = w * (259f / 275f)
        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(14.dp))) {
            Image(painterResource(R.drawable.heb_ref_progress), null, Modifier.matchParentSize(),
                contentScale = ContentScale.FillBounds)
            ReferenceProgressStage("Слова (א)", "Активный этап", w, h, .07f, onWords)
            ReferenceProgressStage("Фразы", "Скоро", w, h, .405f, null)
            ReferenceProgressStage("Диалог", "Скоро", w, h, .75f, null)
        }
    }
}

@Composable
private fun ReferenceProgressStage(title: String, detail: String, w: Dp, h: Dp,
                                   top: Float, onWords: (() -> Unit)?) {
    val action = if (onWords != null) Modifier.semantics { contentDescription = "Открыть изученные слова" }
        .clickable(role = Role.Button, onClick = onWords) else Modifier
    Box(Modifier.offset(x = w * .16f, y = h * top).width(w * .76f).height(h * .215f)
        .then(action).padding(start = w * .30f, end = w * .07f),
        contentAlignment = Alignment.CenterStart) {
        Column {
            Text(title, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(detail, fontSize = 12.sp, lineHeight = 14.sp, color = Color(0xFFF0F0F0))
        }
    }
}
