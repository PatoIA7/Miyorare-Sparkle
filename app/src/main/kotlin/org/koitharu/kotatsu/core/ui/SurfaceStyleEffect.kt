package org.koitharu.kotatsu.core.ui

import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.preference.PreferenceManager
import androidx.appcompat.R as appcompatR
import com.google.android.material.R as materialR
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koitharu.kotatsu.core.prefs.SurfaceApplyScope
import org.koitharu.kotatsu.core.prefs.SurfaceProfile
import org.koitharu.kotatsu.core.prefs.SurfaceStyle
import org.koitharu.kotatsu.core.prefs.VisualEffectPreferences
import org.koitharu.kotatsu.core.util.ext.getThemeColor

/**
 * Shared snapshot of the user's independent Surface style profiles, observed once at theme/host level.
 */
data class SurfaceStyleConfig(
	val entireUi: SurfaceProfile = SurfaceProfile(),
	val navBar: SurfaceProfile = SurfaceProfile(),
	val applyScope: SurfaceApplyScope = SurfaceApplyScope.ENTIRE_UI,
) {
	// Convenience aliases pointing at the Entire UI profile for legacy callers.
	val style: SurfaceStyle get() = entireUi.style
	val solidTransparency: Int get() = entireUi.solidTransparency
	val glassLightPass: Int get() = entireUi.glassLightPass
	val glassTransparency: Int get() = entireUi.glassTransparency
	val isLiquidGlass: Boolean get() = entireUi.isLiquidGlass
	val isLuminousGlass: Boolean get() = entireUi.isLuminousGlass
	val isGlass: Boolean get() = entireUi.isGlass

	/** Returns the independent profile governing the requested surface. */
	fun profileFor(isFloatingNavBar: Boolean): SurfaceProfile =
		if (isFloatingNavBar) navBar else entireUi

	/** True when the global Entire UI surface style is active (not restricted to the floating nav bar only). */
	val isEntireUiActive: Boolean
		get() = applyScope != SurfaceApplyScope.FLOATING_ONLY

	/** Returns [entireUi] when active globally, or a plain [SurfaceStyle.SOLID] fallback in [SurfaceApplyScope.FLOATING_ONLY] mode. */
	fun effectiveEntireUiProfile(): SurfaceProfile =
		if (isEntireUiActive) entireUi else SurfaceProfile(style = SurfaceStyle.SOLID)

	/** True when View-based non-floating chrome should replace its default background with this surface style. */
	fun shouldOverrideViewSurface(): Boolean =
		isEntireUiActive && (entireUi.isGlass || entireUi.solidTransparency > 0)

	/**
	 * True when floating overlays (dialogs, bottom/side sheets, popup menus) should replace their
	 * default background with this surface style. Not blocked by [SurfaceApplyScope.FLOATING_ONLY].
	 */
	fun shouldOverrideFloatingOverlaySurface(): Boolean =
		entireUi.isGlass || entireUi.solidTransparency > 0

	/**
	 * Both profiles are now independent and always active for their respective target surfaces.
	 */
	fun appliesTo(isFloatingNavBar: Boolean): Boolean =
		if (isFloatingNavBar) true else isEntireUiActive

	fun solidAlpha(minSolidAlpha: Float = 0.55f, isFloatingNavBar: Boolean = false): Float =
		profileFor(isFloatingNavBar).solidAlpha(minSolidAlpha)

	fun glassTintAlpha(darkTheme: Boolean, isFloatingNavBar: Boolean = false): Float =
		profileFor(isFloatingNavBar).glassTintAlpha(darkTheme)

	fun glassBlurRadiusDp(isFloatingNavBar: Boolean = false): Dp =
		profileFor(isFloatingNavBar).glassBlurRadiusFloatDp().dp

	companion object {
		val Default = SurfaceStyleConfig()

		fun single(
			style: SurfaceStyle = SurfaceStyle.SOLID,
			solidTransparency: Int = VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY,
			glassLightPass: Int = VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS,
			glassTransparency: Int = VisualEffectPreferences.DEFAULT_GLASS_TRANSPARENCY,
			applyScope: SurfaceApplyScope = SurfaceApplyScope.ENTIRE_UI,
		): SurfaceStyleConfig {
			val p = SurfaceProfile(
				style = style,
				solidTransparency = solidTransparency.coerceIn(0, 100),
				glassLightPass = glassLightPass.coerceIn(0, 100),
				glassTransparency = glassTransparency.coerceIn(0, 100),
			)
			return SurfaceStyleConfig(entireUi = p, navBar = p, applyScope = applyScope)
		}

		fun fromPreferences(context: Context): SurfaceStyleConfig = SurfaceStyleStore.current(context)
	}
}

val LocalSurfaceStyleConfig = staticCompositionLocalOf { SurfaceStyleConfig.Default }

/** Optional Haze source state provided by Compose screens or MainActivity with a live backdrop. */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Single process-wide reactive source of truth for Surface style preferences.
 * Backed by [SharedPreferences] so every Compose screen (`collectAsState()`), Fragment, Activity,
 * and View updates immediately without restarting the app.
 */
object SurfaceStyleStore {
	private val mutableConfig = MutableStateFlow(SurfaceStyleConfig.Default)
	val config: StateFlow<SurfaceStyleConfig> = mutableConfig.asStateFlow()

	@Volatile
	private var initialized = false
	private var appPrefs: SharedPreferences? = null

