package org.koitharu.kotatsu.core.ui

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.AttrRes
import androidx.appcompat.view.ContextThemeWrapper
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.use
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.MiyorareModernPaletteSource
import org.koitharu.kotatsu.core.prefs.ColorScheme as AppColorScheme
import androidx.appcompat.R as appcompatR
import com.google.android.material.R as materialR

/**
 * Resolve a Classic-authored semantic palette without changing the host Activity theme.
 *
 * Static Classic schemes read their existing values / values-night resources through the same style
 * overlay Classic uses today. Expressive uses its real DynamicColors style and is reachable only
 * when [MiyorareModernPaletteSource] reports it available. No Classic artwork, shapes or widget
 * styles escape this temporary wrapper; only semantic colours are copied into Modern.
 */
fun Context.resolveMiyorareClassicDerivedColorScheme(
	paletteSource: MiyorareModernPaletteSource,
	darkTheme: Boolean,
): ColorScheme? {
	val classicScheme = paletteSource.classicScheme ?: return null
	if (!paletteSource.isAvailable()) return null
	return resolveClassicPaletteForMode(classicScheme, darkTheme)
}

internal fun Context.resolveClassicPaletteForMode(
	classicScheme: AppColorScheme,
	darkTheme: Boolean,
	amoled: Boolean = false,
): ColorScheme {
	val nightMode = if (darkTheme) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
	val configuration = Configuration(resources.configuration).apply {
		uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode
	}
	val configuredContext = createConfigurationContext(configuration)
	val themedContext = ContextThemeWrapper(configuredContext, classicScheme.styleResId)
	if (darkTheme && amoled) themedContext.theme.applyStyle(R.style.ThemeOverlay_Kotatsu_Amoled, true)
	return themedContext.readClassicSemanticColorScheme(darkTheme)
}

/** Live Classic reads the host directly so it retains dynamic colors and the AMOLED overlay. */
internal fun Context.readClassicSemanticColorScheme(darkTheme: Boolean): ColorScheme =
	classicSemanticColorScheme(darkTheme) { attr, fallback -> themeColor(attr, fallback) }

