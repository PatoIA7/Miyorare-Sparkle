package org.koitharu.kotatsu.explore.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.tabs.TabLayout
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.MiyorareVisualTokens
import org.koitharu.kotatsu.core.ui.SurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.activeGlassContentColorInt
import org.koitharu.kotatsu.core.ui.activeGlassFillColorInt
import org.koitharu.kotatsu.core.ui.createActiveGlassDrawable
import org.koitharu.kotatsu.core.ui.createSurfaceDrawable
import org.koitharu.kotatsu.core.ui.explicitPrivateViewPaletteFromPreferences
import org.koitharu.kotatsu.core.ui.luminousGlassTintColorInt
import org.koitharu.kotatsu.core.ui.miyorareViewPaletteFromPreferences
import org.koitharu.kotatsu.core.ui.smokedGlassBaseColorInt
import kotlin.math.roundToInt

/**
 * Preset-aware Semi/Clean presentation shell for Explore's compact browsing controls.
 *
 * Classic remains visually untouched. Source view mode is intentionally kept out of this header and
 * lives next to Sources, leaving Manga / Novel / Extensions and content filters as the
 * primary visible controls.
 */
class MiyorareExploreHeaderLayout @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {


	override fun onFinishInflate() {
		super.onFinishInflate()
		applyModernPresentationIfNeeded()
	}

	override fun onAttachedToWindow() {
		super.onAttachedToWindow()
		applyModernPresentationIfNeeded()
	}