	// Strong reference prevents SharedPreferences' WeakHashMap from GC'ing the listener.
	private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
		if (key != null && key in WATCHED_KEYS) {
			mutableConfig.value = readFromPrefs(prefs)
		}
	}

	private val WATCHED_KEYS = setOf(
		VisualEffectPreferences.KEY_SURFACE_APPLY_SCOPE,
		VisualEffectPreferences.KEY_ENTIRE_UI_STYLE,
		VisualEffectPreferences.KEY_ENTIRE_UI_SOLID_TRANSPARENCY,
		VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_LIGHT_PASS,
		VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_TRANSPARENCY,
		VisualEffectPreferences.KEY_NAV_BAR_STYLE,
		VisualEffectPreferences.KEY_NAV_BAR_SOLID_TRANSPARENCY,
		VisualEffectPreferences.KEY_NAV_BAR_GLASS_LIGHT_PASS,
		VisualEffectPreferences.KEY_NAV_BAR_GLASS_TRANSPARENCY,
		VisualEffectPreferences.KEY_SURFACE_STYLE,
		VisualEffectPreferences.KEY_SOLID_TRANSPARENCY,
		VisualEffectPreferences.KEY_GLASS_LIGHT_PASS,
		VisualEffectPreferences.KEY_GLASS_TRANSPARENCY,
	)

	fun init(context: Context) {
		if (initialized) return
		synchronized(this) {
			if (initialized) return
			val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
			appPrefs = prefs
			mutableConfig.value = readFromPrefs(prefs)
			prefs.registerOnSharedPreferenceChangeListener(prefListener)
			initialized = true
		}
	}

	fun observe(context: Context): StateFlow<SurfaceStyleConfig> {
		init(context)
		return config
	}

	fun current(context: Context): SurfaceStyleConfig {
		init(context)
		return mutableConfig.value
	}

	fun refresh(context: Context) {
		init(context)
		appPrefs?.let { mutableConfig.value = readFromPrefs(it) }
	}

	fun setApplyScope(context: Context, scope: SurfaceApplyScope) {
		init(context)
		mutableConfig.value = mutableConfig.value.copy(applyScope = scope)
		appPrefs?.edit { putString(VisualEffectPreferences.KEY_SURFACE_APPLY_SCOPE, scope.key) }
	}

	fun setEntireUiStyle(context: Context, style: SurfaceStyle) {
		init(context)
		val cur = mutableConfig.value
		mutableConfig.value = cur.copy(entireUi = cur.entireUi.copy(style = style))
		appPrefs?.edit {
			putString(VisualEffectPreferences.KEY_ENTIRE_UI_STYLE, style.key)
			putString(VisualEffectPreferences.KEY_SURFACE_STYLE, style.key)
		}
	}

	fun setEntireUiSolidTransparency(context: Context, value: Int) {
		init(context)
		val clamped = value.coerceIn(0, 100)
		val cur = mutableConfig.value
		mutableConfig.value = cur.copy(entireUi = cur.entireUi.copy(solidTransparency = clamped))
		appPrefs?.edit {
			putInt(VisualEffectPreferences.KEY_ENTIRE_UI_SOLID_TRANSPARENCY, clamped)
			putInt(VisualEffectPreferences.KEY_SOLID_TRANSPARENCY, clamped)
		}
	}

	fun setEntireUiGlassLightPass(context: Context, value: Int) {
		init(context)
		val clamped = value.coerceIn(0, 100)
		val cur = mutableConfig.value
		mutableConfig.value = cur.copy(entireUi = cur.entireUi.copy(glassLightPass = clamped))
		appPrefs?.edit {
			putInt(VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_LIGHT_PASS, clamped)
			putInt(VisualEffectPreferences.KEY_GLASS_LIGHT_PASS, clamped)
		}
	}

	fun setEntireUiGlassTransparency(context: Context, value: Int) {
		init(context)
		val clamped = value.coerceIn(0, 100)
		val cur = mutableConfig.value
		mutableConfig.value = cur.copy(entireUi = cur.entireUi.copy(glassTransparency = clamped))
		appPrefs?.edit {
			putInt(VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_TRANSPARENCY, clamped)
			putInt(VisualEffectPreferences.KEY_GLASS_TRANSPARENCY, clamped)
		}
	}

	fun setNavBarStyle(context: Context, style: SurfaceStyle) {
		init(context)
		val cur = mutableConfig.value
		mutableConfig.value = cur.copy(navBar = cur.navBar.copy(style = style))
		appPrefs?.edit { putString(VisualEffectPreferences.KEY_NAV_BAR_STYLE, style.key) }
	}

	fun setNavBarSolidTransparency(context: Context, value: Int) {
		init(context)
		val clamped = value.coerceIn(0, 100)
		val cur = mutableConfig.value
		mutableConfig.value = cur.copy(navBar = cur.navBar.copy(solidTransparency = clamped))
		appPrefs?.edit { putInt(VisualEffectPreferences.KEY_NAV_BAR_SOLID_TRANSPARENCY, clamped) }
	}

	fun setNavBarGlassLightPass(context: Context, value: Int) {
		init(context)
		val clamped = value.coerceIn(0, 100)
		val cur = mutableConfig.value
		mutableConfig.value = cur.copy(navBar = cur.navBar.copy(glassLightPass = clamped))
		appPrefs?.edit { putInt(VisualEffectPreferences.KEY_NAV_BAR_GLASS_LIGHT_PASS, clamped) }
	}

	fun setNavBarGlassTransparency(context: Context, value: Int) {
		init(context)
		val clamped = value.coerceIn(0, 100)
		val cur = mutableConfig.value
		mutableConfig.value = cur.copy(navBar = cur.navBar.copy(glassTransparency = clamped))
		appPrefs?.edit { putInt(VisualEffectPreferences.KEY_NAV_BAR_GLASS_TRANSPARENCY, clamped) }
	}

	private fun readFromPrefs(prefs: SharedPreferences): SurfaceStyleConfig {
		val legacyStyle = prefs.getString(VisualEffectPreferences.KEY_SURFACE_STYLE, null)
		val legacySolid = prefs.getInt(
			VisualEffectPreferences.KEY_SOLID_TRANSPARENCY,
			VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY,
		)
		val legacyGlass = prefs.getInt(
			VisualEffectPreferences.KEY_GLASS_LIGHT_PASS,
			VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS,
		)
		val legacyGlassTransparency = prefs.getInt(
			VisualEffectPreferences.KEY_GLASS_TRANSPARENCY,
			VisualEffectPreferences.DEFAULT_GLASS_TRANSPARENCY,
		)
		val entireUi = SurfaceProfile(
			style = SurfaceStyle.fromKey(prefs.getString(VisualEffectPreferences.KEY_ENTIRE_UI_STYLE, null) ?: legacyStyle),
			solidTransparency = if (prefs.contains(VisualEffectPreferences.KEY_ENTIRE_UI_SOLID_TRANSPARENCY)) {
				prefs.getInt(VisualEffectPreferences.KEY_ENTIRE_UI_SOLID_TRANSPARENCY, VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY)
			} else {
				legacySolid
			}.coerceIn(0, 100),
			glassLightPass = if (prefs.contains(VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_LIGHT_PASS)) {
				prefs.getInt(VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_LIGHT_PASS, VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS)
			} else {
				legacyGlass
			}.coerceIn(0, 100),
			glassTransparency = if (prefs.contains(VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_TRANSPARENCY)) {
				prefs.getInt(VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_TRANSPARENCY, VisualEffectPreferences.DEFAULT_GLASS_TRANSPARENCY)
			} else {
				legacyGlassTransparency
			}.coerceIn(0, 100),
		)
		val navBar = SurfaceProfile(
			style = SurfaceStyle.fromKey(prefs.getString(VisualEffectPreferences.KEY_NAV_BAR_STYLE, null) ?: legacyStyle),
			solidTransparency = if (prefs.contains(VisualEffectPreferences.KEY_NAV_BAR_SOLID_TRANSPARENCY)) {
				prefs.getInt(VisualEffectPreferences.KEY_NAV_BAR_SOLID_TRANSPARENCY, VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY)
			} else {
				legacySolid
			}.coerceIn(0, 100),
			glassLightPass = if (prefs.contains(VisualEffectPreferences.KEY_NAV_BAR_GLASS_LIGHT_PASS)) {
				prefs.getInt(VisualEffectPreferences.KEY_NAV_BAR_GLASS_LIGHT_PASS, VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS)
			} else {
				legacyGlass
			}.coerceIn(0, 100),
			glassTransparency = if (prefs.contains(VisualEffectPreferences.KEY_NAV_BAR_GLASS_TRANSPARENCY)) {
				prefs.getInt(VisualEffectPreferences.KEY_NAV_BAR_GLASS_TRANSPARENCY, VisualEffectPreferences.DEFAULT_GLASS_TRANSPARENCY)
			} else {
				legacyGlassTransparency
			}.coerceIn(0, 100),
		)
		return SurfaceStyleConfig(
			entireUi = entireUi,
			navBar = navBar,
			applyScope = SurfaceApplyScope.fromKey(
				prefs.getString(VisualEffectPreferences.KEY_SURFACE_APPLY_SCOPE, null),
			),
		)
	}
}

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
 * Android View equivalent of [smokedGlassBaseColor].
 */
