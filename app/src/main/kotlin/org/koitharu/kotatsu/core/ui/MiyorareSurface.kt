package org.koitharu.kotatsu.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.core.prefs.SurfaceStyle

/**
 * Reusable finite Modern surface treatment. The three-stop brush creates depth with static colour
 * math only; Classic returns unchanged. When a non-solid [SurfaceStyle] or solid transparency is
 * active for Entire UI, delegates rendering to [surfaceStyleFinish] so glass/Haze effects show
 * through without being blocked by an opaque gradient.
 */
@Composable
fun Modifier.miyorareSurface(
	palette: MiyorareVisualPalette,
	shape: Shape,
	selectedFraction: Float = 0f,
	drawBorder: Boolean = false,
): Modifier {
	if (!palette.isModern) return this
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val useSurfaceFinish = surfaceConfig.isEntireUiActive &&
		(surfaceConfig.style != SurfaceStyle.SOLID || surfaceConfig.solidTransparency > 0)
	if (useSurfaceFinish) {
		val selected = selectedFraction.coerceIn(0f, 1f)
		val colorScheme = MaterialTheme.colorScheme
		val darkTheme = colorScheme.background.luminance() < 0.5f
		val rawBase = if (darkTheme && colorScheme.background == Color.Black) {
			AMOLED_GLASS_BASE_COLOR
		} else {
			colorScheme.surfaceContainer
		}
		val baseColor = if (selected > 0f) {
			lerp(rawBase, palette.accentGradientMiddle, selected * 0.45f)
		} else {
			rawBase
		}
		val accent = palette.primary.takeIf { it != Color.Unspecified } ?: colorScheme.primary
		var result = this
			.clip(shape)
			.surfaceStyleFinish(
				config = surfaceConfig,
				baseColor = baseColor,
				shape = shape,
				darkTheme = darkTheme,
				accent = accent,
				isFloatingNavBar = false,
				hazeState = LocalHazeState.current,
			)
		if (drawBorder) {
			val border = lerp(palette.borderHighlight, palette.glow, selected * 0.72f)
			val resolvedBorder = if (!darkTheme) {
				border.copy(alpha = border.alpha * LIGHT_GLASS_BORDER_ALPHA_FACTOR)
			} else {
				border
			}
			result = result.border(1.dp, resolvedBorder, shape)
		}
		return result
	}
	val selected = selectedFraction.coerceIn(0f, 1f)
	val start = lerp(palette.surfaceGradientStart, palette.accentGradientStart, selected)
	val middle = lerp(palette.surfaceGradientMiddle, palette.accentGradientMiddle, selected)
	val end = lerp(palette.surfaceGradientEnd, palette.accentGradientEnd, selected)
	val lightSurface = palette.surfaceGradientStart.luminance() >= 0.5f
	val resolvedStart = if (lightSurface) start.copy(alpha = LIGHT_GLASS_START_ALPHA) else start
	val resolvedMiddle = if (lightSurface) middle.copy(alpha = LIGHT_GLASS_MIDDLE_ALPHA) else middle
	val resolvedEnd = if (lightSurface) end.copy(alpha = LIGHT_GLASS_END_ALPHA) else end
	var result = background(
		brush = Brush.horizontalGradient(listOf(resolvedStart, resolvedMiddle, resolvedEnd)),
		shape = shape,
	)
	if (drawBorder) {
		val border = lerp(palette.borderHighlight, palette.glow, selected * 0.72f)
		val resolvedBorder = if (lightSurface) {
			border.copy(alpha = border.alpha * LIGHT_GLASS_BORDER_ALPHA_FACTOR)
		} else {
			border
		}
		result = result.border(1.dp, resolvedBorder, shape)
	}
	return result
}

/** Static three-stop accent gradient for selected controls and primary actions. */
fun Modifier.miyorareAccentSurface(
	palette: MiyorareVisualPalette,
	shape: Shape,
	alpha: Float = 1f,
): Modifier {
	if (!palette.isModern) return this
	val safeAlpha = alpha.coerceIn(0f, 1f)
	return background(
		brush = Brush.horizontalGradient(
			listOf(
				palette.accentGradientStart.copy(alpha = safeAlpha),
				palette.accentGradientMiddle.copy(alpha = safeAlpha),
				palette.accentGradientEnd.copy(alpha = safeAlpha),
			),
		),
		shape = shape,
	)
}

/** Small inset surface used by icons so every Modern screen shares one premium icon language. */
fun Modifier.miyorareIconSurface(
	palette: MiyorareVisualPalette,
	shape: Shape,
	alpha: Float = 1f,
): Modifier {
	if (!palette.isModern) return this
	val safeAlpha = alpha.coerceIn(0f, 1f)
	return background(
		brush = Brush.linearGradient(
			listOf(
				palette.iconGradientStart.copy(alpha = safeAlpha),
				palette.selectedSurface.copy(alpha = safeAlpha),
				palette.iconGradientEnd.copy(alpha = safeAlpha),
			),
		),
		shape = shape,
	)
}


private val AMOLED_GLASS_BASE_COLOR = Color(0xFF141418)
private const val LIGHT_GLASS_START_ALPHA = 0.84f
private const val LIGHT_GLASS_MIDDLE_ALPHA = 0.76f
private const val LIGHT_GLASS_END_ALPHA = 0.80f
private const val LIGHT_GLASS_BORDER_ALPHA_FACTOR = 0.72f
