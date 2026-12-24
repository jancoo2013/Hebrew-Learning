package com.jancoo.hebrewlearning

import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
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

/** Shared matte panels: the approved Sandstone & Gold concept. The landscape
 * remains visible through a modest alpha; foreground text and border stay opaque. */
internal val panelCorner = 4.dp
internal fun sandstoneSurface(dark: Boolean) = if (dark) Color(0xDB28241F) else Color(0xEBF7F1E5)
internal fun sandstoneAccent(dark: Boolean) = if (dark) Color(0xFFE8C78C) else Color(0xFF765316)
internal fun sandstoneBorder(dark: Boolean) = if (dark) Color(0xFF9D804E) else Color(0xFFB39A65)
internal fun sandstoneIconSurface(dark: Boolean) = if (dark) Color(0xFF3C3224) else Color(0xFFF0E1C5)
internal fun sandstoneSecondaryText(dark: Boolean) = if (dark) Color(0xFFD6CFC2) else Color(0xFF544937)

/** Neutral settings/assessment panels and a single saturated sky-blue accent. */
internal fun skyAccent(dark: Boolean) = if (dark) Color(0xFF45B7F5) else Color(0xFF0C6096)
internal fun skyNeutralSurface(dark: Boolean) = if (dark) Color(0xE325282B) else Color(0xEBEEF0F2)
internal fun skyNeutralBorder(dark: Boolean) = skyAccent(dark).copy(alpha = if (dark) .58f else .65f)
internal fun skyIconSurface(dark: Boolean) = if (dark) Color(0xFF35393D) else Color(0xFFDCE7EF)
internal fun skyPromptSurface(dark: Boolean) = if (dark) Color(0xBFE5E7E8) else Color(0xEBF0F2F3)
internal val skyPromptInk = Color(0xFF182026)

@Composable
internal fun referenceSurfaceBrush(accent: Color = Color.Unspecified): Brush =
    SolidColor(skyNeutralSurface(referenceDark()))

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

/** Primary and secondary actions share the approved open-corner language.
 * The historical gold flag identifies a primary action, not a filled amber panel. */
internal val ActionPressedKey = SemanticsPropertyKey<Boolean>("ActionPressed")
internal val actionPressedFill = Color(0xFF64D83D)
internal val actionPressedInk = Color(0xFF14251A)

@Composable
internal fun ReferenceButton(onClick: () -> Unit, modifier: Modifier = Modifier,
                             enabled: Boolean = true, gold: Boolean = false,
                             surfaceAlpha: Float = .62f,
                             contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                             interactionSource: MutableInteractionSource? = null,
                             content: @Composable RowScope.() -> Unit) {
    val dark = referenceDark()
    val accent = answerSky(dark)
    val edge = if (enabled) accent else accent.copy(alpha = .35f)
    val shape = RoundedCornerShape(panelCorner)
    val surface = if (gold) Color.Transparent else skyNeutralSurface(dark).copy(alpha = surfaceAlpha)
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val held by source.collectIsPressedAsState()
    val pressed = enabled && held
    val styled = modifier.heightIn(min = 48.dp)
        .semantics { this[ActionPressedKey] = pressed }
        .then(if (pressed) Modifier.background(actionPressedFill) else
            Modifier.background(surface).openCorner(edge, .75f))
    Button(onClick = onClick, enabled = enabled, modifier = styled,
        shape = shape, interactionSource = source, contentPadding = contentPadding,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent,
            contentColor = if (pressed) actionPressedInk else accent, disabledContainerColor = Color.Transparent,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .55f))) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(
            fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal
        )) { content() }
    }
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
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Normal, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ReferenceWordPrompt(word: String) {
    val dark = referenceDark()
    val hebrew = word.any { it in '\u0590'..'\u05FF' }
    val ink = if (dark) Color(0xFFFFE6AC) else Color(0xFF7B500C)
    Box(Modifier.fillMaxWidth().heightIn(min = 116.dp).padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center) {
        Text(word, Modifier.fillMaxWidth(), color = ink, fontSize = 48.sp, textAlign = TextAlign.Center,
            fontFamily = if (hebrew) FontFamily.Default else russianUiFont, fontWeight = FontWeight.Normal,
            style = MaterialTheme.typography.titleLarge.copy(
                textDirection = if (hebrew) TextDirection.Rtl else TextDirection.Ltr,
                shadow = if (dark) Shadow(Color(0xDDF3B03C), Offset.Zero, 12f) else null),
            lineHeight = 58.sp)
    }
}

@Composable
internal fun AssessmentSkipButton(onClick: () -> Unit) {
    ReferenceButton(onClick = onClick, modifier = Modifier.widthIn(min = 153.dp),
        surfaceAlpha = .89f, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        Text("Пропустить")
        Spacer(Modifier.width(8.dp))
        Text("→", fontSize = 18.sp)
    }
}

@Composable
internal fun WelcomeScreen(onContinue: () -> Unit) {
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
            Text("Добро пожаловать!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal)
            Spacer(Modifier.height((screenHeight * .40f).coerceAtMost(310.dp)))
            ReferenceButton(onClick = onContinue, modifier = Modifier.fillMaxWidth(.78f), gold = true) {
                Text("Начать", fontSize = 21.sp, fontWeight = FontWeight.Normal)
                Spacer(Modifier.width(12.dp))
                Text("→", fontSize = 23.sp)
            }
        }
    }
}

@Composable
internal fun ReferenceProgressRoute(onWords: () -> Unit) {
    // Same ascending route as Learning; the bottom stage opens the dictionary.
    ProgressJourneyScene(onWords)
}
