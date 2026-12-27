package org.koitharu.kotatsu.list.ui.adapter

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.doOnLayout
import androidx.preference.PreferenceManager
import com.google.android.material.chip.Chip
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.MiyorareAppearance
import org.koitharu.kotatsu.core.prefs.MiyorareDesignStyle
import org.koitharu.kotatsu.core.prefs.SurfaceApplyScope
import org.koitharu.kotatsu.core.prefs.SurfaceStyle
import org.koitharu.kotatsu.core.ui.MiyorareFavouritesVisualSpec
import org.koitharu.kotatsu.core.ui.MiyorareNeonGlassColors
import org.koitharu.kotatsu.core.ui.MiyorareVisualTokens
import org.koitharu.kotatsu.core.ui.SurfaceStyleStore
import org.koitharu.kotatsu.core.ui.activeGlassContentColorInt
import org.koitharu.kotatsu.core.ui.activeGlassFillColorInt
import org.koitharu.kotatsu.core.ui.dynamicContentColorInt
import org.koitharu.kotatsu.core.ui.luminousAccentOrWhiteInt
import org.koitharu.kotatsu.core.ui.miyorareViewPaletteFromPreferences
import org.koitharu.kotatsu.core.ui.neonGlass
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.core.util.ext.findActivity
import org.koitharu.kotatsu.core.util.ext.getEnumValue
import org.koitharu.kotatsu.core.util.ext.getThemeColor
import org.koitharu.kotatsu.databinding.ItemQuickFilterBinding
import org.koitharu.kotatsu.favourites.data.EXTRA_FAVOURITE_SPACE
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.list.ui.model.ExtensionFilter
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.QuickFilter
import com.google.android.material.R as materialR
import kotlin.math.roundToInt

fun quickFilterAD(
	listener: QuickFilterClickListener,
) = adapterDelegateViewBinding<QuickFilter, ListModel, ItemQuickFilterBinding>(
	{ layoutInflater, parent -> ItemQuickFilterBinding.inflate(layoutInflater, parent, false) }
) {

	binding.chipsTags.onChipClickListener = ChipsView.OnChipClickListener { chip, data ->
		when (data) {
			is ListFilterOption -> listener.onFilterOptionClick(data)
			is ExtensionFilter -> ExtensionFilterPopup.show(chip, data, listener)
		}
	}

	bind {
		binding.chipsTags.setChips(item.items)
		binding.applyMiyorareModernQuickFilterStyle(item)
	}
}

/**
 * Modern main lists share one glass quick-filter language. Favourites keeps its special equal-width
 * geometry, while Updates/History/Feed preserve their natural scrolling widths and only inherit the
 * approved glass shape, border, glow and state colors.
 */
internal fun ItemQuickFilterBinding.applyMiyorareModernQuickFilterStyle(item: QuickFilter) {
	val isFavouritesQuickFilter = item.items.any { it.titleResId == R.string.favorites_continue_reading } &&
		item.items.any { it.titleResId == R.string.favorites_filter }

	val preferences = PreferenceManager.getDefaultSharedPreferences(root.context)
	val designStyle = preferences.getEnumValue(
		MiyorareAppearance.KEY_DESIGN_STYLE,
		MiyorareDesignStyle.CLASSIC,
	)
	if (designStyle != MiyorareDesignStyle.MODERN) return

	val isPrivate = root.context.findActivity()?.intent?.getIntExtra(
		EXTRA_FAVOURITE_SPACE,
		FavouriteSpace.NORMAL.dbValue,
	) == FavouriteSpace.PRIVATE.dbValue

	// Private keeps its established quick-filter treatment. Normal Modern screens share the same
	// glass chip language as Favourites so Updates/History/Feed no longer fall back to the old box.
	if (isPrivate && !isFavouritesQuickFilter) return

	if (!isPrivate && isFavouritesQuickFilter) {
		val density = root.resources.displayMetrics.density
		val outerPadding = (MiyorareFavouritesVisualSpec.QUICK_FILTER_OUTER_PADDING_DP * density).roundToInt()
		root.setPaddingRelative(outerPadding, root.paddingTop, outerPadding, root.paddingBottom)
		chipsTags.setPaddingRelative(
			chipsTags.paddingStart,
			(MiyorareFavouritesVisualSpec.QUICK_FILTER_TOP_PADDING_DP * density).roundToInt(),
			chipsTags.paddingEnd,
			(MiyorareFavouritesVisualSpec.QUICK_FILTER_BOTTOM_PADDING_DP * density).roundToInt(),
		)
		root.doOnLayout { host ->
			val gap = (MiyorareFavouritesVisualSpec.QUICK_FILTER_GAP_DP * density).roundToInt()
			val contentWidth = host.width - host.paddingStart - host.paddingEnd
			val actionCount = chipsTags.childCount.coerceAtLeast(1)
			val actionWidth = (
				(contentWidth - gap * (actionCount - 1)) / actionCount.toFloat()
			).roundToInt().coerceAtLeast(1)
			chipsTags.post { chipsTags.setFixedChildWidth(actionWidth) }
		}
	}

	chipsTags.applyMiyorareFavouritesQuickFilterStyle(
		normalNeon = !isPrivate,
		subtleGlassFill = !isPrivate,
		flatFavouritesChrome = isFavouritesQuickFilter && !isPrivate,
	)
}