	override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
		super.onWindowFocusChanged(hasWindowFocus)
		if (hasWindowFocus && isAttachedToWindow && isShown) {
			applyModernPresentationIfNeeded()
		}
	}

	private fun applyModernPresentationIfNeeded() {
		val privatePalette = context.explicitPrivateViewPaletteFromPreferences()
		val palette = privatePalette ?: context.miyorareViewPaletteFromPreferences() ?: return
		val density = resources.displayMetrics.density
		val radius = MiyorareVisualTokens.RADIUS_CONTROL_DP * density
		val strokeWidth = density.roundToInt().coerceAtLeast(1)
		val darkTheme = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
			Configuration.UI_MODE_NIGHT_YES
		val surfaceConfig = SurfaceStyleConfig.fromPreferences(context)
		val entireUi = surfaceConfig.effectiveEntireUiProfile()
		val baseFill = if (darkTheme) Color.parseColor("#141418") else palette.surfaceContainer
		val neutralFill = when {
			entireUi.isLuminousGlass -> {
				luminousGlassTintColorInt(entireUi, palette.primary, darkTheme)
			}
			entireUi.isLiquidGlass -> {
				val smoked = smokedGlassBaseColorInt(baseFill, palette.primary, darkTheme)
				val alphaInt = ((entireUi.glassTintAlpha(darkTheme) + 0.12f).coerceIn(0.24f, 0.68f) * 255f).toInt()
				ColorUtils.setAlphaComponent(smoked, alphaInt)
			}
			else -> {
				val alphaInt = (entireUi.solidAlpha(0.55f) * 255f).toInt().coerceIn(90, 255)
				ColorUtils.setAlphaComponent(baseFill, alphaInt)
			}
		}
		val selectedFill = activeGlassFillColorInt(palette.primary, darkTheme, entireUi.style)
		val activeText = activeGlassContentColorInt(palette.primary, darkTheme, entireUi.style)
		val neutralText = if (darkTheme) Color.parseColor("#F2F2F2") else palette.onSurface
		val neutralMuted = if (darkTheme) Color.parseColor("#C8CAD4") else palette.onSurfaceVariant

		// MainActivity already owns the blurred wallpaper. Explore must not paint a second opaque
		// header canvas over it; only the individual controls carry glass.
		setBackgroundColor(Color.TRANSPARENT)
		elevation = 0f

		styleContentFilter(
			findViewById(R.id.toggle_content_filter),
			surfaceConfig = surfaceConfig,
			baseFill = baseFill,
			accentColor = palette.primary,
			neutralFill = neutralFill,
			selectedFill = selectedFill,
			activeText = activeText,
			inactiveText = neutralMuted,
			darkTheme = darkTheme,
			radius = radius,
			strokeWidth = strokeWidth,
		)

		val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
		findViewById<LinearLayout>(R.id.kind_rail)?.apply {
			(layoutParams as? LinearLayout.LayoutParams)?.let { params ->
				val topMargin = if (isLandscape) 0 else (4f * density).roundToInt()
				if (params.topMargin != topMargin) {
					params.topMargin = topMargin
					layoutParams = params
				}
			}
			background = surfaceConfig.createSurfaceDrawable(
				baseColor = baseFill,
				cornerRadiusPx = radius,
				darkTheme = darkTheme,
				strokeWidthPx = strokeWidth,
				accentColor = palette.primary,
			)
		}
		findViewById<TabLayout>(R.id.tabs_kind)?.apply {
			// Expand the two reading tabs horizontally in landscape; Extensions remains independently clickable.
			(parent as? FrameLayout)?.let { container ->
				(container.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
					val tabWeight = if (isLandscape) 3f else 2f
					if (params.weight != tabWeight) {
						params.weight = tabWeight
						container.layoutParams = params
					}
				}
			}
			setSelectedTabIndicatorColor(Color.TRANSPARENT)
			setTabTextColors(neutralMuted, activeText)
			setTabRippleColor(ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.primary, 28)))
			background = ColorDrawable(Color.TRANSPARENT)
			for (i in 0 until tabCount) {
				val tabView = getTabAt(i)?.view ?: continue
				val activeBg = surfaceConfig.createActiveGlassDrawable(
					accentColor = palette.primary,
					cornerRadiusPx = (MiyorareVisualTokens.RADIUS_SMALL_DP * density),
					darkTheme = darkTheme,
					strokeWidthPx = strokeWidth,
					isFloatingNavBar = false,
				)
				val states = android.graphics.drawable.StateListDrawable().apply {
					addState(intArrayOf(android.R.attr.state_selected), activeBg)
					addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
				}
				val insetPx = (3f * density).roundToInt()
				tabView.background = android.graphics.drawable.InsetDrawable(states, insetPx, insetPx, insetPx, insetPx)
				tabView.refreshDrawableState()
				tabView.invalidate()
			}
		}

		findViewById<MaterialButton>(R.id.button_manage)?.apply {
			// Extensions remains the third segment of the shared rail.
			backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
			setTextColor(neutralText)
			iconTint = ColorStateList.valueOf(neutralText)
			cornerRadius = 0
			this.strokeWidth = 0
			this.strokeColor = ColorStateList.valueOf(Color.TRANSPARENT)
		}
	}

	private fun styleContentFilter(
		group: MaterialButtonToggleGroup?,
		surfaceConfig: SurfaceStyleConfig,
		baseFill: Int,
		accentColor: Int,
		neutralFill: Int,
		selectedFill: Int,
		activeText: Int,
		inactiveText: Int,
		darkTheme: Boolean,
		radius: Float,
		strokeWidth: Int,
	) {
		if (group == null) return
		val states = arrayOf(
			intArrayOf(android.R.attr.state_checked, android.R.attr.state_enabled),
			intArrayOf(-android.R.attr.state_enabled),
			intArrayOf(),
		)
		val textColors = ColorStateList(
			states,
			intArrayOf(
				activeText,
				ColorUtils.setAlphaComponent(inactiveText, 110),
				inactiveText,
			),
		)
		group.background = surfaceConfig.createSurfaceDrawable(
			baseColor = baseFill,
			cornerRadiusPx = radius,
			darkTheme = darkTheme,
			strokeWidthPx = strokeWidth,
			accentColor = accentColor,
		)
		val backgrounds = ColorStateList(
			states,
			intArrayOf(
				selectedFill,
				Color.TRANSPARENT,
				Color.TRANSPARENT,
			),
		)
		for (index in 0 until group.childCount) {
			(group.getChildAt(index) as? MaterialButton)?.apply {
				backgroundTintList = backgrounds
				setTextColor(textColors)
				iconTint = textColors
				strokeColor = ColorStateList.valueOf(Color.TRANSPARENT)
				this.strokeWidth = 0
				cornerRadius = radius.roundToInt()
				elevation = 0f
			}
		}
	}
}