fun smokedGlassBaseColorInt(
	baseColor: Int,
	accentColor: Int = AndroidColor.TRANSPARENT,
	darkTheme: Boolean = ColorUtils.calculateLuminance(baseColor) < 0.5,
): Int = if (accentColor != AndroidColor.TRANSPARENT) {
	ColorUtils.blendARGB(baseColor, ColorUtils.setAlphaComponent(accentColor, 255), if (darkTheme) 0.12f else 0.08f)
} else {
	baseColor
}

/**
 * Prism-style Directional Bevel Rim: subtle low-contrast specular hairline that blends naturally
 * with dark/AMOLED themes instead of harsh bright white outlines.
 */
fun liquidGlassRimBrush(darkTheme: Boolean, accent: Color = Color.Unspecified): Brush {
	val topLeftAlpha = if (darkTheme) 0.13f else 0.48f
	val centerAlpha = if (darkTheme) 0.02f else 0.10f
	val bottomRightAlpha = if (darkTheme) 0.06f else 0.20f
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
 * Elevated specular rim for the **active/selected** floating glass layer sitting on top of a
 * darker base glass container. Slightly brighter than the base rim so selections read as a
 * distinct upper glass plane without looking opaque or outlined.
 */
fun activeGlassRimBrush(darkTheme: Boolean): Brush {
	val topLeftAlpha = if (darkTheme) 0.24f else 0.62f
	val centerAlpha = if (darkTheme) 0.04f else 0.12f
	val bottomRightAlpha = if (darkTheme) 0.10f else 0.24f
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
 * Returns whether [accent] is effectively black/very dark monochrome (e.g. `#000000` custom accent).
 */
private fun isVeryDarkMonochrome(accent: Color): Boolean {
	val max = maxOf(accent.red, accent.green, accent.blue)
	val min = minOf(accent.red, accent.green, accent.blue)
	val saturation = if (max == 0f) 0f else (max - min) / max
	return saturation <= 0.10f && accent.luminance() < 0.12f
}

/**
 * Returns whether [accent] is unspecified or monochrome (saturation <= 0.10f), so Luminous Glass
 * keeps a pure neutral white/silver tint instead of falling back to Material You pink.
 */
fun isMonochromeAccent(accent: Color): Boolean {
	if (accent == Color.Unspecified) return true
	val max = maxOf(accent.red, accent.green, accent.blue)
	val min = minOf(accent.red, accent.green, accent.blue)
	val saturation = if (max == 0f) 0f else (max - min) / max
	return saturation <= 0.10f
}

fun isMonochromeAccentInt(accentColor: Int): Boolean {
	if (accentColor == AndroidColor.TRANSPARENT) return true
	val r = AndroidColor.red(accentColor) / 255f
	val g = AndroidColor.green(accentColor) / 255f
	val b = AndroidColor.blue(accentColor) / 255f
	val max = maxOf(r, g, b)
	val min = minOf(r, g, b)
	val saturation = if (max == 0f) 0f else (max - min) / max
	return saturation <= 0.10f
}

/**
 * Resolves the adaptive tint color for Luminous Glass: uses [accent] when chromatic,
 * otherwise pure [Color.White] for `#000000` or monochrome accents.
 */
fun luminousAccentOrWhite(accent: Color): Color =
	if (isMonochromeAccent(accent)) Color.White else accent.copy(alpha = 1f)

/**
 * Android View equivalent of [luminousAccentOrWhite].
 */
fun luminousAccentOrWhiteInt(accentColor: Int): Int =
	if (isMonochromeAccentInt(accentColor)) AndroidColor.WHITE
	else ColorUtils.setAlphaComponent(accentColor, 255)

/**
 * Specular Glass Rim for **Luminous glass**: `0.8.dp` vertical-gradient hairline border from
 * `accentOrWhite.copy(alpha = 0.38f)` at the top edge down to `Color.White.copy(alpha = 0.06f)`
 * at the bottom edge.
 */
fun luminousGlassRimBrush(accent: Color = Color.Unspecified): Brush {
	val topColor = luminousAccentOrWhite(accent)
	return Brush.verticalGradient(
		colors = listOf(
			topColor.copy(alpha = 0.38f),
			Color.White.copy(alpha = 0.06f),
		),
	)
}

/**
 * Resolves the adaptive frosted base fill for **Luminous glass** (layered on top of Haze blur):
 * light-passing frosted base `Color(0xFF1E1E1E).copy(0.20f)` + `Color.White.copy(0.12f)` +
 * subtle adaptive tint `accentOrWhite.copy(0.12f)`, scaled by the profile's light-pass slider.
 */
fun luminousGlassTintColor(
	profile: SurfaceProfile,
	accent: Color = Color.Unspecified,
	darkTheme: Boolean = true,
	forLiveHaze: Boolean = true,
): Color {
	val baseDark = Color(0xFF1E1E1E).copy(alpha = profile.luminousBaseAlpha(if (darkTheme) 0.20f else 0.06f))
	val frostedWhite = Color.White.copy(alpha = if (darkTheme) 0.12f else 0.34f)
	val accentTint = luminousAccentOrWhite(accent).copy(alpha = profile.luminousAccentAlpha(0.12f))
	val composed = accentTint.compositeOver(frostedWhite.compositeOver(baseDark))
	val baseAlpha = if (forLiveHaze) {
		profile.luminousBaseAlpha(if (darkTheme) 0.36f else 0.44f)
	} else {
		profile.luminousBaseAlpha(if (darkTheme) 0.46f else 0.54f)
	}
	val finalAlpha = (baseAlpha * profile.glassFillAlphaFactor()).coerceIn(0.08f, 0.86f)
	return composed.copy(alpha = finalAlpha)
}

/**
 * Android View equivalent of [luminousGlassTintColor].
 */
fun luminousGlassTintColorInt(
	profile: SurfaceProfile,
	accentColor: Int = AndroidColor.TRANSPARENT,
	darkTheme: Boolean = true,
): Int {
	val baseDarkAlpha = (profile.luminousBaseAlpha(if (darkTheme) 0.20f else 0.06f) * 255f).toInt().coerceIn(0, 255)
	val baseDark = ColorUtils.setAlphaComponent(AndroidColor.parseColor("#1E1E1E"), baseDarkAlpha)
	val frostedWhiteAlpha = ((if (darkTheme) 0.12f else 0.34f) * 255f).toInt().coerceIn(0, 255)
	val frostedWhite = ColorUtils.setAlphaComponent(AndroidColor.WHITE, frostedWhiteAlpha)
	val accentAlpha = (profile.luminousAccentAlpha(0.12f) * 255f).toInt().coerceIn(0, 255)
	val accentTint = ColorUtils.setAlphaComponent(luminousAccentOrWhiteInt(accentColor), accentAlpha)
	val step1 = ColorUtils.compositeColors(frostedWhite, baseDark)
	val step2 = ColorUtils.compositeColors(accentTint, step1)
	val baseAlpha = profile.luminousBaseAlpha(if (darkTheme) 0.40f else 0.48f)
	val finalAlpha = (baseAlpha * profile.glassFillAlphaFactor() * 255f).toInt().coerceIn(22, 220)
	return ColorUtils.setAlphaComponent(step2, finalAlpha)
}

/**
 * Resolves the **active/selected pill fill color** for Solid, Liquid Glass, and Luminous Glass.
 */
fun activeGlassFillColor(
	accent: Color,
	darkTheme: Boolean,
	style: SurfaceStyle,
): Color {
	val darkMono = isVeryDarkMonochrome(accent)
	val mono = isMonochromeAccent(accent)
	return when (style) {
		SurfaceStyle.LUMINOUS_GLASS -> {
			if (mono || darkMono) {
				Color.White.copy(alpha = 0.28f)
			} else {
				accent.copy(alpha = 0.28f)
			}
		}
		SurfaceStyle.LIQUID_GLASS -> {
			if (darkMono) {
				if (darkTheme) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)
			} else {
				val lifted = lerp(accent, Color.White, if (darkTheme) 0.16f else 0.0f)
				lifted.copy(alpha = if (darkTheme) 0.50f else 0.38f)
			}
		}
		SurfaceStyle.SOLID -> {
			if (darkMono && darkTheme) Color(0xFF34343A) else accent
		}
	}
}

fun activeGlassFillColor(
	accent: Color,
	darkTheme: Boolean,
	isLiquidGlass: Boolean,
): Color = activeGlassFillColor(
	accent = accent,
	darkTheme = darkTheme,
	style = if (isLiquidGlass) SurfaceStyle.LIQUID_GLASS else SurfaceStyle.SOLID,
)

/**
 * Crisp high-contrast text/icon color paired with [activeGlassFillColor].
 */
fun activeGlassContentColor(
	accent: Color,
	darkTheme: Boolean,
	style: SurfaceStyle,
): Color = when (style) {
	SurfaceStyle.LUMINOUS_GLASS -> {
		val fill = activeGlassFillColor(accent, darkTheme, style)
		val backdrop = if (darkTheme) Color(0xFF1E1E1E) else Color(0xFFF2F2F2)
		val effective = fill.compositeOver(backdrop)
		if (effective.luminance() > 0.52f) Color.Black else Color.White
	}
	SurfaceStyle.LIQUID_GLASS -> {
		if (darkTheme) Color.White
		else {
			val fill = activeGlassFillColor(accent, darkTheme, style)
			if (fill.luminance() < 0.5f) Color.White else Color(0xFF111111)
		}
	}
	SurfaceStyle.SOLID -> {
		val fill = activeGlassFillColor(accent, darkTheme, style)
		if (fill.luminance() < 0.5f) Color.White else Color(0xFF111111)
	}
}

fun activeGlassContentColor(
	accent: Color,
	darkTheme: Boolean,
	isLiquidGlass: Boolean,
): Color = activeGlassContentColor(
	accent = accent,
	darkTheme = darkTheme,
	style = if (isLiquidGlass) SurfaceStyle.LIQUID_GLASS else SurfaceStyle.SOLID,
)

/**
 * Applies the elevated **active/selected** glass layer for selected tab pills, active
 * filter chips, active segmented buttons, and the bottom navigation indicator.
 */
fun Modifier.activeGlassPill(
	config: SurfaceStyleConfig,
	accent: Color,
	shape: Shape,
	darkTheme: Boolean,
	isFloatingNavBar: Boolean = false,
): Modifier {
	val profile = config.profileFor(isFloatingNavBar)
	val fillColor = activeGlassFillColor(accent, darkTheme, profile.style)
	if (!profile.isGlass) {
		return this.background(fillColor, shape)
	}
	if (profile.isLuminousGlass) {
		return this
			.background(fillColor, shape)
			.border(width = 0.8.dp, brush = luminousGlassRimBrush(accent), shape = shape)
	}
	val innerSheen = Brush.verticalGradient(
		colors = listOf(
			Color.White.copy(alpha = if (darkTheme) 0.16f else 0.32f),
			Color.Transparent,
		),
	)
	return this
		.background(fillColor, shape)
		.background(innerSheen, shape)
}

/**
 * Applies the subtle glass-on-glass finish for nested/unselected chips, secondary tabs,
 * and inner controls sitting on top of a glass card. In Solid mode, returns [this] unchanged.
 */
fun Modifier.glassOnGlassSurface(
	config: SurfaceStyleConfig,
	shape: Shape,
	darkTheme: Boolean,
	isFloatingNavBar: Boolean = false,
): Modifier {
	val profile = config.profileFor(isFloatingNavBar)
	if (!profile.isGlass) return this
	val fillColor = when {
		profile.isLuminousGlass && darkTheme -> Color.White.copy(alpha = 0.09f)
		profile.isLuminousGlass -> Color.White.copy(alpha = 0.22f)
		darkTheme -> Color.White.copy(alpha = 0.07f)
		else -> Color.Black.copy(alpha = 0.05f)
	}
	return this.background(fillColor, shape)
}

/**
 * Applies the selected [SurfaceStyleConfig] profile finish to a Compose surface modifier.
 * - **Liquid glass**: denser, darker smoked-glass style (unchanged).
 * - **Luminous glass**: high-radius live backdrop blur (`24.dp`–`30.dp`), light-passing frosted
 *   base (`#1E1E1E @ 0.20f` + `White @ 0.12f`) + adaptive `primary`/`Custom accent` tint (`0.12f`,
 *   or neutral white for `#000000`/monochrome), and `0.8.dp` vertical-gradient specular rim.
 * - **Solid**: opaque/semi-opaque flat surface with no blur or rim.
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
	val profile = config.profileFor(isFloatingNavBar)
	return when (profile.style) {
		SurfaceStyle.LUMINOUS_GLASS -> {
			val blurRadius = profile.glassBlurRadiusFloatDp().dp
			val fillFactor = profile.glassFillAlphaFactor()
			val frostedDark = Color(0xFF1E1E1E).copy(
				alpha = (profile.luminousBaseAlpha(if (darkTheme) 0.20f else 0.06f) * fillFactor).coerceIn(0.03f, 0.72f),
			)
			val frostedWhite = Color.White.copy(
				alpha = ((if (darkTheme) 0.12f else 0.34f) * fillFactor).coerceIn(0.03f, 0.65f),
			)
			val accentTint = luminousAccentOrWhite(accent).copy(
				alpha = (profile.luminousAccentAlpha(0.12f) * fillFactor).coerceIn(0.02f, 0.42f),
			)
			val combinedTint = luminousGlassTintColor(profile, accent, darkTheme, forLiveHaze = hazeState != null)
			val baseLayer = if (hazeState != null) {
				Modifier.hazeEffect(
					state = hazeState,
					style = HazeStyle(
						backgroundColor = Color(0xFF1E1E1E),
						tint = HazeTint(combinedTint),
						blurRadius = blurRadius,
						noiseFactor = 0.025f,
					),
				)
			} else {
				Modifier
					.background(frostedDark, shape)
					.background(frostedWhite, shape)
					.background(accentTint, shape)
			}
			this
				.then(baseLayer)
				.border(width = 0.8.dp, brush = luminousGlassRimBrush(accent), shape = shape)
		}
		SurfaceStyle.LIQUID_GLASS -> {
			val tintAlpha = profile.glassTintAlpha(darkTheme)
			val sheenScale = profile.liquidSheenScale()
			val smokedBase = smokedGlassBaseColor(baseColor = baseColor, accent = accent, darkTheme = darkTheme)
			val sheenBrush = Brush.linearGradient(
				colors = listOf(
					Color.White.copy(alpha = ((if (darkTheme) 0.07f else 0.20f) * sheenScale).coerceIn(0.02f, 0.45f)),
					Color.White.copy(alpha = 0.0f),
					Color.White.copy(alpha = ((if (darkTheme) 0.025f else 0.08f) * sheenScale).coerceIn(0.01f, 0.22f)),
				),
				start = Offset.Zero,
				end = Offset.Infinite,
			)
			val baseLayer = if (hazeState != null) {
				Modifier.hazeEffect(
					state = hazeState,
					style = HazeStyle(
						backgroundColor = smokedBase,
						tint = HazeTint(smokedBase.copy(alpha = tintAlpha)),
						blurRadius = profile.glassBlurRadiusFloatDp().dp,
						noiseFactor = 0.03f,
					),
				)
			} else {
				Modifier.background(smokedBase.copy(alpha = tintAlpha), shape)
			}
			this
				.then(baseLayer)
				.background(sheenBrush, shape)
		}
		SurfaceStyle.SOLID -> {
			this.background(baseColor.copy(alpha = profile.solidAlpha(minSolidAlpha)), shape)
		}
	}
}

/**
 * Custom Android View [Drawable] that renders smoked translucent glass, or Luminous Glass with
 * an optional `0.8.dp` vertical-gradient specular hairline rim.
 */
class LiquidGlassSurfaceDrawable(
	private val fillColor: Int,
	private val cornerRadiusPx: Float,
	private val strokeWidthPx: Float,
	private val darkTheme: Boolean,
	private val elevated: Boolean = false,
	private val rimTopColor: Int = AndroidColor.TRANSPARENT,
	private val rimBottomColor: Int = AndroidColor.TRANSPARENT,
) : Drawable() {

	private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.FILL
		color = fillColor
	}
	private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		strokeWidth = strokeWidthPx.coerceAtLeast(1f)
	}
	private val rect = RectF()
	private var lastHeight = -1

	override fun draw(canvas: Canvas) {
		val b = bounds
		if (b.isEmpty) return
		val halfStroke = rimPaint.strokeWidth / 2f
		rect.set(
			b.left + halfStroke,
			b.top + halfStroke,
			b.right - halfStroke,
			b.bottom - halfStroke,
		)
		val r = cornerRadiusPx.coerceAtMost(minOf(rect.width(), rect.height()) / 2f)
		canvas.drawRoundRect(rect, r, r, fillPaint)
		if (rimTopColor != AndroidColor.TRANSPARENT || rimBottomColor != AndroidColor.TRANSPARENT) {
			if (b.height() != lastHeight) {
				lastHeight = b.height()
				rimPaint.shader = LinearGradient(
					0f,
					rect.top,
					0f,
					rect.bottom,
					rimTopColor,
					rimBottomColor,
					Shader.TileMode.CLAMP,
				)
			}
			canvas.drawRoundRect(rect, r, r, rimPaint)
		}
	}

	override fun setAlpha(alpha: Int) {
		fillPaint.alpha = alpha
		rimPaint.alpha = alpha
		invalidateSelf()
	}

	override fun setColorFilter(colorFilter: ColorFilter?) {
		fillPaint.colorFilter = colorFilter
		rimPaint.colorFilter = colorFilter
		invalidateSelf()
	}

	@Deprecated("Deprecated in Java")
	override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Android View equivalent of [activeGlassFillColor].
 */