private fun ChipsView.applyMiyorareFavouritesQuickFilterStyle(
	normalNeon: Boolean,
	subtleGlassFill: Boolean,
	flatFavouritesChrome: Boolean,
) {
	val density = resources.displayMetrics.density
	val primary = context.getThemeColor(androidx.appcompat.R.attr.colorPrimary, Color.WHITE)
	val surface = context.getThemeColor(materialR.attr.colorSurfaceContainer, Color.DKGRAY)
	val surfaceHigh = context.getThemeColor(materialR.attr.colorSurfaceContainerHighest, surface)
	val onSurface = context.getThemeColor(materialR.attr.colorOnSurface, Color.WHITE)
	val onSurfaceVariant = context.getThemeColor(materialR.attr.colorOnSurfaceVariant, onSurface)
	val outline = context.getThemeColor(materialR.attr.colorOutlineVariant, primary)
	val glass = if (normalNeon) context.miyorareViewPaletteFromPreferences()?.neonGlass() else null
	val darkTheme = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
		Configuration.UI_MODE_NIGHT_YES
	val surfaceConfig = SurfaceStyleStore.current(context)
	val effectiveStyle = if (surfaceConfig.applyScope == SurfaceApplyScope.FLOATING_ONLY) {
		SurfaceStyle.SOLID
	} else {
		surfaceConfig.entireUi.style
	}
	val isLuminous = effectiveStyle == SurfaceStyle.LUMINOUS_GLASS
	val isLiquid = effectiveStyle == SurfaceStyle.LIQUID_GLASS
	val controlHeight = (if (normalNeon) MiyorareFavouritesVisualSpec.QUICK_FILTER_HEIGHT_DP else 32f) * density
	val pillRadius = controlHeight / 2f
	val iconSize = (if (normalNeon) MiyorareFavouritesVisualSpec.QUICK_FILTER_ICON_DP else 16f) * density
	val horizontalPadding = (if (normalNeon) MiyorareFavouritesVisualSpec.QUICK_FILTER_HORIZONTAL_PADDING_DP else 8f) * density
	val textPadding = (if (normalNeon) MiyorareFavouritesVisualSpec.QUICK_FILTER_TEXT_GAP_DP else 3.5f) * density
	val strokePx = ((if (isLuminous) 1.0f else 1.15f) * density).coerceAtLeast(1f)

	chipSpacingHorizontal = ((if (normalNeon) MiyorareFavouritesVisualSpec.QUICK_FILTER_GAP_DP else 5f) * density).toInt()
	children.forEachIndexed { index, child ->
		val chip = child as? Chip ?: return@forEachIndexed
		val selected = chip.isChecked
		val container = when {
			selected -> activeGlassFillColorInt(primary, darkTheme, effectiveStyle)
			isLuminous -> if (darkTheme) {
				ColorUtils.setAlphaComponent(Color.WHITE, 26)
			} else {
				ColorUtils.setAlphaComponent(Color.WHITE, 90)
			}
			isLiquid -> if (darkTheme) {
				ColorUtils.setAlphaComponent(Color.WHITE, 24)
			} else {
				ColorUtils.setAlphaComponent(surfaceHigh, 130)
			}
			darkTheme -> {
				val alpha = (surfaceConfig.effectiveEntireUiProfile().solidAlpha(0.55f) * 255f).toInt().coerceIn(90, 255)
				ColorUtils.setAlphaComponent(Color.parseColor("#24242A"), alpha)
			}
			else -> {
				val alpha = (surfaceConfig.effectiveEntireUiProfile().solidAlpha(0.55f) * 255f).toInt().coerceIn(90, 255)
				ColorUtils.setAlphaComponent(ColorUtils.blendARGB(surface, surfaceHigh, 0.45f), alpha)
			}
		}
		val strokeColor = when {
			selected && isLuminous -> ColorUtils.setAlphaComponent(
				luminousAccentOrWhiteInt(primary),
				if (darkTheme) 140 else 120,
			)
			selected && isLiquid -> ColorUtils.setAlphaComponent(
				Color.WHITE,
				if (darkTheme) 110 else 150,
			)
			selected -> ColorUtils.setAlphaComponent(
				Color.WHITE,
				if (darkTheme) 64 else 40,
			)
			isLuminous -> ColorUtils.setAlphaComponent(
				luminousAccentOrWhiteInt(primary),
				if (darkTheme) 92 else 82,
			)
			isLiquid -> ColorUtils.setAlphaComponent(
				if (darkTheme) Color.WHITE else outline,
				if (darkTheme) 66 else 120,
			)
			else -> ColorUtils.setAlphaComponent(
				if (darkTheme) Color.WHITE else outline,
				if (darkTheme) 44 else 110,
			)
		}
		val contentColor = when {
			selected -> activeGlassContentColorInt(primary, darkTheme, effectiveStyle)
			darkTheme -> Color.parseColor("#F0F0F2")
			else -> onSurface
		}

		chip.chipMinHeight = controlHeight
		chip.chipCornerRadius = pillRadius
		chip.chipIconSize = iconSize
		chip.closeIconSize = iconSize
		chip.chipStartPadding = horizontalPadding
		chip.chipEndPadding = horizontalPadding
		chip.textStartPadding = textPadding
		chip.textEndPadding = textPadding
		chip.setTextSize(
			TypedValue.COMPLEX_UNIT_SP,
			if (normalNeon) MiyorareFavouritesVisualSpec.QUICK_FILTER_TEXT_SP else 13f,
		)
		chip.chipBackgroundColor = ColorStateList.valueOf(container)
		chip.chipStrokeWidth = strokePx
		chip.chipStrokeColor = ColorStateList.valueOf(strokeColor)
		chip.foreground = null
		chip.setTextColor(contentColor)
		chip.tintInlineCounters(contentColor)
		chip.chipIconTint = ColorStateList.valueOf(contentColor)
		chip.closeIconTint = ColorStateList.valueOf(contentColor)
		chip.rippleColor = ColorStateList.valueOf(
			ColorUtils.setAlphaComponent(primary, 32),
		)
		chip.elevation = 0f
	}
}

