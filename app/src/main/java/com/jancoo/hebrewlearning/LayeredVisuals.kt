package com.jancoo.hebrewlearning

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Sunny-gold / saturated sky-blue layers, shared across the app.
internal val layerBlue = Color(0xFF195B9E)
internal val layerBlueDeep = Color(0xFF163F78)
internal val layerBlueBright = Color(0xFF55B2FA)
internal val layerBlueBack = Color(0xFF287CCA)
internal val layerPaper = Color(0xFFE8EDEF)
internal val layerInk = Color(0xFF19599D)
internal val layerGold = Color(0xFFFFD465)
internal val layerGoldEdge = Color(0xFFE5A528)
internal val layerGoldDark = Color(0xFFEDA432)
internal val homeGraphite = Color(0xFF23272C)
internal val sunBrush = Brush.verticalGradient(listOf(Color(0xFFFFF1AA), layerGold, layerGoldDark))
internal val paperBrush = Brush.verticalGradient(listOf(Color(0xFFF8FAF9), Color(0xFFDFE4E7)))
internal val blueBrush = Brush.linearGradient(listOf(Color(0xFF216BC0), Color(0xFF155CA8), layerBlueDeep))
internal val actionBlueBrush = Brush.linearGradient(listOf(Color(0xFF2175C3), Color(0xFF1A64B5), Color(0xFF194E94)))
internal val layeredCorner = 7.dp

/** Short sunny corner mark, not a full rectangular border. */
internal fun Modifier.sunCorner(): Modifier = drawBehind {
    val x = 8.dp.toPx()
    val y = 6.dp.toPx()
    val r = 2.dp.toPx()
    val path = Path().apply {
        moveTo(x, y + 8.dp.toPx())
        lineTo(x, y + r)
        quadraticBezierTo(x, y, x + r, y)
        lineTo((x + 44.dp.toPx()).coerceAtMost(size.width - 6.dp.toPx()), y)
    }
    drawPath(path, layerGoldEdge, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
}

/** Soft shadows drawn in both real Android and the screenshot renderer.
 * The contiguous low-opacity rings are covered by the face itself; no touch bounds grow. */
internal fun Modifier.layerShadow(corner: Dp, tint: Color = Color(0xFF091820), strength: Float = .9f): Modifier =
    drawBehind {
        val radius = corner.toPx()
        val dy = 5.dp.toPx()
        for (step in 12 downTo 1) {
            val spread = (step * .8f).dp.toPx()
            drawRoundRect(
                color = tint.copy(alpha = strength * (.018f + (12 - step) * .003f)),
                topLeft = Offset(-spread, dy - spread),
                size = Size(size.width + spread * 2, size.height + spread * 2),
                cornerRadius = CornerRadius(radius + spread),
            )
        }
    }

/** The back layer is structural decoration only; the front is the full touch target. */
@Composable
internal fun LayeredPanel(
    modifier: Modifier = Modifier,
    blue: Boolean = false,
    backing: Color = layerBlueBack,
    depth: Dp = 7.dp,
    corner: Dp = layeredCorner,
    surface: Color? = null,
    mark: Boolean = true,
    frontModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    val inkSurface = surface ?: if (blue) layerBlue else layerPaper
    Box(modifier.padding(end = depth, bottom = depth)) {
        if (depth > 0.dp) Box(Modifier.matchParentSize().offset(depth, depth)
            .layerShadow(corner, strength = .95f)
            .shadow(4.dp, shape, clip = false, ambientColor = backing, spotColor = Color(0xFF10191F))
            .background(backing, shape))
        Box(Modifier.fillMaxWidth()
            .layerShadow(corner, strength = if (depth > 0.dp) .72f else 1f)
            .shadow(3.dp, shape, clip = false, ambientColor = Color(0xFF425867), spotColor = Color(0xFF10191F))
            .clip(shape)
            .background(surface?.let { androidx.compose.ui.graphics.SolidColor(it) } ?: if (blue) blueBrush else paperBrush)
            .then(if (!blue) Modifier.border(.6.dp, Color(0xFFF8FAFB), shape) else Modifier)
            .then(if (mark) {
                if (blue) Modifier.openCorner(Color(0xFF68B5FF), .82f) else Modifier.sunCorner()
            } else Modifier)
            .then(frontModifier)) {
            OnGradientSurface(inkSurface) { content() }
        }
    }
}

/** Only the home screen has city scenery. Its lower tone matches the navigation. */
@Composable
internal fun HomeLayeredBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.background(Brush.verticalGradient(listOf(homeGraphite, Color(0xFF30353A), homeGraphite)))) {
        Box(Modifier.fillMaxWidth().height(310.dp)) {
            Image(painterResource(R.drawable.heb_r8_city), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color(0xCC1B2431), .25f to Color(0x441D2630), .53f to Color(0x13262B31),
                .77f to Color(0x80303439), 1f to Color(0xFF30353A))))
        }
    }
}
