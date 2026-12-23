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
	LIQUID_GLASS("liquid_glass", R.string.surface_style_liquid_glass);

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
	private val mutableSurfaceStyle = MutableStateFlow(readSurfaceStyle())
	private val mutableSolidTransparency = MutableStateFlow(readSolidTransparency())
	private val mutableGlassLightPass = MutableStateFlow(readGlassLightPass())
	private val mutableSurfaceApplyScope = MutableStateFlow(readSurfaceApplyScope())

	val level: StateFlow<VisualEffectLevel> = mutableLevel.asStateFlow()
	val surfaceStyle: StateFlow<SurfaceStyle> = mutableSurfaceStyle.asStateFlow()
	val solidTransparency: StateFlow<Int> = mutableSolidTransparency.asStateFlow()
	val glassLightPass: StateFlow<Int> = mutableGlassLightPass.asStateFlow()
	val surfaceApplyScope: StateFlow<SurfaceApplyScope> = mutableSurfaceApplyScope.asStateFlow()

	private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
		when (key) {
			KEY_LEVEL -> mutableLevel.value = readLevel()
			KEY_SURFACE_STYLE -> mutableSurfaceStyle.value = readSurfaceStyle()
			KEY_SOLID_TRANSPARENCY -> mutableSolidTransparency.value = readSolidTransparency()
			KEY_GLASS_LIGHT_PASS -> mutableGlassLightPass.value = readGlassLightPass()
			KEY_SURFACE_APPLY_SCOPE -> mutableSurfaceApplyScope.value = readSurfaceApplyScope()
		}
	}

	init {
		prefs.registerOnSharedPreferenceChangeListener(listener)
	}

	fun setLevel(value: VisualEffectLevel) {
		prefs.edit().putString(KEY_LEVEL, value.name).apply()
	}

	fun setSurfaceStyle(value: SurfaceStyle) {
		prefs.edit().putString(KEY_SURFACE_STYLE, value.key).apply()
	}

	fun setSolidTransparency(value: Int) {
		prefs.edit().putInt(KEY_SOLID_TRANSPARENCY, value.coerceIn(0, 100)).apply()
	}

	fun setGlassLightPass(value: Int) {
		prefs.edit().putInt(KEY_GLASS_LIGHT_PASS, value.coerceIn(0, 100)).apply()
	}

	fun setSurfaceApplyScope(value: SurfaceApplyScope) {
		prefs.edit().putString(KEY_SURFACE_APPLY_SCOPE, value.key).apply()
	}

	private fun readLevel(): VisualEffectLevel {
		val raw = prefs.getString(KEY_LEVEL, null)
		return VisualEffectLevel.entries.firstOrNull { it.name == raw } ?: VisualEffectLevel.BALANCED
	}

	private fun readSurfaceStyle(): SurfaceStyle =
		SurfaceStyle.fromKey(prefs.getString(KEY_SURFACE_STYLE, null))

	private fun readSolidTransparency(): Int =
		prefs.getInt(KEY_SOLID_TRANSPARENCY, DEFAULT_SOLID_TRANSPARENCY).coerceIn(0, 100)

	private fun readGlassLightPass(): Int =
		prefs.getInt(KEY_GLASS_LIGHT_PASS, DEFAULT_GLASS_LIGHT_PASS).coerceIn(0, 100)

	private fun readSurfaceApplyScope(): SurfaceApplyScope =
		SurfaceApplyScope.fromKey(prefs.getString(KEY_SURFACE_APPLY_SCOPE, null))

	companion object {
		const val KEY_LEVEL = "visual_effect_level"
		const val KEY_SURFACE_STYLE = "surface_style"
		const val KEY_SOLID_TRANSPARENCY = "solid_transparency"
		const val KEY_GLASS_LIGHT_PASS = "glass_light_pass"
		const val KEY_SURFACE_APPLY_SCOPE = "surface_apply_scope"

		const val DEFAULT_SOLID_TRANSPARENCY = 0
		const val DEFAULT_GLASS_LIGHT_PASS = 35
	}
}
