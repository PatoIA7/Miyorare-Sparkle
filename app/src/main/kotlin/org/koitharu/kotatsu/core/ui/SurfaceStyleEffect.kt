package org.koitharu.kotatsu.core.ui

import android.content.Context
import android.content.SharedPreferences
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
import android.view.View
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
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.preference.PreferenceManager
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
	val isLiquidGlass: Boolean get() = entireUi.isLiquidGlass

	/** Returns the independent profile governing the requested surface. */
	fun profileFor(isFloatingNavBar: Boolean): SurfaceProfile =
		if (isFloatingNavBar) navBar else entireUi

	/**
	 * Both profiles are now independent and always active for their respective target surfaces.
	 */
	fun appliesTo(isFloatingNavBar: Boolean): Boolean = true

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
			applyScope: SurfaceApplyScope = SurfaceApplyScope.ENTIRE_UI,
		): SurfaceStyleConfig {
			val p = SurfaceProfile(
				style = style,
				solidTransparency = solidTransparency.coerceIn(0, 100),
				glassLightPass = glassLightPass.coerceIn(0, 100),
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
		VisualEffectPreferences.KEY_NAV_BAR_STYLE,
		VisualEffectPreferences.KEY_NAV_BAR_SOLID_TRANSPARENCY,
		VisualEffectPreferences.KEY_NAV_BAR_GLASS_LIGHT_PASS,
		VisualEffectPreferences.KEY_SURFACE_STYLE,
		VisualEffectPreferences.KEY_SOLID_TRANSPARENCY,
		VisualEffectPreferences.KEY_GLASS_LIGHT_PASS,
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
 * Resolves the **active/selected pill fill color** for the two-layer Liquid Glass system.
 * - In Liquid Glass mode, NEVER returns a flat opaque color:
 *   - For `#000000` / dark monochrome accents in dark mode, returns a translucent frosted light-dark
 *     glass tint (`White @ 0.22f`) that floats cleanly above the darker base glass container.
 *   - For chromatic accents, returns a translucent higher-luminance accent tint (`alpha ~0.52f`).
 * - In Solid mode, returns a crisp opaque fill (elevated charcoal for `#000000` in dark mode).
 */
fun activeGlassFillColor(
	accent: Color,
	darkTheme: Boolean,
	isLiquidGlass: Boolean,
): Color {
	val darkMono = isVeryDarkMonochrome(accent)
	return if (isLiquidGlass) {
		if (darkMono) {
			if (darkTheme) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)
		} else {
			val lifted = lerp(accent, Color.White, if (darkTheme) 0.16f else 0.0f)
			lifted.copy(alpha = if (darkTheme) 0.50f else 0.38f)
		}
	} else {
		if (darkMono && darkTheme) Color(0xFF34343A) else accent
	}
}

/**
 * Crisp high-contrast text/icon color paired with [activeGlassFillColor].
 */
fun activeGlassContentColor(
	accent: Color,
	darkTheme: Boolean,
	isLiquidGlass: Boolean,
): Color {
	if (darkTheme && isLiquidGlass) return Color.White
	val fill = activeGlassFillColor(accent, darkTheme, isLiquidGlass)
	return if (fill.luminance() < 0.5f) Color.White else Color(0xFF111111)
}

/**
 * Applies the elevated **active/selected** Liquid Glass layer for selected tab pills, active
 * filter chips, active segmented buttons, and the bottom navigation indicator sitting on top of
 * a darker glass base container.
 */
fun Modifier.activeGlassPill(
	config: SurfaceStyleConfig,
	accent: Color,
	shape: Shape,
	darkTheme: Boolean,
	isFloatingNavBar: Boolean = false,
): Modifier {
	val profile = config.profileFor(isFloatingNavBar)
	val fillColor = activeGlassFillColor(accent, darkTheme, profile.isLiquidGlass)
	if (!profile.isLiquidGlass) {
		return this.background(fillColor, shape)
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
		.border(width = 0.75.dp, brush = activeGlassRimBrush(darkTheme), shape = shape)
}

/**
 * Applies the subtle glass-on-glass finish for nested/unselected chips, secondary tabs,
 * and inner controls sitting on top of a Liquid Glass card. In Solid mode, returns [this] unchanged.
 */
fun Modifier.glassOnGlassSurface(
	config: SurfaceStyleConfig,
	shape: Shape,
	darkTheme: Boolean,
	isFloatingNavBar: Boolean = false,
): Modifier {
	val profile = config.profileFor(isFloatingNavBar)
	if (!profile.isLiquidGlass) return this
	val fillColor = if (darkTheme) {
		Color.White.copy(alpha = 0.07f)
	} else {
		Color.Black.copy(alpha = 0.05f)
	}
	val topEdgeBrush = Brush.verticalGradient(
		colors = listOf(
			Color.White.copy(alpha = if (darkTheme) 0.11f else 0.22f),
			Color.Transparent,
		),
	)
	return this
		.background(fillColor, shape)
		.border(width = 0.5.dp, brush = topEdgeBrush, shape = shape)
}

/**
 * Applies the selected [SurfaceStyleConfig] profile finish to a Compose surface modifier.
 * When the target profile is Liquid Glass and a [hazeState] is provided, real-time Haze backdrop blur is
 * applied behind the smoked translucent adaptive tint and subtle 0.75.dp Prism-style bevel rim.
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
	val profile = config.profileFor(isFloatingNavBar)
	return if (profile.isLiquidGlass) {
		val tintAlpha = profile.glassTintAlpha(darkTheme)
		val smokedBase = smokedGlassBaseColor(baseColor = baseColor, accent = accent, darkTheme = darkTheme)
		val sheenBrush = Brush.linearGradient(
			colors = listOf(
				Color.White.copy(alpha = if (darkTheme) 0.07f else 0.20f),
				Color.White.copy(alpha = 0.0f),
				Color.White.copy(alpha = if (darkTheme) 0.025f else 0.08f),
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
			Modifier.background(smokedBase.copy(alpha = (tintAlpha + 0.12f).coerceIn(0.24f, 0.68f)), shape)
		}
		this
			.then(baseLayer)
			.background(sheenBrush, shape)
			.border(
				width = 0.75.dp,
				brush = liquidGlassRimBrush(darkTheme = darkTheme, accent = accent),
				shape = shape,
			)
	} else {
		this.background(baseColor.copy(alpha = profile.solidAlpha(minSolidAlpha)), shape)
	}
}

/**
 * Custom Android View [Drawable] that renders smoked translucent glass with a subtle
 * Prism-style diagonal specular hairline rim.
 */
class LiquidGlassSurfaceDrawable(
	private val fillColor: Int,
	private val cornerRadiusPx: Float,
	private val strokeWidthPx: Float,
	private val darkTheme: Boolean,
	private val elevated: Boolean = false,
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
	private var lastWidth = -1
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
		if (b.width() != lastWidth || b.height() != lastHeight) {
			lastWidth = b.width()
			lastHeight = b.height()
			val topLeftAlpha = when {
				elevated && darkTheme -> 61     // ~0.24f active glass rim
				elevated -> 158                 // ~0.62f
				darkTheme -> 34                 // ~0.13f subtle Prism base rim
				else -> 122                     // ~0.48f
			}
			val centerAlpha = when {
				elevated && darkTheme -> 10     // ~0.04f
				elevated -> 31                  // ~0.12f
				darkTheme -> 5                  // ~0.02f
				else -> 26                      // ~0.10f
			}
			val bottomRightAlpha = when {
				elevated && darkTheme -> 26     // ~0.10f
				elevated -> 61                  // ~0.24f
				darkTheme -> 15                 // ~0.06f
				else -> 51                      // ~0.20f
			}
			rimPaint.shader = LinearGradient(
				b.left.toFloat(),
				b.top.toFloat(),
				b.right.toFloat(),
				b.bottom.toFloat(),
				intArrayOf(
					ColorUtils.setAlphaComponent(AndroidColor.WHITE, topLeftAlpha),
					ColorUtils.setAlphaComponent(AndroidColor.WHITE, centerAlpha),
					ColorUtils.setAlphaComponent(AndroidColor.WHITE, bottomRightAlpha),
				),
				floatArrayOf(0f, 0.5f, 1f),
				Shader.TileMode.CLAMP,
			)
		}
		canvas.drawRoundRect(rect, r, r, rimPaint)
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
	isLiquidGlass: Boolean,
): Int {
	val r = AndroidColor.red(accentColor) / 255f
	val g = AndroidColor.green(accentColor) / 255f
	val b = AndroidColor.blue(accentColor) / 255f
	val max = maxOf(r, g, b)
	val min = minOf(r, g, b)
	val sat = if (max == 0f) 0f else (max - min) / max
	val lum = ColorUtils.calculateLuminance(accentColor)
	val darkMono = sat <= 0.10f && lum < 0.12
	return if (isLiquidGlass) {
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
	} else {
		if (darkMono && darkTheme) AndroidColor.parseColor("#34343A") else ColorUtils.setAlphaComponent(accentColor, 255)
	}
}

/**
 * Android View equivalent of [activeGlassContentColor].
 */
fun activeGlassContentColorInt(
	accentColor: Int,
	darkTheme: Boolean,
	isLiquidGlass: Boolean,
): Int {
	if (darkTheme && isLiquidGlass) return AndroidColor.WHITE
	val fill = activeGlassFillColorInt(accentColor, darkTheme, isLiquidGlass)
	return if (ColorUtils.calculateLuminance(ColorUtils.setAlphaComponent(fill, 255)) < 0.5) {
		AndroidColor.WHITE
	} else {
		AndroidColor.parseColor("#111111")
	}
}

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
): Drawable {
	val profile = entireUi
	return if (profile.isLiquidGlass) {
		val smokedBase = smokedGlassBaseColorInt(baseColor, accentColor, darkTheme)
		val alphaInt = ((profile.glassTintAlpha(darkTheme) + 0.12f).coerceIn(0.24f, 0.68f) * 255f).toInt()
		LiquidGlassSurfaceDrawable(
			fillColor = ColorUtils.setAlphaComponent(smokedBase, alphaInt),
			cornerRadiusPx = cornerRadiusPx,
			strokeWidthPx = strokeWidthPx.coerceAtLeast(1).toFloat(),
			darkTheme = darkTheme,
			elevated = false,
		)
	} else {
		GradientDrawable().apply {
			cornerRadius = cornerRadiusPx
			val alphaInt = (profile.solidAlpha(0.55f) * 255f).toInt().coerceIn(90, 255)
			setColor(ColorUtils.setAlphaComponent(baseColor, alphaInt))
		}
	}
}

/**
 * Creates an elevated **active/selected** Android View [Drawable] for active pills, tabs, and chips
 * sitting on top of a darker glass base container.
 */
fun SurfaceStyleConfig.createActiveGlassDrawable(
	accentColor: Int,
	cornerRadiusPx: Float,
	darkTheme: Boolean,
	strokeWidthPx: Int = 1,
	isFloatingNavBar: Boolean = false,
): Drawable {
	val profile = profileFor(isFloatingNavBar)
	val fill = activeGlassFillColorInt(accentColor, darkTheme, profile.isLiquidGlass)
	return if (profile.isLiquidGlass) {
		LiquidGlassSurfaceDrawable(
			fillColor = fill,
			cornerRadiusPx = cornerRadiusPx,
			strokeWidthPx = strokeWidthPx.coerceAtLeast(1).toFloat(),
			darkTheme = darkTheme,
			elevated = true,
		)
	} else {
		GradientDrawable().apply {
			cornerRadius = cornerRadiusPx
			setColor(fill)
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