fun activeGlassFillColorInt(
	accentColor: Int,
	darkTheme: Boolean,
	style: SurfaceStyle,
): Int {
	val r = AndroidColor.red(accentColor) / 255f
	val g = AndroidColor.green(accentColor) / 255f
	val b = AndroidColor.blue(accentColor) / 255f
	val max = maxOf(r, g, b)
	val min = minOf(r, g, b)
	val sat = if (max == 0f) 0f else (max - min) / max
	val lum = ColorUtils.calculateLuminance(accentColor)
	val darkMono = sat <= 0.10f && lum < 0.12
	val mono = sat <= 0.10f
	return when (style) {
		SurfaceStyle.LUMINOUS_GLASS -> {
			if (mono || darkMono) {
				ColorUtils.setAlphaComponent(AndroidColor.WHITE, 71) // 0.28f
			} else {
				ColorUtils.setAlphaComponent(accentColor, 71) // 0.28f
			}
		}
		SurfaceStyle.LIQUID_GLASS -> {
			if (darkMono) {
				if (darkTheme) ColorUtils.setAlphaComponent(AndroidColor.WHITE, 56) // ~0.22f
				else ColorUtils.setAlphaComponent(AndroidColor.BLACK, 36)           // ~0.14f
			} else {
				val lifted = ColorUtils.blendARGB(
					ColorUtils.setAlphaComponent(accentColor, 255),
					AndroidColor.WHITE,
					if (darkTheme) 0.16f else 0f,
				)
				ColorUtils.setAlphaComponent(lifted, if (darkTheme) 128 else 97)    // ~0.50f / ~0.38f
			}
		}
		SurfaceStyle.SOLID -> {
			if (darkMono && darkTheme) AndroidColor.parseColor("#34343A") else ColorUtils.setAlphaComponent(accentColor, 255)
		}
	}
}

