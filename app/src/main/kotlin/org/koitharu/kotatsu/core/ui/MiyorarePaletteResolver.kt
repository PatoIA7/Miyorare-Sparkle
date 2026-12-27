package org.koitharu.kotatsu.core.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.koitharu.kotatsu.core.prefs.MiyorareAdaptivePalette
import org.koitharu.kotatsu.core.prefs.MiyorareModernPaletteSource
import org.koitharu.kotatsu.core.prefs.MiyorareThemePreset
import org.koitharu.kotatsu.core.prefs.VisualEffectLevel

/**
 * Canonical Modern palette-source boundary.
 *
 * MATCH_THEME keeps the authored Modern palette exactly. A Classic-derived source keeps Modern
 * artwork, geometry and effect mechanics, while both Material semantics and colour-bearing visual
 * tokens (gradients, glow, borders, selected surfaces and icon treatments) follow the resolved
 * Classic light/dark palette.
 */
fun resolveMiyorareThemeColors(
	paletteSource: MiyorareModernPaletteSource,
	preset: MiyorareThemePreset,
	customAccent: String,
	adaptivePalette: MiyorareAdaptivePalette? = null,
	darkTheme: Boolean,
	amoled: Boolean,
	effectLevel: VisualEffectLevel,
	classicDerivedColorScheme: ColorScheme? = null,
): MiyorareThemeColors {
	val authored = miyorareThemeColors(
		preset = preset,
		customAccent = customAccent,
		adaptivePalette = adaptivePalette,
		darkTheme = darkTheme,
		amoled = amoled,
		effectLevel = effectLevel,
	)
	if (paletteSource == MiyorareModernPaletteSource.CLASSIC_NOIR) {
		return authored.withNoirPalette(darkTheme = darkTheme)
	}
	if (!paletteSource.isClassicDerived || classicDerivedColorScheme == null) {
		return authored.withCompleteSemanticRoles(
			darkTheme = darkTheme,
			amoled = amoled,
		)
	}
	val resolvedScheme = classicDerivedColorScheme.withModernAmoledFoundation(
		darkTheme = darkTheme,
		amoled = amoled,
	)
	return authored.copy(
		colorScheme = resolvedScheme,
		visualPalette = resolvedScheme.toModernVisualPalette(
			authored = authored.visualPalette,
			darkTheme = darkTheme,
			amoled = amoled,
		),
	)
}

/**
 * Re-colour Modern's existing visual mechanics from the active semantic palette.
 *
 * The authored palette remains the authority for non-colour identity and effect strength. This
 * function only replaces colour-bearing tokens so Classic-derived palettes do not leave Modern
 * surfaces, active controls, glow and gradients painted with the previous authored hue.
 */
private fun ColorScheme.toModernVisualPalette(
	authored: MiyorareVisualPalette,
	darkTheme: Boolean,
	amoled: Boolean,
): MiyorareVisualPalette {
	val primaryColor = primary
	val secondaryColor = secondary
	val accentColor = tertiary
	val selectedSurface = primaryContainer
	val chipColor = secondaryContainer
	val borderColor = outline
	val gradientStrength = authored.gradientStrength
	val useAmoled = darkTheme && amoled

	val backgroundGradientStart: Color
	val backgroundGradientMiddle: Color
	val backgroundGradientEnd: Color
	if (useAmoled || darkTheme) {
		backgroundGradientStart = background
		backgroundGradientMiddle = background
		backgroundGradientEnd = background
	} else {
		backgroundGradientStart = lerp(background, primaryColor, gradientStrength * 0.22f)
		backgroundGradientMiddle = lerp(background, secondaryColor, gradientStrength * 0.12f)
		backgroundGradientEnd = lerp(background, accentColor, gradientStrength * 0.18f)
	}

	val surfaceGradientStart = if (darkTheme) surfaceContainer else lerp(
		surfaceContainer,
		primaryColor,
		gradientStrength * MiyorareVisualTokens.SURFACE_GRADIENT_MIX,
	)
	val surfaceGradientMiddle = if (darkTheme) surfaceContainer else lerp(
		surfaceContainerHigh,
		accentColor,
		gradientStrength * 0.10f,
	)
	val surfaceGradientEnd = if (darkTheme) surfaceContainer else lerp(
		surfaceContainerHigh,
		secondaryColor,
		gradientStrength * 0.32f,
	)
	val iconGradientStart = lerp(
		selectedSurface,
		primaryColor,
		MiyorareVisualTokens.ICON_GRADIENT_MIX + gradientStrength * 0.22f,
	)
	val iconGradientEnd = lerp(
		selectedSurface,
		secondaryColor,
		0.10f + gradientStrength * 0.34f,
	)
	val accentGradientMiddle = lerp(primaryColor, secondaryColor, 0.34f + gradientStrength * 0.32f)
	val accentGradientEnd = lerp(secondaryColor, accentColor, 0.12f + gradientStrength * 0.40f)
	val activeGradientStart = lerp(
		primaryColor,
		secondaryColor,
		gradientStrength * MiyorareVisualTokens.ACTIVE_GRADIENT_MIX,
	)
	val activeGradientEnd = lerp(secondaryColor, accentColor, 0.08f + gradientStrength * 0.44f)

	return authored.copy(
		primary = primaryColor,
		secondary = secondaryColor,
		accent = accentColor,
		selectedSurface = selectedSurface,
		border = borderColor,
		borderHighlight = Color.Transparent,
		glow = Color.Transparent,
		chip = chipColor,
		button = primaryColor,
		onButton = onPrimary,
		backgroundGradientStart = backgroundGradientStart,
		backgroundGradientMiddle = backgroundGradientMiddle,
		backgroundGradientEnd = backgroundGradientEnd,
		surfaceGradientStart = surfaceGradientStart,
		surfaceGradientMiddle = surfaceGradientMiddle,
		surfaceGradientEnd = surfaceGradientEnd,
		iconGradientStart = iconGradientStart,
		iconGradientEnd = iconGradientEnd,
		accentGradientStart = primaryColor,
		accentGradientMiddle = accentGradientMiddle,
		accentGradientEnd = accentGradientEnd,
		activeGradientStart = activeGradientStart,
		activeGradientEnd = activeGradientEnd,
	)
}

