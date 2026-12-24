package com.jancoo.hebrewlearning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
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
    Column(
        Modifier.fillMaxWidth()
            .testTag(if (family) "root-family-card" else "standalone-learning-card"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((-10).dp),
    ) {
        LayeredPanel(Modifier.fillMaxWidth(), depth = 7.dp, corner = 12.dp, mark = false) {
            Box(Modifier.fillMaxWidth().padding(7.dp), contentAlignment = Alignment.Center) {
                LearningCardIllustration(anchor.id)
            }
        }
        LayeredPanel(Modifier.fillMaxWidth(.92f).testTag("layered-learning-anchor"), blue = true, depth = 0.dp, corner = 8.dp) {
            LearningWordText(anchor, revealed, modifier = Modifier.padding(horizontal = 12.dp,
                vertical = 12.dp).padding(bottom = if (revealed && primary.isNotEmpty()) 12.dp else 0.dp),
                onBlue = true)
        }
        if (revealed && primary.isNotEmpty()) RelatedWords(primary)
    }
}

@Composable
internal fun RelatedWords(words: List<LearningCardWord>) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 5.dp)) {
        val columns = if (maxWidth >= (280 * LocalDensity.current.fontScale).dp) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in words.chunked(columns)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    for (word in row) {
                        LayeredPanel(Modifier.weight(1f).fillMaxHeight().testTag("related-word-" + word.id), depth = 0.dp, frontModifier = Modifier.fillMaxHeight()) {
                            LearningWordText(word, revealed = true, compact = true,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 10.dp))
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

/** Keep root spans semantic, give only the verified non-root letters solar gold. */
@OptIn(ExperimentalTextApi::class)
internal fun solarLearningHebrew(word: LearningCardWord) = buildAnnotatedString {
    append(word.hebrew)
    if (word.rootIndices.isNotEmpty()) {
        word.hebrew.indices.forEach { index ->
            addStyle(if (index in word.rootIndices) SpanStyle(color = Color(0xFF9FDCFF))
                else SpanStyle(brush = sunBrush), index, index + 1)
        }
    }
}

@Composable
internal fun LearningWordText(
    word: LearningCardWord,
    revealed: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onBlue: Boolean = false,
) {
    val ink = if (onBlue) Color.White else CardInk
    val secondaryInk = if (onBlue) Color(0xFFD5EDF5) else SecondaryInk
    val hebrew = remember(word, onBlue) {
        if (onBlue) solarLearningHebrew(word) else annotatedLearningHebrew(word, layerInk)
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        UiText(
            hebrew, Modifier.fillMaxWidth(), color = ink,
            fontSize = (if (compact) 25 else 38).sp,
            lineHeight = (if (compact) 31 else 46).sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Default),
        )
        UiText(word.pronunciation, Modifier.fillMaxWidth(), color = secondaryInk, textAlign = TextAlign.Center,
            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium)
        if (revealed) UiText(word.translation, Modifier.fillMaxWidth(), color = ink, textAlign = TextAlign.Center,
            fontWeight = FontWeight.Normal,
            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleLarge)
    }
}
