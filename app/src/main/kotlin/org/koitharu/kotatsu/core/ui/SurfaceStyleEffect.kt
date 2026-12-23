package org.koitharu.kotatsu.core.ui

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.preference.PreferenceManager
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import org.koitharu.kotatsu.core.prefs.SurfaceApplyScope
import org.koitharu.kotatsu.core.prefs.SurfaceStyle
import org.koitharu.kotatsu.core.prefs.VisualEffectPreferences

/**
 * Shared snapshot of the user's Surface style preference, observed once at theme/host level.
 */
data class SurfaceStyleConfig(
	val style: SurfaceStyle = SurfaceStyle.SOLID,
	val solidTransparency: Int = VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY,
	val glassLightPass: Int = VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS,
	val applyScope: SurfaceApplyScope = SurfaceApplyScope.ENTIRE_UI,
) {
	val isLiquidGlass: Boolean get() = style == SurfaceStyle.LIQUID_GLASS

	fun appliesTo(isFloatingNavBar: Boolean): Boolean =
		isFloatingNavBar || applyScope == SurfaceApplyScope.ENTIRE_UI

	/**
	 * Solid mode alpha: 1.0f at 0% transparency down to [minSolidAlpha] at 100%.
	 */
	fun solidAlpha(minSolidAlpha: Float = 0.55f): Float {
		val t = solidTransparency.coerceIn(0, 100) / 100f
		return (1f - t * (1f - minSolidAlpha)).coerceIn(minSolidAlpha, 1f)
	}

	/**
	 * Liquid Glass smoked tint alpha: scales smoothly from 0.86f at 0% light pass down to 0.38f at 100%.
	 */
	fun glassTintAlpha(darkTheme: Boolean): Float {
		val t = glassLightPass.coerceIn(0, 100) / 100f
		return (0.86f - t * 0.48f).coerceIn(0.38f, 0.86f)
	}

	/**
	 * Liquid Glass backdrop blur radius scaling smoothly with [glassLightPass] from 14.dp to 34.dp.
	 */
	fun glassBlurRadiusDp(): Dp {
		val t = glassLightPass.coerceIn(0, 100) / 100f
		return (14f + t * 20f).dp
	}

	companion object {
		val Default = SurfaceStyleConfig()

		fun fromPreferences(context: Context): SurfaceStyleConfig {
			val prefs = PreferenceManager.getDefaultSharedPreferences(context)
			return SurfaceStyleConfig(
				style = SurfaceStyle.fromKey(prefs.getString(VisualEffectPreferences.KEY_SURFACE_STYLE, null)),
				solidTransparency = prefs.getInt(
					VisualEffectPreferences.KEY_SOLID_TRANSPARENCY,
					VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY,
				).coerceIn(0, 100),
				glassLightPass = prefs.getInt(
					VisualEffectPreferences.KEY_GLASS_LIGHT_PASS,
					VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS,
				).coerceIn(0, 100),
				applyScope = SurfaceApplyScope.fromKey(
					prefs.getString(VisualEffectPreferences.KEY_SURFACE_APPLY_SCOPE, null),
				),
			)
		}
	}
}

val LocalSurfaceStyleConfig = staticCompositionLocalOf { SurfaceStyleConfig.Default }

/** Optional Haze source state provided by Compose screens with a live backdrop. */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Blends [baseColor] subtly with the active palette [accent] for the smoked translucent glass layer.
 */
fun smokedGlassBaseColor(
	baseColor: Color,
	accent: Color = Color.Unspecified,
	darkTheme: Boolean = baseColor.luminance() < 0.5f,
): Color = if (accent != Color.Unspecified) {
	lerp(baseColor, accent, if (darkTheme) 0.12f else 0.08f)
} else {
	baseColor
}

/**
 * ColorOS 17 Directional Bevel Rim: linear diagonal specular gradient from top-left to bottom-right.
 */
fun liquidGlassRimBrush(darkTheme: Boolean, accent: Color = Color.Unspecified): Brush {
	val topLeftAlpha = if (darkTheme) 0.28f else 0.60f
	val centerAlpha = if (darkTheme) 0.06f else 0.12f
	val bottomRightAlpha = if (darkTheme) 0.14f else 0.25f
	return Brush.linearGradient(
		colors = listOf(
			Color.White.copy(alpha = topLeftAlpha),
			Color.White.copy(alpha = centerAlpha),
			Color.White.copy(alpha = bottomRightAlpha),
		),
		start = Offset.Zero,
		end = Offset.Infinite,
	)
}