fun activeGlassFillColorInt(
	accentColor: Int,
	darkTheme: Boolean,
	isLiquidGlass: Boolean,
): Int = activeGlassFillColorInt(
	accentColor = accentColor,
	darkTheme = darkTheme,
	style = if (isLiquidGlass) SurfaceStyle.LIQUID_GLASS else SurfaceStyle.SOLID,
)

/**
 * Android View equivalent of [activeGlassContentColor].
 */
fun activeGlassContentColorInt(
	accentColor: Int,
	darkTheme: Boolean,
	style: SurfaceStyle,
): Int = when (style) {
	SurfaceStyle.LUMINOUS_GLASS -> {
		val fill = activeGlassFillColorInt(accentColor, darkTheme, style)
		val backdrop = if (darkTheme) AndroidColor.parseColor("#1E1E1E") else AndroidColor.parseColor("#F2F2F2")
		val effective = ColorUtils.compositeColors(fill, backdrop)
		if (ColorUtils.calculateLuminance(effective) > 0.52) AndroidColor.BLACK else AndroidColor.WHITE
	}
	SurfaceStyle.LIQUID_GLASS -> {
		if (darkTheme) AndroidColor.WHITE
		else {
			val fill = activeGlassFillColorInt(accentColor, darkTheme, style)
			if (ColorUtils.calculateLuminance(ColorUtils.setAlphaComponent(fill, 255)) < 0.5) {
				AndroidColor.WHITE
			} else {
				AndroidColor.parseColor("#111111")
			}
		}
	}
	SurfaceStyle.SOLID -> {
		val fill = activeGlassFillColorInt(accentColor, darkTheme, style)
		if (ColorUtils.calculateLuminance(ColorUtils.setAlphaComponent(fill, 255)) < 0.5) {
			AndroidColor.WHITE
		} else {
			AndroidColor.parseColor("#111111")
		}
	}
}