internal inline fun classicSemanticColorScheme(
	darkTheme: Boolean,
	themeColor: (Int, Color) -> Color,
): ColorScheme {
	val fallback = if (darkTheme) darkColorScheme() else lightColorScheme()
	val primary = themeColor(appcompatR.attr.colorPrimary, fallback.primary)
	val scheme = fallback.copy(
		primary = primary,
		onPrimary = themeColor(materialR.attr.colorOnPrimary, fallback.onPrimary),
		primaryContainer = themeColor(materialR.attr.colorPrimaryContainer, fallback.primaryContainer),
		onPrimaryContainer = themeColor(materialR.attr.colorOnPrimaryContainer, fallback.onPrimaryContainer),
		inversePrimary = themeColor(materialR.attr.colorPrimaryInverse, fallback.inversePrimary),
		secondary = themeColor(materialR.attr.colorSecondary, fallback.secondary),
		onSecondary = themeColor(materialR.attr.colorOnSecondary, fallback.onSecondary),
		secondaryContainer = themeColor(materialR.attr.colorSecondaryContainer, fallback.secondaryContainer),
		onSecondaryContainer = themeColor(materialR.attr.colorOnSecondaryContainer, fallback.onSecondaryContainer),
		tertiary = themeColor(materialR.attr.colorTertiary, fallback.tertiary),
		onTertiary = themeColor(materialR.attr.colorOnTertiary, fallback.onTertiary),
		tertiaryContainer = themeColor(materialR.attr.colorTertiaryContainer, fallback.tertiaryContainer),
		onTertiaryContainer = themeColor(materialR.attr.colorOnTertiaryContainer, fallback.onTertiaryContainer),
		error = themeColor(appcompatR.attr.colorError, fallback.error),
		onError = themeColor(materialR.attr.colorOnError, fallback.onError),
		errorContainer = themeColor(materialR.attr.colorErrorContainer, fallback.errorContainer),
		onErrorContainer = themeColor(materialR.attr.colorOnErrorContainer, fallback.onErrorContainer),
		background = themeColor(android.R.attr.colorBackground, fallback.background),
		onBackground = themeColor(materialR.attr.colorOnBackground, fallback.onBackground),
		surface = themeColor(materialR.attr.colorSurface, fallback.surface),
		onSurface = themeColor(materialR.attr.colorOnSurface, fallback.onSurface),
		surfaceVariant = themeColor(materialR.attr.colorSurfaceVariant, fallback.surfaceVariant),
		onSurfaceVariant = themeColor(materialR.attr.colorOnSurfaceVariant, fallback.onSurfaceVariant),
		outline = themeColor(materialR.attr.colorOutline, fallback.outline),
		outlineVariant = themeColor(materialR.attr.colorOutlineVariant, fallback.outlineVariant),
		inverseSurface = themeColor(materialR.attr.colorSurfaceInverse, fallback.inverseSurface),
		inverseOnSurface = themeColor(materialR.attr.colorOnSurfaceInverse, fallback.inverseOnSurface),
		surfaceTint = primary,
		scrim = Color.Black,
		surfaceDim = themeColor(materialR.attr.colorSurfaceDim, fallback.surfaceDim),
		surfaceBright = themeColor(materialR.attr.colorSurfaceBright, fallback.surfaceBright),
		surfaceContainerLowest = themeColor(materialR.attr.colorSurfaceContainerLowest, fallback.surfaceContainerLowest),
		surfaceContainerLow = themeColor(materialR.attr.colorSurfaceContainerLow, fallback.surfaceContainerLow),
		surfaceContainer = themeColor(materialR.attr.colorSurfaceContainer, fallback.surfaceContainer),
		surfaceContainerHigh = themeColor(materialR.attr.colorSurfaceContainerHigh, fallback.surfaceContainerHigh),
		surfaceContainerHighest = themeColor(materialR.attr.colorSurfaceContainerHighest, fallback.surfaceContainerHighest),
	)
	if (!darkTheme) return scheme
	val isAmoled = scheme.background == Color.Black
	return scheme.copy(
		background = if (isAmoled) Color.Black else Color(0xFF121212),
		surface = if (isAmoled) Color.Black else Color(0xFF121212),
		surfaceDim = if (isAmoled) Color.Black else Color(0xFF121212),
		surfaceContainerLowest = if (isAmoled) Color.Black else Color(0xFF0D0D0D),
		surfaceContainerLow = if (isAmoled) Color.Black else Color(0xFF161616),
		surfaceContainer = if (isAmoled) Color.Black else Color(0xFF1A1A1A),
		surfaceContainerHigh = if (isAmoled) Color(0xFF141414) else Color(0xFF202020),
		surfaceContainerHighest = if (isAmoled) Color(0xFF1A1A1A) else Color(0xFF262626),
		surfaceBright = if (isAmoled) Color(0xFF222222) else Color(0xFF2C2C2C),
		surfaceVariant = if (isAmoled) Color(0xFF1A1A1A) else Color(0xFF262626),
		onBackground = Color(0xFFF2F2F2),
		onSurface = Color(0xFFF2F2F2),
		onSurfaceVariant = Color(0xFFB3B3B3),
		outline = Color(0xFF3A3A3A),
		outlineVariant = Color(0xFF2A2A2A),
		secondaryContainer = Color(0xFF1A1A1A),
		onSecondaryContainer = dynamicContentColorFor(Color(0xFF1A1A1A)),
	)
}

private fun Context.themeColor(@AttrRes attr: Int, fallback: Color): Color =
	obtainStyledAttributes(intArrayOf(attr)).use { array ->
		Color(array.getColor(0, fallback.toArgb()))
	}