private fun createMiyorareFavouritesActionChrome(
	glass: MiyorareNeonGlassColors,
	radius: Float,
	density: Float,
	selected: Boolean,
	darkTheme: Boolean,
): LayerDrawable {
	// One soft halo + one crisp edge. This removes the previous outer/mid/near stack that
	// looked like multiple nested pills on bright backgrounds while preserving the neon identity.
	val activeGlow = if (selected) glass.selectedGlow else glass.glow
	val glowWidthDp = when {
		darkTheme && selected -> 7f
		darkTheme -> 6f
		selected -> 5.5f
		else -> 4.5f
	}
	val glowAlphaFactor = when {
		darkTheme && selected -> 0.16f
		darkTheme -> 0.11f
		selected -> 0.10f
		else -> 0.07f
	}
	val edgeBase = if (selected) glass.selectedBorder else glass.borderStrong
	val edgeAlphaFactor = when {
		darkTheme && selected -> 0.96f
		darkTheme -> 0.90f
		selected -> 0.76f
		else -> 0.66f
	}

	val halo = GradientDrawable().apply {
		setColor(Color.TRANSPARENT)
		cornerRadius = radius
		setStroke(
			(glowWidthDp * density).roundToInt().coerceAtLeast(1),
			ColorUtils.setAlphaComponent(
				activeGlow,
				(Color.alpha(activeGlow) * glowAlphaFactor).roundToInt(),
			),
		)
	}
	val edge = GradientDrawable().apply {
		setColor(Color.TRANSPARENT)
		cornerRadius = (radius - density).coerceAtLeast(0f)
		setStroke(
			density.roundToInt().coerceAtLeast(1),
			ColorUtils.setAlphaComponent(
				edgeBase,
				(Color.alpha(edgeBase) * edgeAlphaFactor).roundToInt(),
			),
		)
	}
	return LayerDrawable(
		arrayOf(
			halo,
			InsetDrawable(edge, density.roundToInt().coerceAtLeast(1)),
		),
	)
}

/** ChipsView renders counters with an explicit ForegroundColorSpan, which overrides setTextColor(). */
private fun Chip.tintInlineCounters(color: Int) {
	val current = text as? Spanned ?: return
	val spans = current.getSpans(0, current.length, ForegroundColorSpan::class.java)
	if (spans.isEmpty()) return
	val styled = SpannableString(current)
	for (span in spans) {
		val start = current.getSpanStart(span)
		val end = current.getSpanEnd(span)
		if (start < 0 || end <= start) continue
		val flags = current.getSpanFlags(span)
		styled.removeSpan(span)
		styled.setSpan(ForegroundColorSpan(color), start, end, flags)
	}
	text = styled
}