/**
 * Applies the ColorOS 17 glass-on-glass elevated finish for nested/unselected chips, secondary tabs,
 * and inner controls sitting on top of a Liquid Glass card. In Solid mode, returns [this] unchanged.
 */
fun Modifier.glassOnGlassSurface(
	config: SurfaceStyleConfig,
	shape: Shape,
	darkTheme: Boolean,
	isFloatingNavBar: Boolean = false,
): Modifier {
	if (!config.isLiquidGlass || !config.appliesTo(isFloatingNavBar)) return this
	val fillColor = if (darkTheme) {
		Color.White.copy(alpha = 0.11f)
	} else {
		Color.Black.copy(alpha = 0.06f)
	}
	val topEdgeBrush = Brush.verticalGradient(
		colors = listOf(
			Color.White.copy(alpha = 0.20f),
			Color.Transparent,
		),
	)
	return this
		.background(fillColor, shape)
		.border(width = 0.75.dp, brush = topEdgeBrush, shape = shape)
}

/**
 * Applies the selected [SurfaceStyleConfig] finish to a Compose surface modifier.
 * When [isLiquidGlass] is true and a [hazeState] is provided, real-time Haze backdrop blur is
 * applied behind the smoked translucent adaptive tint and 1.dp directional bevel rim.
 * In Solid mode, no blur, no bevel rim, and no highlight are applied.
 */
fun Modifier.surfaceStyleFinish(
	config: SurfaceStyleConfig,
	baseColor: Color,
	shape: Shape,
	darkTheme: Boolean = baseColor.luminance() < 0.5f,
	accent: Color = Color.Unspecified,
	isFloatingNavBar: Boolean = false,
	minSolidAlpha: Float = 0.55f,
	hazeState: HazeState? = null,
): Modifier {
	if (!config.appliesTo(isFloatingNavBar)) {
		return this.background(baseColor, shape)
	}
	return if (config.isLiquidGlass) {
		val tintAlpha = config.glassTintAlpha(darkTheme)
		val smokedBase = smokedGlassBaseColor(baseColor = baseColor, accent = accent, darkTheme = darkTheme)
		val blurModifier = if (hazeState != null) {
			Modifier.hazeEffect(
				state = hazeState,
				style = HazeStyle(
					backgroundColor = smokedBase,
					tint = HazeTint(smokedBase.copy(alpha = tintAlpha)),
					blurRadius = config.glassBlurRadiusDp(),
					noiseFactor = 0.03f,
				),
			)
		} else {
			Modifier
		}
		this
			.then(blurModifier)
			.background(smokedBase.copy(alpha = if (hazeState != null) tintAlpha * 0.45f else tintAlpha), shape)
			.border(
				width = 1.dp,
				brush = liquidGlassRimBrush(darkTheme = darkTheme, accent = accent),
				shape = shape,
			)
	} else {
		this.background(baseColor.copy(alpha = config.solidAlpha(minSolidAlpha)), shape)
	}
}

/**
 * Creates a matching Android View [GradientDrawable] for top tabs / category rail surfaces
 * when [SurfaceApplyScope.ENTIRE_UI] is active.
 */
fun SurfaceStyleConfig.createSurfaceDrawable(
	baseColor: Int,
	cornerRadiusPx: Float,
	darkTheme: Boolean,
	strokeWidthPx: Int = 1,
	accentColor: Int = AndroidColor.TRANSPARENT,
): GradientDrawable = GradientDrawable().apply {
	cornerRadius = cornerRadiusPx
	if (!appliesTo(isFloatingNavBar = false)) {
		setColor(baseColor)
		return@apply
	}
	if (isLiquidGlass) {
		val alphaInt = (glassTintAlpha(darkTheme) * 255f).toInt().coerceIn(40, 235)
		setColor(ColorUtils.setAlphaComponent(baseColor, alphaInt))
		val rimColor = if (accentColor != AndroidColor.TRANSPARENT) {
			ColorUtils.blendARGB(AndroidColor.WHITE, accentColor, 0.35f)
		} else {
			AndroidColor.WHITE
		}
		val rimAlpha = if (darkTheme) 72 else 145
		setStroke(strokeWidthPx.coerceAtLeast(1), ColorUtils.setAlphaComponent(rimColor, rimAlpha))
	} else {
		val alphaInt = (solidAlpha(0.55f) * 255f).toInt().coerceIn(90, 255)
		setColor(ColorUtils.setAlphaComponent(baseColor, alphaInt))
	}
}
