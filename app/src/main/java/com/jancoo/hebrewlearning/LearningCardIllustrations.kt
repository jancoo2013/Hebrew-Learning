package com.jancoo.hebrewlearning

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// One local PNG or WebP resource may be explicitly assigned to multiple approved vocabulary IDs.
// Families currently use the anchor assignment. Candidate groups in the editorial inventory are not mappings.
private val cardArtById = mapOf(
    "he-150" to R.drawable.heb_owner_150,
    "he-215" to R.drawable.heb_owner_215,
    "he-290" to R.drawable.heb_owner_290,
    "he-294" to R.drawable.heb_owner_294,
    "he-295" to R.drawable.heb_owner_295,
    "he-361" to R.drawable.heb_owner_361,
    "he-362" to R.drawable.heb_owner_362,
    "he-413" to R.drawable.heb_owner_413,
    "he-414" to R.drawable.heb_owner_414,
    "he-416" to R.drawable.heb_owner_416,
    "he-422" to R.drawable.heb_owner_422,
    "he-504" to R.drawable.heb_owner_504,
    "he-523" to R.drawable.heb_owner_523,
    "he-616" to R.drawable.heb_owner_616,
    "he-630" to R.drawable.heb_owner_630,
    "he-641" to R.drawable.heb_owner_641,
    "he-028" to R.drawable.heb_028,
    "he-042" to R.drawable.heb_042,
    "he-082" to R.drawable.heb_082,
    "he-096" to R.drawable.heb_096,
    "he-148" to R.drawable.heb_148,
    "he-163" to R.drawable.heb_163,
    "he-196" to R.drawable.heb_r8_apple,
    "he-223" to R.drawable.heb_223,
    "he-253" to R.drawable.heb_253,
    "he-289" to R.drawable.heb_289,
)

private val textOnlyCardIds = setOf("he-005", "he-006", "he-007", "he-008", "he-010", "he-016", "he-017", "he-018", "he-021", "he-022", "he-024", "he-026", "he-030", "he-031", "he-051", "he-057", "he-113", "he-131", "he-238", "he-241", "he-291", "he-555")

internal fun isTextOnlyLearningCard(wordId: String): Boolean = wordId in textOnlyCardIds

internal fun learningCardArt(wordId: String): Int? = if (isTextOnlyLearningCard(wordId)) null else cardArtById[wordId]

@Composable
internal fun LearningCardIllustration(wordId: String) {
    BoxWithConstraints(
        Modifier.widthIn(max = 304.dp).fillMaxWidth().aspectRatio(4f / 3f)
            .clip(RoundedCornerShape(14.dp)).background(Color(0xFFE1E7ED)),
        contentAlignment = Alignment.Center,
    ) {
        val resource = learningCardArt(wordId)
        val resources = LocalContext.current.resources
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        var artwork by remember(resources, resource, width, height) { mutableStateOf<ImageBitmap?>(null) }
        var loading by remember(resources, resource, width, height) { mutableStateOf(resource != null) }
        if (resource != null) {
            LaunchedEffect(resources, resource, width, height) {
                artwork = withContext(Dispatchers.IO) { decodeCardArt(resources, resource, width, height) }
                loading = false
            }
        }
        val image = artwork
        if (image != null) {
            Image(image, contentDescription = null, Modifier.fillMaxSize().testTag("learning-card-art"),
                contentScale = ContentScale.Fit)
        } else {
            Text(
                if (loading) "Загрузка иллюстрации…" else "Иллюстрация ещё не подготовлена",
                Modifier.padding(12.dp).testTag(if (loading) "learning-card-art-loading" else "learning-card-art-missing"),
                color = Color(0xFF455669), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun decodeCardArt(resources: Resources, resource: Int, width: Int, height: Int): ImageBitmap? {
    if (width <= 0 || height <= 0) return null
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
            inSampleSize = 1
        }
        BitmapFactory.decodeResource(resources, resource, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        // Fit needs the smaller scale factor. Keep the sampled image at or above the target size.
        while (options.outWidth / (2 * options.inSampleSize) >= width ||
            options.outHeight / (2 * options.inSampleSize) >= height) {
            options.inSampleSize *= 2
        }
        options.inJustDecodeBounds = false
        BitmapFactory.decodeResource(resources, resource, options)?.asImageBitmap()
    } catch (_: Resources.NotFoundException) {
        null
    }
}
