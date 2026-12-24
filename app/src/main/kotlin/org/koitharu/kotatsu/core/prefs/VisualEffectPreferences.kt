package org.koitharu.kotatsu.core.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koitharu.kotatsu.R
import javax.inject.Inject
import javax.inject.Singleton

enum class VisualEffectLevel(
	@StringRes val titleResId: Int,
	val surfaceTintFraction: Float,
	val headerElevationDp: Float,
	val outlineAlpha: Int,
) {
	LIGHT(
		R.string.visual_effects_light,
		surfaceTintFraction = 0.025f,
		headerElevationDp = 0f,
		outlineAlpha = 24,
	),
	BALANCED(
		R.string.visual_effects_balanced,
		surfaceTintFraction = 0.12f,
		headerElevationDp = 3f,
		outlineAlpha = 80,
	),
	FULL(
		R.string.visual_effects_full,
		surfaceTintFraction = 0.20f,
		headerElevationDp = 6f,
		outlineAlpha = 120,
	),
}

enum class SurfaceStyle(
	val key: String,
	@StringRes val titleResId: Int,
) {
	SOLID("solid", R.string.surface_style_solid),
	LIQUID_GLASS("liquid_glass", R.string.surface_style_liquid_glass),
	LUMINOUS_GLASS("luminous_glass", R.string.surface_style_luminous_glass);

	companion object {
		fun fromKey(raw: String?): SurfaceStyle =
			entries.firstOrNull { it.key == raw } ?: SOLID
	}
}

enum class SurfaceApplyScope(
	val key: String,
	@StringRes val titleResId: Int,
) {
	ENTIRE_UI("entire_ui", R.string.surface_style_scope_entire_ui),
	FLOATING_ONLY("floating_only", R.string.surface_style_scope_floating_only);

	companion object {
		fun fromKey(raw: String?): SurfaceApplyScope = when (raw) {
			"floating_only", "nav_bar_only" -> FLOATING_ONLY
			"entire_ui" -> ENTIRE_UI
			else -> ENTIRE_UI
		}
	}
}

data class SurfaceProfile(
	val style: SurfaceStyle = SurfaceStyle.SOLID,
	val solidTransparency: Int = VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY,
	val glassLightPass: Int = VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS,
	val glassTransparency: Int = VisualEffectPreferences.DEFAULT_GLASS_TRANSPARENCY,
) {
	val isLiquidGlass: Boolean get() = style == SurfaceStyle.LIQUID_GLASS
	val isLuminousGlass: Boolean get() = style == SurfaceStyle.LUMINOUS_GLASS
	val isGlass: Boolean get() = isLiquidGlass || isLuminousGlass

	/**
	 * Solid mode alpha: 1.0f at 0% transparency down to [minSolidAlpha] at 100%.
	 */
	fun solidAlpha(minSolidAlpha: Float = 0.55f): Float {
		val t = solidTransparency.coerceIn(0, 100) / 100f
		return (1f - t * (1f - minSolidAlpha)).coerceIn(minSolidAlpha, 1f)
	}

	/**
	 * Background fill alpha/opacity for Liquid Glass driven by [glassTransparency]
	 * (0% = dense opaque glass, 100% = ultra-clear glass).
	 */
	fun glassTintAlpha(darkTheme: Boolean): Float {
		val t = glassTransparency.coerceIn(0, 100) / 100f
		return if (darkTheme) {
			(0.86f - t * 0.76f).coerceIn(0.10f, 0.86f)
		} else {
			(0.82f - t * 0.72f).coerceIn(0.10f, 0.82f)
		}
	}

	/**
	 * Glass fill opacity factor driven by [glassTransparency] for Luminous Glass
	 * (1.0f around 50%, denser near 0%, much clearer near 100%).
	 */
	fun glassFillAlphaFactor(): Float {
		val t = glassTransparency.coerceIn(0, 100) / 100f
		return (1.65f - t * 1.40f).coerceIn(0.18f, 1.65f)
	}

	/**
	 * Light-pass scaling factor for Luminous Glass (0.65f at 0% .. 1.35f at 100%, 1.0f around 50%).
	 * Higher light pass reduces the dark frosted veil and increases the luminous accent/white pass.
	 */
	fun luminousBaseAlpha(baseAlpha: Float): Float {
		val t = glassLightPass.coerceIn(0, 100) / 100f
		val scale = 1.35f - t * 0.70f
		return (baseAlpha * scale).coerceIn(0.06f, 0.45f)
	}

	/**
	 * Specular sheen/brightness multiplier driven by [glassLightPass] for Liquid Glass.
	 */
	fun liquidSheenScale(): Float {
		val t = glassLightPass.coerceIn(0, 100) / 100f
		return (0.45f + t * 1.45f).coerceIn(0.45f, 1.90f)
	}

	/**
	 * Accent tint alpha for Luminous Glass scaled by [glassLightPass].
	 */
	fun luminousAccentAlpha(baseAlpha: Float = 0.12f): Float {
		val t = glassLightPass.coerceIn(0, 100) / 100f
		val scale = 0.75f + t * 0.50f
		return (baseAlpha * scale).coerceIn(0.04f, 0.24f)
	}

	/**
	 * Liquid / Luminous Glass backdrop blur radius scaling smoothly between 24.dp and 30.dp
	 * (preserving the high-radius frosted look across light-pass settings).
	 */
	fun glassBlurRadiusFloatDp(): Float {
		val t = glassLightPass.coerceIn(0, 100) / 100f
		return if (isLuminousGlass) {
			24f + t * 6f
		} else {
			18f + t * 16f
		}
	}
}