fun activeGlassContentColorInt(
	accentColor: Int,
	darkTheme: Boolean,
	isLiquidGlass: Boolean,
): Int = activeGlassContentColorInt(
	accentColor = accentColor,
	darkTheme = darkTheme,
	style = if (isLiquidGlass) SurfaceStyle.LIQUID_GLASS else SurfaceStyle.SOLID,
)

/**
 * Creates a matching Android View [Drawable] for cards, search bars, sticky headers, bottom sheets,
 * and popup menus using the independent **Entire UI** profile.
 */
fun SurfaceStyleConfig.createSurfaceDrawable(
	baseColor: Int,
	cornerRadiusPx: Float,
	darkTheme: Boolean,
	strokeWidthPx: Int = 1,
	accentColor: Int = AndroidColor.TRANSPARENT,
	ignoreApplyScope: Boolean = false,
): Drawable {
	val profile = if (ignoreApplyScope) entireUi else effectiveEntireUiProfile()
	val resolvedBase = resolveGlassBaseColor(baseColor, darkTheme, profile.isGlass)
	return when (profile.style) {
		SurfaceStyle.LUMINOUS_GLASS -> {
			val topColor = ColorUtils.setAlphaComponent(luminousAccentOrWhiteInt(accentColor), 97) // 0.38f
			val bottomColor = ColorUtils.setAlphaComponent(AndroidColor.WHITE, 15) // 0.06f
			LiquidGlassSurfaceDrawable(
				fillColor = luminousGlassTintColorInt(profile, accentColor, darkTheme),
				cornerRadiusPx = cornerRadiusPx,
				strokeWidthPx = strokeWidthPx.coerceAtLeast(1) * 0.8f,
				darkTheme = darkTheme,
				elevated = false,
				rimTopColor = topColor,
				rimBottomColor = bottomColor,
			)
		}
		SurfaceStyle.LIQUID_GLASS -> {
			val smokedBase = smokedGlassBaseColorInt(resolvedBase, accentColor, darkTheme)
			val alphaInt = (profile.glassTintAlpha(darkTheme) * 255f).toInt().coerceIn(0, 255)
			LiquidGlassSurfaceDrawable(
				fillColor = ColorUtils.setAlphaComponent(smokedBase, alphaInt),
				cornerRadiusPx = cornerRadiusPx,
				strokeWidthPx = strokeWidthPx.coerceAtLeast(1).toFloat(),
				darkTheme = darkTheme,
				elevated = false,
			)
		}
		SurfaceStyle.SOLID -> {
			GradientDrawable().apply {
				cornerRadius = cornerRadiusPx
				val alphaInt = (profile.solidAlpha(0.55f) * 255f).toInt().coerceIn(90, 255)
				setColor(ColorUtils.setAlphaComponent(resolvedBase, alphaInt))
			}
		}
	}
}

/**
 * Creates a matching Android View [Drawable] with independent top/bottom corner radii (useful for
 * bottom sheets where only the top corners are rounded).
 */
fun SurfaceStyleConfig.createSurfaceDrawable(
	baseColor: Int,
	topCornerRadiusPx: Float,
	bottomCornerRadiusPx: Float,
	darkTheme: Boolean,
	strokeWidthPx: Int = 1,
	accentColor: Int = AndroidColor.TRANSPARENT,
	ignoreApplyScope: Boolean = false,
): Drawable {
	val drawable = createSurfaceDrawable(
		baseColor = baseColor,
		cornerRadiusPx = topCornerRadiusPx,
		darkTheme = darkTheme,
		strokeWidthPx = strokeWidthPx,
		accentColor = accentColor,
		ignoreApplyScope = ignoreApplyScope,
	)
	if (drawable is GradientDrawable && topCornerRadiusPx != bottomCornerRadiusPx) {
		drawable.cornerRadii = floatArrayOf(
			topCornerRadiusPx, topCornerRadiusPx,
			topCornerRadiusPx, topCornerRadiusPx,
			bottomCornerRadiusPx, bottomCornerRadiusPx,
			bottomCornerRadiusPx, bottomCornerRadiusPx,
		)
	}
	return drawable
}

/**
 * Lifts pure `#000000` AMOLED surfaces slightly so glass translucency, highlights, and borders
 * remain visible instead of collapsing into flat black, while preserving dark contrast for text/icons.
 */
