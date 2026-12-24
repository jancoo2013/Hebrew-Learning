package com.jancoo.hebrewlearning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Draw the glow from the shaped glyphs. Only the foreground Text exposes semantics.
@Composable
private fun HaloWord(word: LearningCardWord) {
    val title = remember(word) { annotatedLearningHebrew(word) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width = constraints.maxWidth
        val style = remember(title, width, density, measurer) {
            val base = TextStyle(
                color = Color(0xFF151511), fontSize = 84.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, textDirection = TextDirection.Rtl,
            )
            val natural = measurer.measure(title, style = base, softWrap = false).size.width
            val size = 84f * (width * .86f / natural.coerceAtLeast(1)).coerceAtMost(1f)
            base.copy(fontSize = size.sp, lineHeight = (size * 1.32f).sp)
        }
        var layout by remember(title, style) { mutableStateOf<TextLayoutResult?>(null) }
        Text(
            text = title, style = style, softWrap = false, maxLines = 1,
            onTextLayout = { layout = it },
            modifier = Modifier.testTag("transparent-card-word").drawBehind {
                val glyphs = layout ?: return@drawBehind
                val em = style.fontSize.toPx()
                drawText(glyphs, shadow = Shadow(Color(0xC9000000), Offset(0f, em * .045f), em * .09f))
                drawText(glyphs, shadow = Shadow(Color(0xFFFFBC60), Offset.Zero, em * .23f))
                drawText(glyphs, shadow = Shadow(Color(0xFFFFE09A), Offset.Zero, em * .12f))
                drawText(glyphs, shadow = Shadow(Color(0xFFFFF3CA), Offset.Zero, em * .055f))
            },
        )
    }
}

@Composable
private fun BackdropLine(value: String, size: Int, rtl: Boolean = false, bold: Boolean = false) {
    val blur = with(LocalDensity.current) { 4.dp.toPx() }
    UiText(
        value, Modifier.fillMaxWidth(), color = Color.White,
        style = TextStyle(
            fontSize = size.sp, lineHeight = (size + 7).sp,
            fontWeight = if (rtl && bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = if (rtl) androidx.compose.ui.text.font.FontFamily.Default else russianUiFont,
            textAlign = TextAlign.Center,
            textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr,
            shadow = if (LocalGradientHeight.current > 0f) null else Shadow(Color.Black, Offset(0f, blur / 3), blur),
        ),
    )
}

@Composable
internal fun TransparentWordCard(
    word: LearningCardWord,
    example: TextCardExample,
    revealed: Boolean,
    primary: List<LearningCardWord> = emptyList(),
) {
    Column(
        Modifier.fillMaxWidth().testTag("transparent-learning-card")
            .padding(horizontal = 8.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        HaloWord(word)
        BackdropLine(word.pronunciation, 24, bold = true)
        if (revealed) {
            example.numeral?.let { BackdropLine(it, 32, bold = true) }
            BackdropLine(word.translation, 25, bold = true)
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                BackdropLine(example.hebrew, 23, rtl = true)
                BackdropLine(example.pronunciation, 19, bold = true)
                BackdropLine("(" + example.russian + ")", 18)
            }
            for (member in primary) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    BackdropLine(member.hebrew, 24, rtl = true, bold = true)
                    BackdropLine(member.pronunciation, 17)
                    BackdropLine(member.translation, 18)
                }
            }
        }
    }
}