/**
 * Keep neutral dark charcoal surfaces across all Classic-derived palettes in dark mode,
 * and preserve the true-black hierarchy when AMOLED mode is enabled.
 */
private fun ColorScheme.withModernAmoledFoundation(
	darkTheme: Boolean,
	amoled: Boolean,
): ColorScheme {
	if (!darkTheme) return this
	if (amoled) {
		return copy(
			background = Color.Black,
			surface = Color.Black,
			surfaceDim = Color.Black,
			surfaceContainerLowest = Color.Black,
			surfaceContainerLow = Color.Black,
			surfaceContainer = Color.Black,
			surfaceContainerHigh = Color(0xFF141414),
			surfaceContainerHighest = Color(0xFF1A1A1A),
			surfaceBright = Color(0xFF222222),
			surfaceVariant = Color(0xFF1A1A1A),
			onBackground = Color(0xFFF2F2F2),
			onSurface = Color(0xFFF2F2F2),
			onSurfaceVariant = Color(0xFFD0D2DA),
			outline = Color(0xFF8C8E98),
			outlineVariant = Color(0xFF5A5C66),
			secondaryContainer = Color(0xFF1A1A1A),
			onSecondaryContainer = dynamicContentColorFor(Color(0xFF1A1A1A)),
			onPrimary = dynamicContentColorFor(primary),
			onSecondary = dynamicContentColorFor(secondary),
			onTertiary = dynamicContentColorFor(tertiary),
			onPrimaryContainer = dynamicContentColorFor(primaryContainer),
		)
	}
	return copy(
		background = Color(0xFF121212),
		surface = Color(0xFF121212),
		surfaceDim = Color(0xFF121212),
		surfaceContainerLowest = Color(0xFF0D0D0D),
		surfaceContainerLow = Color(0xFF161616),
		surfaceContainer = Color(0xFF1A1A1A),
		surfaceContainerHigh = Color(0xFF202020),
		surfaceContainerHighest = Color(0xFF262626),
		surfaceBright = Color(0xFF2C2C2C),
		surfaceVariant = Color(0xFF262626),
		onBackground = Color(0xFFF2F2F2),
		onSurface = Color(0xFFF2F2F2),
		onSurfaceVariant = Color(0xFFD0D2DA),
		outline = Color(0xFF8C8E98),
		outlineVariant = Color(0xFF5A5C66),
		secondaryContainer = Color(0xFF1A1A1A),
		onSecondaryContainer = dynamicContentColorFor(Color(0xFF1A1A1A)),
		onPrimary = dynamicContentColorFor(primary),
		onSecondary = dynamicContentColorFor(secondary),
		onTertiary = dynamicContentColorFor(tertiary),
		onPrimaryContainer = dynamicContentColorFor(primaryContainer),
	)
}