private fun resolveGlassBaseColor(
	baseColor: Int,
	darkTheme: Boolean,
	isGlass: Boolean,
): Int {
	if (!darkTheme || !isGlass) return baseColor
	val rgb = baseColor and 0x00FFFFFF
	return if (rgb == 0x000000) {
		ColorUtils.setAlphaComponent(0x141418, AndroidColor.alpha(baseColor).takeIf { it > 0 } ?: 255)
	} else {
		baseColor
	}
}

private fun Context.isNightModeActive(): Boolean =
	(resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/**
 * Creates an elevated **active/selected** Android View [Drawable] for active pills, tabs, and chips
 * sitting on top of a glass base container.
 */
fun SurfaceStyleConfig.createActiveGlassDrawable(
	accentColor: Int,
	cornerRadiusPx: Float,
	darkTheme: Boolean,
	strokeWidthPx: Int = 1,
	isFloatingNavBar: Boolean = false,
): Drawable {
	val profile = if (isFloatingNavBar) navBar else effectiveEntireUiProfile()
	val fill = activeGlassFillColorInt(accentColor, darkTheme, profile.style)
	return when (profile.style) {
		SurfaceStyle.LUMINOUS_GLASS -> {
			val topColor = ColorUtils.setAlphaComponent(luminousAccentOrWhiteInt(accentColor), 97) // 0.38f
			val bottomColor = ColorUtils.setAlphaComponent(AndroidColor.WHITE, 15) // 0.06f
			LiquidGlassSurfaceDrawable(
				fillColor = fill,
				cornerRadiusPx = cornerRadiusPx,
				strokeWidthPx = strokeWidthPx.coerceAtLeast(1) * 0.8f,
				darkTheme = darkTheme,
				elevated = true,
				rimTopColor = topColor,
				rimBottomColor = bottomColor,
			)
		}
		SurfaceStyle.LIQUID_GLASS -> {
			LiquidGlassSurfaceDrawable(
				fillColor = fill,
				cornerRadiusPx = cornerRadiusPx,
				strokeWidthPx = strokeWidthPx.coerceAtLeast(1).toFloat(),
				darkTheme = darkTheme,
				elevated = true,
			)
		}
		SurfaceStyle.SOLID -> {
			GradientDrawable().apply {
				cornerRadius = cornerRadiusPx
				setColor(fill)
			}
		}
	}
}

/**
 * Applies the independent **Entire UI** surface finish directly to any Android View container.
 */
fun View.applyEntireUiSurfaceStyle(
	baseColor: Int,
	cornerRadiusDp: Float,
	darkTheme: Boolean,
	accentColor: Int = AndroidColor.TRANSPARENT,
	config: SurfaceStyleConfig = SurfaceStyleConfig.fromPreferences(context),
) {
	val density = resources.displayMetrics.density
	background = config.createSurfaceDrawable(
		baseColor = baseColor,
		cornerRadiusPx = cornerRadiusDp * density,
		darkTheme = darkTheme,
		strokeWidthPx = density.toInt().coerceAtLeast(1),
		accentColor = accentColor,
	)
}

/**
 * Clears opaque inner backgrounds inside an AppCompat/Material [Dialog] so the glass/translucent
 * window drawable applied by [applyToDialogWindow] is not covered up by `parentPanel`, inner panels,
 * or a custom ViewBinding root.
 */
fun clearOpaqueDialogBackgrounds(dialog: Dialog, contentRoot: View? = null) {
	val window = dialog.window ?: return
	val panelIds = intArrayOf(
		appcompatR.id.parentPanel,
		appcompatR.id.topPanel,
		appcompatR.id.contentPanel,
		appcompatR.id.buttonPanel,
		appcompatR.id.customPanel,
		appcompatR.id.custom,
		android.R.id.content,
	)
	for (id in panelIds) {
		window.findViewById<View>(id)?.background = null
	}
	if (contentRoot != null) {
		contentRoot.background = null
	}
}

/**
 * Ensures positive, negative, and neutral dialog action buttons (and title/message) maintain
 * at least 4.5:1 WCAG contrast across Solid, Liquid Glass, and Luminous Glass styles.
 */
fun ensureHighContrastDialogButtons(dialog: Dialog) {
	val alert = dialog as? androidx.appcompat.app.AlertDialog ?: return
	val context = dialog.context
	val darkTheme = context.isNightModeActive()
	val bgBase = if (darkTheme) 0xFF1A1A1E.toInt() else 0xFFF5F5F7.toInt()
	val onSurface = context.getThemeColor(
		materialR.attr.colorOnSurface,
		fallback = if (darkTheme) 0xFFF2F2F2.toInt() else 0xFF1C1B1F.toInt(),
	)
	val primary = context.getThemeColor(appcompatR.attr.colorPrimary, fallback = onSurface)
	val buttonColor = if (ColorUtils.calculateContrast(primary, bgBase) >= 4.5) primary else onSurface
	val secondaryButtonColor = if (darkTheme) 0xFFD0D2DA.toInt() else onSurface
	alert.getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setTextColor(buttonColor)
	alert.getButton(android.content.DialogInterface.BUTTON_NEGATIVE)?.setTextColor(secondaryButtonColor)
	alert.getButton(android.content.DialogInterface.BUTTON_NEUTRAL)?.setTextColor(secondaryButtonColor)
	alert.findViewById<android.widget.TextView>(appcompatR.id.alertTitle)?.setTextColor(onSurface)
	alert.findViewById<android.widget.TextView>(android.R.id.message)?.setTextColor(
		if (darkTheme) 0xFFD8DAE2.toInt() else onSurface,
	)
}

/**
 * Applies the active surface finish to a floating Android [Dialog] window (used by
 * [AlertDialogFragment] and [buildAlertDialog]). Dialogs are floating overlays so this is not
 * blocked by [SurfaceApplyScope.FLOATING_ONLY]; only no-ops when using fully opaque [SurfaceStyle.SOLID].
 */
fun SurfaceStyleConfig.applyToDialogWindow(
	dialog: Dialog,
	cornerRadiusDp: Float = 28f,
	contentRoot: View? = null,
) {
	val window = dialog.window
	ensureHighContrastDialogButtons(dialog)
	window?.decorView?.post {
		ensureHighContrastDialogButtons(dialog)
	}
	if (!shouldOverrideFloatingOverlaySurface()) return
	if (window == null) return
	val context = dialog.context
	val density = context.resources.displayMetrics.density
	val darkTheme = context.isNightModeActive()
	val rawBase = context.getThemeColor(
		materialR.attr.colorSurfaceContainerHigh,
		fallback = context.getThemeColor(materialR.attr.colorSurface, if (darkTheme) 0xFF1A1A1E.toInt() else 0xFFF5F5F7.toInt()),
	)
	val accent = context.getThemeColor(appcompatR.attr.colorPrimary, AndroidColor.TRANSPARENT)
	window.setBackgroundDrawable(
		createSurfaceDrawable(
			baseColor = rawBase,
			cornerRadiusPx = cornerRadiusDp * density,
			darkTheme = darkTheme,
			strokeWidthPx = density.toInt().coerceAtLeast(1),
			accentColor = accent,
			ignoreApplyScope = true,
		),
	)
	clearOpaqueDialogBackgrounds(dialog, contentRoot)
	window.decorView.post {
		clearOpaqueDialogBackgrounds(dialog, contentRoot)
		ensureHighContrastDialogButtons(dialog)
	}
	if (entireUi.isGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
		runCatching {
			window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
			window.attributes = window.attributes.apply {
				blurBehindRadius = (20f * density).toInt().coerceAtLeast(1)
			}
		}
	}
}

/**
 * Applies the active surface finish to a floating bottom/side sheet container view (used by
 * [BaseAdaptiveSheet]). Sheets are floating overlays so this is not blocked by
 * [SurfaceApplyScope.FLOATING_ONLY]. Lifts strict `#000000` AMOLED backgrounds when glass is active
 * so tints, highlights, and borders remain visible while preserving readable text and icons.
 */
fun SurfaceStyleConfig.applyToSheetView(
	sheetView: View,
	window: Window? = null,
	cornerRadiusDp: Float = 28f,
	roundBottomCorners: Boolean = false,
) {
	if (!shouldOverrideFloatingOverlaySurface()) return
	val context = sheetView.context
	val density = context.resources.displayMetrics.density
	val darkTheme = context.isNightModeActive()
	val rawBase = context.getThemeColor(
		materialR.attr.colorSurfaceContainerLow,
		fallback = context.getThemeColor(materialR.attr.colorSurface, if (darkTheme) 0xFF16161A.toInt() else 0xFFF5F5F7.toInt()),
	)
	val accent = context.getThemeColor(appcompatR.attr.colorPrimary, AndroidColor.TRANSPARENT)
	val topRadiusPx = cornerRadiusDp * density
	val bottomRadiusPx = if (roundBottomCorners) topRadiusPx else 0f
	sheetView.background = createSurfaceDrawable(
		baseColor = rawBase,
		topCornerRadiusPx = topRadiusPx,
		bottomCornerRadiusPx = bottomRadiusPx,
		darkTheme = darkTheme,
		strokeWidthPx = density.toInt().coerceAtLeast(1),
		accentColor = accent,
		ignoreApplyScope = true,
	)
	sheetView.clipToOutline = true
	if (window != null && entireUi.isGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
		runCatching {
			window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
			window.attributes = window.attributes.apply {
				blurBehindRadius = (22f * density).toInt().coerceAtLeast(1)
			}
		}
	}
}

/**
 * Applies subtle global window tinting on an Activity [Window] when **Entire UI** glass is active,
 * ensuring strict `#000000` AMOLED backgrounds do not swallow translucent glass chrome.
 */
fun SurfaceStyleConfig.applyToActivityWindow(
	window: Window,
	context: Context,
) {
	if (!shouldOverrideViewSurface() || !entireUi.isGlass) return
	val darkTheme = context.isNightModeActive()
	val rawBase = context.getThemeColor(
		android.R.attr.colorBackground,
		fallback = if (darkTheme) AndroidColor.BLACK else 0xFFF5F5F7.toInt(),
	)
	val accent = context.getThemeColor(appcompatR.attr.colorPrimary, AndroidColor.TRANSPARENT)
	val resolvedBase = resolveGlassBaseColor(rawBase, darkTheme, isGlass = true)
	val tintedBackground = when (entireUi.style) {
		SurfaceStyle.LUMINOUS_GLASS -> {
			val tint = luminousGlassTintColorInt(entireUi, accent, darkTheme)
			ColorUtils.compositeColors(
				ColorUtils.setAlphaComponent(tint, if (darkTheme) 56 else 40),
				resolvedBase,
			)
		}
		SurfaceStyle.LIQUID_GLASS -> {
			val smoked = smokedGlassBaseColorInt(resolvedBase, accent, darkTheme)
			ColorUtils.compositeColors(
				ColorUtils.setAlphaComponent(smoked, if (darkTheme) 64 else 48),
				resolvedBase,
			)
		}
		SurfaceStyle.SOLID -> resolvedBase
	}
	window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(tintedBackground))
}

