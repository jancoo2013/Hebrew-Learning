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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
    val shape = RoundedCornerShape(22.dp)
    val chipShape = RoundedCornerShape(9.dp)
    Column(
        Modifier.fillMaxWidth()
            .testTag(if (family) "root-family-card" else "standalone-learning-card")
            .shadow(5.dp, shape, clip = false)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFF5F7F9), Color(0xFFE5EAF0))))
            .border(1.dp, Color(0xFFB9C3CD), shape)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            category.title, color = CardInk, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(chipShape)
                .background(lerp(Color(0xFFF8FAFC), Color(category.backgroundColor), 0.18f))
                .border(1.dp, lerp(Color(0xFFC9D1D9), Color(category.borderColor), 0.30f), chipShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        if (isTextOnlyLearningCard(anchor.id)) {
            LearningWordText(anchor, revealed, textOnly = true,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
                    .background(lerp(Color.White, Color(category.backgroundColor), 0.22f))
                    .padding(horizontal = 12.dp, vertical = 24.dp))
        } else {
            LearningCardIllustration(anchor.id)
            LearningWordText(anchor, revealed)
        }
        if (revealed && primary.isNotEmpty()) RelatedWords(primary)
    }
}

@Composable
private fun RelatedWords(words: List<LearningCardWord>) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        // Allow two compact columns only when both labels have room at the current font scale.
        val columns = if (maxWidth >= (280 * LocalDensity.current.fontScale).dp) 2 else 1
        val rows = words.chunked(columns)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in rows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (word in row) {
                        LearningWordText(
                            word, revealed = true, compact = true,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFDCE4EC)).padding(horizontal = 7.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

internal fun annotatedLearningHebrew(word: LearningCardWord) = buildAnnotatedString {
    append(word.hebrew)
    for (index in word.rootIndices) {
        addStyle(SpanStyle(color = RootBlue), index, index + 1)
    }
}

@Composable
private fun LearningWordText(
    word: LearningCardWord,
    revealed: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    textOnly: Boolean = false,
) {
    val hebrew = remember(word) { annotatedLearningHebrew(word) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            hebrew, Modifier.fillMaxWidth(), color = CardInk,
            fontSize = (if (compact) 23 else if (textOnly) 52 else 36).sp,
            lineHeight = (if (compact) 29 else if (textOnly) 64 else 44).sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl),
        )
        Text(
            word.pronunciation, Modifier.fillMaxWidth(), color = SecondaryInk, textAlign = TextAlign.Center,
            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium,
        )
        if (revealed) {
            Text(
                word.translation, Modifier.fillMaxWidth(), color = CardInk, textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold,
                style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleLarge,
            )
        }
    }
}
