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
import org.koitharu.kotatsu.core.ui.MiyorareNeonGlassColors
import org.koitharu.kotatsu.core.ui.MiyorareVisualTokens
import org.koitharu.kotatsu.core.ui.dynamicContentColorInt
import org.koitharu.kotatsu.core.ui.explicitPrivateViewPaletteFromPreferences
import org.koitharu.kotatsu.core.ui.miyorareViewPaletteFromPreferences
import org.koitharu.kotatsu.core.ui.neonGlass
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
		val darkTheme = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
			Configuration.UI_MODE_NIGHT_YES
		val neutralFill = if (darkTheme) Color.parseColor("#1A1A1A") else palette.surfaceContainer
		val neutralText = if (darkTheme) Color.parseColor("#F2F2F2") else palette.onSurface
		val neutralMuted = if (darkTheme) Color.parseColor("#B3B3B3") else palette.onSurfaceVariant

		// MainActivity already owns the blurred wallpaper. Explore must not paint a second opaque
		// header canvas over it; only the individual controls carry glass.
		setBackgroundColor(Color.TRANSPARENT)
		elevation = 0f

		styleContentFilter(
			findViewById(R.id.toggle_content_filter),
			neutralFill = neutralFill,
			selectedFill = palette.primary,
			activeText = dynamicContentColorInt(palette.primary),
			inactiveText = neutralMuted,
			radius = radius.roundToInt(),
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
		}
		findViewById<LinearLayout>(R.id.kind_rail)?.background = GradientDrawable().apply {
			setColor(neutralFill)
			cornerRadius = radius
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
			setSelectedTabIndicatorColor(palette.primary)
			setTabTextColors(neutralMuted, palette.primary)
			setTabRippleColor(ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.primary, 32)))
			background = ColorDrawable(Color.TRANSPARENT)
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
		neutralFill: Int,
		selectedFill: Int,
		activeText: Int,
		inactiveText: Int,
		radius: Int,
	) {
		if (group == null) return
		val states = arrayOf(
			intArrayOf(android.R.attr.state_checked, android.R.attr.state_enabled),
			intArrayOf(-android.R.attr.state_enabled),
			intArrayOf(),
		)
		val backgrounds = ColorStateList(
			states,
			intArrayOf(
				selectedFill,
				ColorUtils.setAlphaComponent(neutralFill, 128),
				neutralFill,
			),
		)
		val textColors = ColorStateList(
			states,
			intArrayOf(
				activeText,
				ColorUtils.setAlphaComponent(inactiveText, 110),
				inactiveText,
			),
		)
		for (index in 0 until group.childCount) {
			(group.getChildAt(index) as? MaterialButton)?.apply {
				backgroundTintList = backgrounds
				setTextColor(textColors)
				iconTint = textColors
				strokeColor = ColorStateList.valueOf(Color.TRANSPARENT)
				this.strokeWidth = 0
				cornerRadius = radius
				elevation = 0f
			}
		}
	}
}
