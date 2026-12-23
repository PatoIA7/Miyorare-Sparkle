package org.koitharu.kotatsu.core.ui

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
	 * Liquid Glass smoked tint alpha: denser at 0% light pass, clearer at 100%.
	 */
	fun glassTintAlpha(darkTheme: Boolean): Float {
		val t = glassLightPass.coerceIn(0, 100) / 100f
		return if (darkTheme) {
			(0.84f - t * 0.54f).coerceIn(0.24f, 0.88f)
		} else {
			(0.86f - t * 0.52f).coerceIn(0.28f, 0.90f)
		}
	}

	/**
	 * Liquid Glass backdrop blur radius scaling with [glassLightPass].
	 */
	fun glassBlurRadiusDp(): Dp {
		val t = glassLightPass.coerceIn(0, 100) / 100f
		return (8f + t * 18f).dp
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
 * Returns a subtle 1.dp top/bottom specular highlight border brush for Liquid Glass surfaces.
 */
fun liquidGlassRimBrush(darkTheme: Boolean, accent: Color = Color.Unspecified): Brush {
	val topAlpha = if (darkTheme) 0.34f else 0.72f
	val midAlpha = if (darkTheme) 0.06f else 0.18f
	val bottomColor = if (accent != Color.Unspecified) {
		accent.copy(alpha = if (darkTheme) 0.24f else 0.28f)
	} else {
		Color.White.copy(alpha = if (darkTheme) 0.18f else 0.42f)
	}
	return Brush.verticalGradient(
		colors = listOf(
			Color.White.copy(alpha = topAlpha),
			Color.White.copy(alpha = midAlpha),
			bottomColor,
		),
	)
}

/**
 * Applies the selected [SurfaceStyleConfig] finish to a Compose surface modifier.
 * When [isLiquidGlass] is true and a [hazeState] is provided, real-time Haze backdrop blur is
 * applied behind the smoked translucent tint and 1.dp specular highlight border.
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
		val blurModifier = if (hazeState != null) {
			Modifier.hazeEffect(
				state = hazeState,
				style = HazeStyle(
					backgroundColor = baseColor,
					tint = HazeTint(baseColor.copy(alpha = tintAlpha)),
					blurRadius = config.glassBlurRadiusDp(),
					noiseFactor = 0.04f,
				),
			)
		} else {
			Modifier
		}
		this
			.then(blurModifier)
			.background(baseColor.copy(alpha = if (hazeState != null) tintAlpha * 0.45f else tintAlpha), shape)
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