/**
 * Applies the active surface finish to an AndroidX [androidx.appcompat.widget.PopupMenu].
 * Safe to call both **before** and **after** `show()`. Popup menus are floating overlays so this
 * is not blocked by [SurfaceApplyScope.FLOATING_ONLY].
 */
fun SurfaceStyleConfig.applyToPopupMenu(
	popup: androidx.appcompat.widget.PopupMenu,
	context: Context,
	cornerRadiusDp: Float = 18f,
) {
	if (!shouldOverrideFloatingOverlaySurface()) return
	runCatching {
		val helperField = androidx.appcompat.widget.PopupMenu::class.java.getDeclaredField("mPopup")
			.apply { isAccessible = true }
		val helper = helperField.get(popup) ?: return
		val getPopup = helper.javaClass.getMethod("getPopup")
		val standardPopup = getPopup.invoke(helper) ?: return
		val listPopupField = standardPopup.javaClass.getDeclaredField("mPopup")
			.apply { isAccessible = true }
		val listPopup = listPopupField.get(standardPopup) as? androidx.appcompat.widget.ListPopupWindow ?: return
		val density = context.resources.displayMetrics.density
		val darkTheme = context.isNightModeActive()
		val rawBase = context.getThemeColor(
			materialR.attr.colorSurfaceContainerHigh,
			fallback = context.getThemeColor(materialR.attr.colorSurface, if (darkTheme) 0xFF1A1A1E.toInt() else 0xFFF5F5F7.toInt()),
		)
		val accent = context.getThemeColor(appcompatR.attr.colorPrimary, AndroidColor.TRANSPARENT)
		val drawable = createSurfaceDrawable(
			baseColor = rawBase,
			cornerRadiusPx = cornerRadiusDp * density,
			darkTheme = darkTheme,
			strokeWidthPx = density.toInt().coerceAtLeast(1),
			accentColor = accent,
			ignoreApplyScope = true,
		)
		listPopup.setBackgroundDrawable(drawable)
		// Also update the underlying PopupWindow directly if it has already been created.
		runCatching {
			val popupWindowField = androidx.appcompat.widget.ListPopupWindow::class.java.getDeclaredField("mPopup")
				.apply { isAccessible = true }
			val popupWindow = popupWindowField.get(listPopup) as? android.widget.PopupWindow
			popupWindow?.setBackgroundDrawable(drawable)
		}
	}
}
