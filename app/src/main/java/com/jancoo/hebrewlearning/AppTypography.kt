package com.jancoo.hebrewlearning

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** Bundled SIL OFL typeface: no network requests or system-font dependency. */
internal val russianUiFont = FontFamily(Font(R.font.ibm_plex_sans_regular, FontWeight.Normal))
internal fun appTypography(): Typography {
    val t = Typography()
    fun normal(s: TextStyle) = s.copy(fontFamily = russianUiFont, fontWeight = FontWeight.Normal)
    return Typography(
        displayLarge = normal(t.displayLarge), displayMedium = normal(t.displayMedium), displaySmall = normal(t.displaySmall),
        headlineLarge = normal(t.headlineLarge), headlineMedium = normal(t.headlineMedium), headlineSmall = normal(t.headlineSmall),
        titleLarge = normal(t.titleLarge), titleMedium = normal(t.titleMedium), titleSmall = normal(t.titleSmall),
        bodyLarge = normal(t.bodyLarge), bodyMedium = normal(t.bodyMedium), bodySmall = normal(t.bodySmall),
        labelLarge = normal(t.labelLarge), labelMedium = normal(t.labelMedium), labelSmall = normal(t.labelSmall),
    )
}