/**
 * Global visual-intensity preference for the Miyorare visual layer. The preference deliberately
 * changes decoration only; layout, features and data behavior stay identical at every level.
 */
@Singleton
class VisualEffectPreferences @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

	private val mutableLevel = MutableStateFlow(readLevel())
	private val mutableSurfaceApplyScope = MutableStateFlow(readSurfaceApplyScope())
	private val mutableEntireUiStyle = MutableStateFlow(readEntireUiStyle())
	private val mutableEntireUiSolidTransparency = MutableStateFlow(readEntireUiSolidTransparency())
	private val mutableEntireUiGlassLightPass = MutableStateFlow(readEntireUiGlassLightPass())
	private val mutableEntireUiGlassTransparency = MutableStateFlow(readEntireUiGlassTransparency())
	private val mutableNavBarStyle = MutableStateFlow(readNavBarStyle())
	private val mutableNavBarSolidTransparency = MutableStateFlow(readNavBarSolidTransparency())
	private val mutableNavBarGlassLightPass = MutableStateFlow(readNavBarGlassLightPass())
	private val mutableNavBarGlassTransparency = MutableStateFlow(readNavBarGlassTransparency())

	val level: StateFlow<VisualEffectLevel> = mutableLevel.asStateFlow()
	val surfaceApplyScope: StateFlow<SurfaceApplyScope> = mutableSurfaceApplyScope.asStateFlow()
	val entireUiStyle: StateFlow<SurfaceStyle> = mutableEntireUiStyle.asStateFlow()
	val entireUiSolidTransparency: StateFlow<Int> = mutableEntireUiSolidTransparency.asStateFlow()
	val entireUiGlassLightPass: StateFlow<Int> = mutableEntireUiGlassLightPass.asStateFlow()
	val entireUiGlassTransparency: StateFlow<Int> = mutableEntireUiGlassTransparency.asStateFlow()
	val navBarStyle: StateFlow<SurfaceStyle> = mutableNavBarStyle.asStateFlow()
	val navBarSolidTransparency: StateFlow<Int> = mutableNavBarSolidTransparency.asStateFlow()
	val navBarGlassLightPass: StateFlow<Int> = mutableNavBarGlassLightPass.asStateFlow()
	val navBarGlassTransparency: StateFlow<Int> = mutableNavBarGlassTransparency.asStateFlow()

	// Legacy aliases mirroring the Entire UI profile for callers not yet migrated.
	val surfaceStyle: StateFlow<SurfaceStyle> = mutableEntireUiStyle.asStateFlow()
	val solidTransparency: StateFlow<Int> = mutableEntireUiSolidTransparency.asStateFlow()
	val glassLightPass: StateFlow<Int> = mutableEntireUiGlassLightPass.asStateFlow()
	val glassTransparency: StateFlow<Int> = mutableEntireUiGlassTransparency.asStateFlow()

	private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
		when (key) {
			KEY_LEVEL -> mutableLevel.value = readLevel()
			KEY_SURFACE_APPLY_SCOPE -> mutableSurfaceApplyScope.value = readSurfaceApplyScope()
			KEY_ENTIRE_UI_STYLE, KEY_SURFACE_STYLE -> mutableEntireUiStyle.value = readEntireUiStyle()
			KEY_ENTIRE_UI_SOLID_TRANSPARENCY, KEY_SOLID_TRANSPARENCY ->
				mutableEntireUiSolidTransparency.value = readEntireUiSolidTransparency()
			KEY_ENTIRE_UI_GLASS_LIGHT_PASS, KEY_GLASS_LIGHT_PASS ->
				mutableEntireUiGlassLightPass.value = readEntireUiGlassLightPass()
			KEY_ENTIRE_UI_GLASS_TRANSPARENCY, KEY_GLASS_TRANSPARENCY ->
				mutableEntireUiGlassTransparency.value = readEntireUiGlassTransparency()
			KEY_NAV_BAR_STYLE -> mutableNavBarStyle.value = readNavBarStyle()
			KEY_NAV_BAR_SOLID_TRANSPARENCY -> mutableNavBarSolidTransparency.value = readNavBarSolidTransparency()
			KEY_NAV_BAR_GLASS_LIGHT_PASS -> mutableNavBarGlassLightPass.value = readNavBarGlassLightPass()
			KEY_NAV_BAR_GLASS_TRANSPARENCY -> mutableNavBarGlassTransparency.value = readNavBarGlassTransparency()
		}
	}

	init {
		prefs.registerOnSharedPreferenceChangeListener(listener)
	}

	fun setLevel(value: VisualEffectLevel) {
		prefs.edit().putString(KEY_LEVEL, value.name).apply()
	}

	fun setSurfaceApplyScope(value: SurfaceApplyScope) {
		prefs.edit().putString(KEY_SURFACE_APPLY_SCOPE, value.key).apply()
	}

	fun setEntireUiStyle(value: SurfaceStyle) {
		prefs.edit().putString(KEY_ENTIRE_UI_STYLE, value.key).apply()
	}

	fun setEntireUiSolidTransparency(value: Int) {
		prefs.edit().putInt(KEY_ENTIRE_UI_SOLID_TRANSPARENCY, value.coerceIn(0, 100)).apply()
	}

	fun setEntireUiGlassLightPass(value: Int) {
		prefs.edit().putInt(KEY_ENTIRE_UI_GLASS_LIGHT_PASS, value.coerceIn(0, 100)).apply()
	}

	fun setEntireUiGlassTransparency(value: Int) {
		prefs.edit().putInt(KEY_ENTIRE_UI_GLASS_TRANSPARENCY, value.coerceIn(0, 100)).apply()
	}

	fun setNavBarStyle(value: SurfaceStyle) {
		prefs.edit().putString(KEY_NAV_BAR_STYLE, value.key).apply()
	}

	fun setNavBarSolidTransparency(value: Int) {
		prefs.edit().putInt(KEY_NAV_BAR_SOLID_TRANSPARENCY, value.coerceIn(0, 100)).apply()
	}

	fun setNavBarGlassLightPass(value: Int) {
		prefs.edit().putInt(KEY_NAV_BAR_GLASS_LIGHT_PASS, value.coerceIn(0, 100)).apply()
	}

	fun setNavBarGlassTransparency(value: Int) {
		prefs.edit().putInt(KEY_NAV_BAR_GLASS_TRANSPARENCY, value.coerceIn(0, 100)).apply()
	}

	fun setSurfaceStyle(value: SurfaceStyle) = setEntireUiStyle(value)
	fun setSolidTransparency(value: Int) = setEntireUiSolidTransparency(value)
	fun setGlassLightPass(value: Int) = setEntireUiGlassLightPass(value)
	fun setGlassTransparency(value: Int) = setEntireUiGlassTransparency(value)

	private fun readLevel(): VisualEffectLevel {
		val raw = prefs.getString(KEY_LEVEL, null)
		return VisualEffectLevel.entries.firstOrNull { it.name == raw } ?: VisualEffectLevel.BALANCED
	}

	private fun readSurfaceApplyScope(): SurfaceApplyScope =
		SurfaceApplyScope.fromKey(prefs.getString(KEY_SURFACE_APPLY_SCOPE, null))

	private fun readEntireUiStyle(): SurfaceStyle =
		SurfaceStyle.fromKey(prefs.getString(KEY_ENTIRE_UI_STYLE, null) ?: prefs.getString(KEY_SURFACE_STYLE, null))

	private fun readEntireUiSolidTransparency(): Int =
		if (prefs.contains(KEY_ENTIRE_UI_SOLID_TRANSPARENCY)) {
			prefs.getInt(KEY_ENTIRE_UI_SOLID_TRANSPARENCY, DEFAULT_SOLID_TRANSPARENCY)
		} else {
			prefs.getInt(KEY_SOLID_TRANSPARENCY, DEFAULT_SOLID_TRANSPARENCY)
		}.coerceIn(0, 100)

	private fun readEntireUiGlassLightPass(): Int =
		if (prefs.contains(KEY_ENTIRE_UI_GLASS_LIGHT_PASS)) {
			prefs.getInt(KEY_ENTIRE_UI_GLASS_LIGHT_PASS, DEFAULT_GLASS_LIGHT_PASS)
		} else {
			prefs.getInt(KEY_GLASS_LIGHT_PASS, DEFAULT_GLASS_LIGHT_PASS)
		}.coerceIn(0, 100)

	private fun readEntireUiGlassTransparency(): Int =
		if (prefs.contains(KEY_ENTIRE_UI_GLASS_TRANSPARENCY)) {
			prefs.getInt(KEY_ENTIRE_UI_GLASS_TRANSPARENCY, DEFAULT_GLASS_TRANSPARENCY)
		} else {
			prefs.getInt(KEY_GLASS_TRANSPARENCY, DEFAULT_GLASS_TRANSPARENCY)
		}.coerceIn(0, 100)

	private fun readNavBarStyle(): SurfaceStyle =
		SurfaceStyle.fromKey(prefs.getString(KEY_NAV_BAR_STYLE, null) ?: prefs.getString(KEY_SURFACE_STYLE, null))

	private fun readNavBarSolidTransparency(): Int =
		if (prefs.contains(KEY_NAV_BAR_SOLID_TRANSPARENCY)) {
			prefs.getInt(KEY_NAV_BAR_SOLID_TRANSPARENCY, DEFAULT_SOLID_TRANSPARENCY)
		} else {
			prefs.getInt(KEY_SOLID_TRANSPARENCY, DEFAULT_SOLID_TRANSPARENCY)
		}.coerceIn(0, 100)

	private fun readNavBarGlassLightPass(): Int =
		if (prefs.contains(KEY_NAV_BAR_GLASS_LIGHT_PASS)) {
			prefs.getInt(KEY_NAV_BAR_GLASS_LIGHT_PASS, DEFAULT_GLASS_LIGHT_PASS)
		} else {
			prefs.getInt(KEY_GLASS_LIGHT_PASS, DEFAULT_GLASS_LIGHT_PASS)
		}.coerceIn(0, 100)

	private fun readNavBarGlassTransparency(): Int =
		if (prefs.contains(KEY_NAV_BAR_GLASS_TRANSPARENCY)) {
			prefs.getInt(KEY_NAV_BAR_GLASS_TRANSPARENCY, DEFAULT_GLASS_TRANSPARENCY)
		} else {
			prefs.getInt(KEY_GLASS_TRANSPARENCY, DEFAULT_GLASS_TRANSPARENCY)
		}.coerceIn(0, 100)

	companion object {
		const val KEY_LEVEL = "visual_effect_level"
		const val KEY_SURFACE_APPLY_SCOPE = "surface_apply_scope"

		// Independent Entire UI profile keys
		const val KEY_ENTIRE_UI_STYLE = "entire_ui_style"
		const val KEY_ENTIRE_UI_SOLID_TRANSPARENCY = "entire_ui_solid_transparency"
		const val KEY_ENTIRE_UI_GLASS_LIGHT_PASS = "entire_ui_glass_light_pass"
		const val KEY_ENTIRE_UI_GLASS_TRANSPARENCY = "entire_ui_glass_transparency"

		// Independent Navigation bar profile keys
		const val KEY_NAV_BAR_STYLE = "nav_bar_style"
		const val KEY_NAV_BAR_SOLID_TRANSPARENCY = "nav_bar_solid_transparency"
		const val KEY_NAV_BAR_GLASS_LIGHT_PASS = "nav_bar_glass_light_pass"
		const val KEY_NAV_BAR_GLASS_TRANSPARENCY = "nav_bar_glass_transparency"

		// Legacy keys kept for backward compatibility & settings search index
		const val KEY_SURFACE_STYLE = "surface_style"
		const val KEY_SOLID_TRANSPARENCY = "solid_transparency"
		const val KEY_GLASS_LIGHT_PASS = "glass_light_pass"
		const val KEY_GLASS_TRANSPARENCY = "glass_transparency"

		const val DEFAULT_SOLID_TRANSPARENCY = 0
		const val DEFAULT_GLASS_LIGHT_PASS = 35
		const val DEFAULT_GLASS_TRANSPARENCY = 50
	}
}