/**
 * Pure monochrome palette for `Classic · Noir`:
 * - Dark mode: `#000000` background, neutral `#121212` / `#1C1C1E` surfaces, `#FFFFFF` primary with `#000000` content.
 * - Light mode: `#FFFFFF` background, neutral `#F2F2F7` / `#E5E5EA` surfaces, `#000000` primary with `#FFFFFF` content.
 * - Zero container/pill borders via transparent outline/border tokens (manga cover borders remain independent).
 */
private fun MiyorareThemeColors.withNoirPalette(darkTheme: Boolean): MiyorareThemeColors {
	val noirScheme = if (darkTheme) {
		colorScheme.copy(
			primary = Color(0xFFFFFFFF),
			onPrimary = Color(0xFF000000),
			primaryContainer = Color(0xFFFFFFFF),
			onPrimaryContainer = Color(0xFF000000),
			secondary = Color(0xFF1C1C1E),
			onSecondary = Color(0xFFFFFFFF),
			secondaryContainer = Color(0xFF1C1C1E),
			onSecondaryContainer = Color(0xFFFFFFFF),
			tertiary = Color(0xFF000000),
			onTertiary = Color(0xFFFFFFFF),
			tertiaryContainer = Color(0xFF1C1C1E),
			onTertiaryContainer = Color(0xFFFFFFFF),
			background = Color(0xFF000000),
			onBackground = Color(0xFFFFFFFF),
			surface = Color(0xFF000000),
			onSurface = Color(0xFFFFFFFF),
			surfaceDim = Color(0xFF000000),
			surfaceBright = Color(0xFF1C1C1E),
			surfaceContainerLowest = Color(0xFF000000),
			surfaceContainerLow = Color(0xFF121212),
			surfaceContainer = Color(0xFF121212),
			surfaceContainerHigh = Color(0xFF1C1C1E),
			surfaceContainerHighest = Color(0xFF1C1C1E),
			surfaceVariant = Color(0xFF1C1C1E),
			onSurfaceVariant = Color(0xFFD0D2DA),
			outline = Color.Transparent,
			outlineVariant = Color.Transparent,
		)
	} else {
		colorScheme.copy(
			primary = Color(0xFF000000),
			onPrimary = Color(0xFFFFFFFF),
			primaryContainer = Color(0xFF000000),
			onPrimaryContainer = Color(0xFFFFFFFF),
			secondary = Color(0xFF1C1C1E),
			onSecondary = Color(0xFFFFFFFF),
			secondaryContainer = Color(0xFFE5E5EA),
			onSecondaryContainer = Color(0xFF000000),
			tertiary = Color(0xFFFFFFFF),
			onTertiary = Color(0xFF000000),
			tertiaryContainer = Color(0xFFF2F2F7),
			onTertiaryContainer = Color(0xFF000000),
			background = Color(0xFFFFFFFF),
			onBackground = Color(0xFF000000),
			surface = Color(0xFFFFFFFF),
			onSurface = Color(0xFF000000),
			surfaceDim = Color(0xFFF2F2F7),
			surfaceBright = Color(0xFFFFFFFF),
			surfaceContainerLowest = Color(0xFFFFFFFF),
			surfaceContainerLow = Color(0xFFF2F2F7),
			surfaceContainer = Color(0xFFF2F2F7),
			surfaceContainerHigh = Color(0xFFE5E5EA),
			surfaceContainerHighest = Color(0xFFE5E5EA),
			surfaceVariant = Color(0xFFE5E5EA),
			onSurfaceVariant = Color(0xFF555555),
			outline = Color.Transparent,
			outlineVariant = Color.Transparent,
		)
	}
	val bg = noirScheme.background
	val surface = noirScheme.surfaceContainer
	val primary = noirScheme.primary
	val onPrimary = noirScheme.onPrimary
	val chip = noirScheme.secondaryContainer
	val visual = visualPalette.copy(
		primary = primary,
		secondary = noirScheme.secondary,
		accent = primary,
		selectedSurface = primary,
		border = Color.Transparent,
		borderHighlight = Color.Transparent,
		glow = Color.Transparent,
		chip = chip,
		button = primary,
		onButton = onPrimary,
		backgroundGradientStart = bg,
		backgroundGradientMiddle = bg,
		backgroundGradientEnd = bg,
		surfaceGradientStart = surface,
		surfaceGradientMiddle = surface,
		surfaceGradientEnd = surface,
		iconGradientStart = chip,
		iconGradientEnd = chip,
		accentGradientStart = primary,
		accentGradientMiddle = primary,
		accentGradientEnd = primary,
		activeGradientStart = primary,
		activeGradientEnd = primary,
	)
	return copy(
		colorScheme = noirScheme,
		visualPalette = visual,
	)
}
