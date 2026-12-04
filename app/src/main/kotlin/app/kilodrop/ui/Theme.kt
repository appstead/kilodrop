// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.kilodrop.R

@OptIn(ExperimentalTextApi::class)
private fun variable(resId: Int) = FontFamily(
    listOf(400, 500, 600, 700, 800).map {
        Font(resId, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

val Manrope = variable(R.font.manrope)

/** Display face for headings and big numbers. */
val Unbounded = variable(R.font.unbounded)

data class KiloColors(
    val background: Color,
    val card: Color,
    val card2: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val mint: Color,
    val aqua: Color,
    val goal: Color,
    val up: Color,
    val onMint: Color,
    val mintSoft: Color,
)

val LocalKiloColors = staticCompositionLocalOf<KiloColors> { error("KiloTheme is missing") }

@Composable
fun KiloTheme(content: @Composable () -> Unit) {
    val colors = KiloColors(
        background = colorResource(R.color.kd_background),
        card = colorResource(R.color.kd_card),
        card2 = colorResource(R.color.kd_card2),
        line = colorResource(R.color.kd_line),
        text = colorResource(R.color.kd_text),
        muted = colorResource(R.color.kd_muted),
        mint = colorResource(R.color.kd_mint),
        aqua = colorResource(R.color.kd_aqua),
        goal = colorResource(R.color.kd_goal),
        up = colorResource(R.color.kd_up),
        onMint = colorResource(R.color.kd_on_mint),
        mintSoft = colorResource(R.color.kd_mint_soft),
    )
    val base = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = colors.mint,
        onPrimary = colors.onMint,
        background = colors.background,
        onBackground = colors.text,
        surface = colors.card,
        onSurface = colors.text,
        onSurfaceVariant = colors.muted,
        surfaceContainerLow = colors.card,
        surfaceContainer = colors.card,
        surfaceContainerHigh = colors.card,
        surfaceContainerHighest = colors.card2,
        outline = colors.line,
        error = colors.up,
    )
    val t = Typography()
    val typography = t.copy(
        bodyLarge = t.bodyLarge.copy(fontFamily = Manrope),
        bodyMedium = t.bodyMedium.copy(fontFamily = Manrope),
        bodySmall = t.bodySmall.copy(fontFamily = Manrope),
        labelLarge = t.labelLarge.copy(fontFamily = Manrope),
        labelMedium = t.labelMedium.copy(fontFamily = Manrope),
        labelSmall = t.labelSmall.copy(fontFamily = Manrope),
        titleMedium = t.titleMedium.copy(fontFamily = Manrope),
        titleLarge = t.titleLarge.copy(fontFamily = Manrope),
        headlineLarge = t.headlineLarge.copy(fontFamily = Manrope),
    )
    CompositionLocalProvider(LocalKiloColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
