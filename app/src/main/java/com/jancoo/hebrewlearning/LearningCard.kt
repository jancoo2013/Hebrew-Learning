package com.jancoo.hebrewlearning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jancoo.hebrewlearning.data.VocabularyCategory
import com.jancoo.hebrewlearning.data.VocabularyEntry

private val CardInk = Color(0xFF101820)
private val SecondaryInk = Color(0xFF344453)
private val RootBlue = Color(0xFF1459A8)
private val TranslucentCardInk = Color(0xFFF7F8FA)
private val TranslucentSecondaryInk = Color(0xFFE1E6EB)
private val TranslucentRootBlue = Color(0xFF8FCBFF)

@Composable
internal fun WordCard(entry: VocabularyEntry, category: VocabularyCategory, revealed: Boolean) {
    LearningCard(category, LearningCardWord.from(entry), revealed)
}

@Composable
internal fun LearningCard(
    category: VocabularyCategory,
    anchor: LearningCardWord,
    revealed: Boolean,
    primary: List<LearningCardWord> = emptyList(),
    family: Boolean = false,
) {
    val example = textCardExamples[anchor.id]
    if (example != null) {
        Column(Modifier.fillMaxWidth().testTag(if (family) "root-family-card" else "standalone-learning-card")) {
            TransparentWordCard(anchor, example, revealed, primary)
        }
        return
    }
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth()
            .testTag(if (family) "root-family-card" else "standalone-learning-card")
            .clip(shape)
            .border(1.dp, Color(0xFF63C9FF), shape)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LearningCardIllustration(anchor.id)
        LearningWordText(anchor, revealed)
        if (revealed && primary.isNotEmpty()) RelatedWords(primary)
    }
}

@Composable
private fun RelatedWords(words: List<LearningCardWord>) {
    val dark = referenceDark()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        // Allow two compact columns only when both labels have room at the current font scale.
        val columns = if (maxWidth >= (280 * LocalDensity.current.fontScale).dp) 2 else 1
        val rows = words.chunked(columns)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in rows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (word in row) {
                        OnGradientSurface(gradientRelatedSurface) {
                            LearningWordText(
                                word, revealed = true, compact = true,
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(panelCorner))
                                    .background(gradientRelatedSurface).openCorner(skyAccent(dark), 1f)
                                    .padding(horizontal = 7.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun annotatedLearningHebrew(word: LearningCardWord, rootColor: Color = RootBlue) = buildAnnotatedString {
    append(word.hebrew)
    for (index in word.rootIndices) {
        addStyle(SpanStyle(color = rootColor), index, index + 1)
    }
}

@Composable
private fun LearningWordText(
    word: LearningCardWord,
    revealed: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val (tracked, background) = gradientTextBackdrop(modifier.fillMaxWidth())
    val backdrop = if (compact) gradientRelatedSurface else background
    val onLight = compact || (backdrop != Color.Unspecified && backdrop.luminance() >= .20f)
    val ink = if (onLight) CardInk else TranslucentCardInk
    val secondaryInk = if (onLight) SecondaryInk else TranslucentSecondaryInk
    val baseRoot = if (onLight) RootBlue else TranslucentRootBlue
    val rootColor = if (backdrop == Color.Unspecified) baseRoot else gradientContrastInk(baseRoot, backdrop)
    val hebrew = remember(word, rootColor) { annotatedLearningHebrew(word, rootColor) }
    Column(tracked, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        UiText(
            hebrew, Modifier.fillMaxWidth(), color = ink,
            fontSize = (if (compact) 23 else 36).sp,
            lineHeight = (if (compact) 29 else 44).sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl, fontFamily = androidx.compose.ui.text.font.FontFamily.Default),
        )
        UiText(
            word.pronunciation, Modifier.fillMaxWidth(), color = secondaryInk, textAlign = TextAlign.Center,
            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium,
        )
        if (revealed) {
            UiText(
                word.translation, Modifier.fillMaxWidth(), color = ink, textAlign = TextAlign.Center,
                fontWeight = FontWeight.Normal,
                style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleLarge,
            )
        }
    }
}
