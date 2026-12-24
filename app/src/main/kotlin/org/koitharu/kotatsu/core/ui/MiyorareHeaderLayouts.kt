package org.koitharu.kotatsu.core.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.appcompat.widget.ActionMenuView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.search.SearchBar
import com.google.android.material.tabs.TabLayout
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.util.ext.findActivity
import org.koitharu.kotatsu.core.prefs.MangaDetailsVisualStyle
import org.koitharu.kotatsu.core.prefs.VisualEffectPreferences
import org.koitharu.kotatsu.details.ui.MangaDetailsMaterial
import org.koitharu.kotatsu.favourites.data.EXTRA_FAVOURITE_SPACE
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.favourites.domain.FavouriteHeaderScrollMode
import org.koitharu.kotatsu.favourites.domain.FavouriteHeadingPreferences
import org.koitharu.kotatsu.favourites.domain.FavouriteTitleLoop
import org.koitharu.kotatsu.favourites.domain.FavouriteTitleMotion
import org.koitharu.kotatsu.favourites.domain.FavouriteTitleVisit
import org.koitharu.kotatsu.main.ui.MainActivity
import org.koitharu.kotatsu.settings.compose.MiyorareTheme
import kotlin.math.roundToInt

/** Locked automatic header policy for Miyorare Modern. There is deliberately no user selector. */
enum class MiyorareHeaderStyle {
	DECORATIVE,
	SEMI_DECORATIVE,
	CLEAN,
}

object MiyorareHeaderPolicy {
	val favourites = MiyorareHeaderStyle.DECORATIVE
	val details = MiyorareHeaderStyle.SEMI_DECORATIVE
	val explore = MiyorareHeaderStyle.SEMI_DECORATIVE
	val downloads = MiyorareHeaderStyle.CLEAN
	val settings = MiyorareHeaderStyle.CLEAN
}

/** Decorative Modern shell for Favourites. */
class MiyorareFavouritesHeaderLayout @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

	private val headingControls = FavouritesHeadingControls(this)
	private var playingTitle: FavouritesTitleView? = null
	private var applyingModernBackground = false
	private var modernPresentationPosted = false
	private var decoratedAppBar: AppBarLayout? = null
	private var decoratedSearchBar: SearchBar? = null
	private var originalAppBarBackground: Drawable? = null
	private var originalSearchBackgroundTint: ColorStateList? = null
	private var originalSearchForeground: Drawable? = null
	private var originalSearchHintColors: ColorStateList? = null
	private var originalSearchTextColors: ColorStateList? = null
	private var originalSearchIcon: Drawable? = null
	private var originalSearchElevation: Float? = null
	private var originalSearchGeometry: SearchBarGeometry? = null
	private var originalSearchRowGeometry: SearchRowGeometry? = null
	private val originalIconButtonChrome = HashMap<Int, IconButtonChrome>()
	private val sharedHazeStateFlow = MutableStateFlow(HazeState())
	private val headerBaseColorState = MutableStateFlow(Color.parseColor("#141418"))
	private val headerAccentColorState = MutableStateFlow(Color.WHITE)
	private val headerDarkThemeState = MutableStateFlow(true)
	private val backdropImageState = mutableStateOf<ImageBitmap?>(null)
	private val backdropFrameState = mutableIntStateOf(0)
	private var backdropBitmap: Bitmap? = null
	private var backdropBackgroundView: View? = null
	private var backdropSourceView: View? = null
	private var headerBackdropView: ComposeView? = null
	private var backdropHostParent: ViewGroup? = null
	private var trackedAppBar: AppBarLayout? = null
	private var lastAppBarOffset = 0
	private var isCapturingBackdrop = false
	private var lastCaptureTimeMs = 0L
	private val sourceLocation = IntArray(2)
	private val bgLocation = IntArray(2)
	private val appBarLocation = IntArray(2)
	private var isHeaderGlass = SurfaceStyleConfig.fromPreferences(context).entireUi.isGlass
	private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
		captureBackdropIfNeeded(force = false)
		true
	}
	private val appBarOffsetListener = AppBarLayout.OnOffsetChangedListener { appBar, verticalOffset ->
		lastAppBarOffset = verticalOffset
		syncBackdropBounds(appBar, verticalOffset)
		captureBackdropIfNeeded(force = false)
	}
	private val appBarLayoutListener = View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
		(v as? AppBarLayout)?.let { appBar ->
			syncBackdropBounds(appBar, lastAppBarOffset)
			captureBackdropIfNeeded(force = true)
		}
	}
	private val surfacePrefs by lazy { PreferenceManager.getDefaultSharedPreferences(context) }
	private val surfacePrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
		when (key) {
			VisualEffectPreferences.KEY_ENTIRE_UI_STYLE,
			VisualEffectPreferences.KEY_ENTIRE_UI_SOLID_TRANSPARENCY,
			VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_LIGHT_PASS,
			VisualEffectPreferences.KEY_ENTIRE_UI_GLASS_TRANSPARENCY,
			VisualEffectPreferences.KEY_SURFACE_APPLY_SCOPE,
			VisualEffectPreferences.KEY_SURFACE_STYLE,
			VisualEffectPreferences.KEY_SOLID_TRANSPARENCY,
			VisualEffectPreferences.KEY_GLASS_LIGHT_PASS,
			VisualEffectPreferences.KEY_GLASS_TRANSPARENCY -> {
				SurfaceStyleStore.refresh(context)
				isHeaderGlass = SurfaceStyleConfig.fromPreferences(context).entireUi.isGlass
				if (!isHeaderGlass) {
					backdropImageState.value = null
				} else {
					captureBackdropIfNeeded(force = true)
				}
				scheduleModernPresentation()
			}
			AppSettings.KEY_NAV_PINNED,
			FavouriteHeaderScrollMode.KEY_PREFERENCE -> {
				applyPinnedScrollFlags()
			}
		}
	}

	private data class SearchBarGeometry(
		val layoutHeight: Int,
		val minimumHeight: Int,
		val marginEnd: Int,
	)

	private data class SearchRowGeometry(
		val paddingStart: Int,
		val paddingTop: Int,
		val paddingEnd: Int,
		val paddingBottom: Int,
		val startFrameWidth: Int,
		val startFrameHeight: Int,
		val startFrameMarginEnd: Int,
		val endFrameWidth: Int,
		val endFrameHeight: Int,
	)

	private data class IconButtonChrome(
		val backgroundTint: ColorStateList?,
		val iconTint: ColorStateList?,
		val strokeColor: ColorStateList?,
		val strokeWidth: Int,
		val cornerRadius: Int,
		val elevation: Float,
		val foreground: Drawable?,
		val layoutWidth: Int,
		val layoutHeight: Int,
		val minimumWidth: Int,
		val minimumHeight: Int,
		val layoutGravity: Int,
	)

	override fun onFinishInflate() {
		super.onFinishInflate()
		updateModernOnlyCopyVisibility()
	}

	/**
	 * Re-applies the single Normal-Favourites presentation owner after a theme/effect preference change.
	 * Callers request a refresh only; they must not style the same controls independently.
	 */
	fun refreshModernPresentation() {
		if (!isAttachedToWindow) return
		modernPresentationPosted = false
		applyModernPresentation()
	}

	internal val awaitingPresentation: Boolean get() = modernPresentationPosted

	private fun titleTarget(): Pair<FavouritesTitleView, ViewGroup>? {
		if (parent !is AppBarLayout || isPrivateFavouritesHost()) return null
		val landscape = usesLandscapeToolbarHeading()
		val stage = if (landscape) rootView.findViewById<ViewGroup>(R.id.landscape_favourites_copy)
			else this
		val title = stage?.findViewById<FavouritesTitleView>(
			if (landscape) R.id.text_landscape_favourites_title else R.id.text_favourites_title,
		) ?: return null
		return title to stage
	}

	internal fun playTitleOnEntry(visit: FavouriteTitleVisit, space: FavouriteSpace) {
		val (title, stage) = titleTarget() ?: return
		val modern = context.miyorareViewPaletteFromPreferences() != null
		if (!visit.consume(space, modern, title.isShown && !FavouriteHeadingPreferences.isCollapsed(context))) return
		playingTitle = title
		title.play(stage)
	}

	/** Observe existing draws, including app bar scrolling, without requesting idle frames. */
	internal fun repeatTitleWhileVisible(scope: CoroutineScope, active: () -> Boolean): (() -> Unit)? {
		val host = parent as? AppBarLayout ?: return null
		val (title, stage) = titleTarget() ?: return null
		val loop = FavouriteTitleLoop(
			scope,
			eligible = {
				parent === host && !awaitingPresentation && active() && host.hasWindowFocus() &&
					title.motion.canPlay(ValueAnimator.areAnimatorsEnabled()) && title.visibleIn(stage)
			},
			playOnce = {
				playingTitle = title
				title.playCycle(stage)
			},
		)
		val draw = ViewTreeObserver.OnPreDrawListener {
			loop.sync()
			true
		}
		val focus = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
			if (focused) host.invalidate() else loop.stop()
		}
		host.viewTreeObserver.addOnPreDrawListener(draw)
		host.viewTreeObserver.addOnWindowFocusChangeListener(focus)
		host.invalidate()
		return {
			loop.stop()
			host.viewTreeObserver.removeOnPreDrawListener(draw)
			host.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
		}
	}

	internal fun stopTitleMotion() {
		playingTitle?.stopMotion()
		playingTitle = null
	}

	private fun selectedTitleMotion(): FavouriteTitleMotion {
		val prefs = PreferenceManager.getDefaultSharedPreferences(context)
		return FavouriteTitleMotion.resolve(prefs.getString(FavouriteTitleMotion.KEY, null))
	}

	private fun scheduleModernPresentation() {
		if (!isAttachedToWindow || modernPresentationPosted) return
		modernPresentationPosted = true
		post {
			modernPresentationPosted = false
			applyModernPresentation()
		}
	}

	override fun onAttachedToWindow() {
		super.onAttachedToWindow()
		surfacePrefs.registerOnSharedPreferenceChangeListener(surfacePrefListener)
		isHeaderGlass = SurfaceStyleConfig.fromPreferences(context).entireUi.isGlass
		connectMainActivityBackdropIfNeeded()
		backdropSourceView?.viewTreeObserver?.takeIf { it.isAlive }?.addOnPreDrawListener(preDrawListener)
		updateModernOnlyCopyVisibility()
		applyPinnedScrollFlags()
		scheduleModernPresentation()
	}

	override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
		super.onWindowFocusChanged(hasWindowFocus)
		if (hasWindowFocus && isShown) {
			updateModernOnlyCopyVisibility()
			scheduleModernPresentation()
		} else {
			headingControls.pause()
		}
	}

	override fun onWindowVisibilityChanged(visibility: Int) {
		super.onWindowVisibilityChanged(visibility)
		if (!isAttachedToWindow) return
		if (visibility == View.VISIBLE) updateModernOnlyCopyVisibility()
		else headingControls.pause()
	}

	override fun onDetachedFromWindow() {
		surfacePrefs.unregisterOnSharedPreferenceChangeListener(surfacePrefListener)
		backdropSourceView?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDrawListener)
		detachHeaderBackdrop()
		stopTitleMotion()
		headingControls.detach()
		restoreGlobalAppBarChrome()
		super.onDetachedFromWindow()
	}

	override fun onVisibilityChanged(changedView: View, visibility: Int) {
		super.onVisibilityChanged(changedView, visibility)
		if (!isAttachedToWindow) return
		if (visibility == View.VISIBLE && isShown) {
			updateModernOnlyCopyVisibility()
			applyPinnedScrollFlags()
			refreshModernPresentation()
		} else {
			headingControls.pause()
			detachHeaderBackdrop()
			restoreGlobalAppBarChrome()
		}
	}

	override fun setBackground(background: Drawable?) {
		val privateFavourites = isPrivateFavouritesHost()
		if (
			applyingModernBackground ||
			!isAttachedToWindow ||
			context.miyorareViewPaletteFromPreferences(privateFavourites) == null
		) {
			super.setBackground(background)
			return
		}
		scheduleModernPresentation()
	}

	private fun usesLandscapeToolbarHeading(): Boolean = !isPrivateFavouritesHost() &&
		resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
		rootView.findViewById<View>(R.id.landscape_favourites_heading) != null

	private fun updateModernOnlyCopyVisibility() {
		val modern = context.miyorareViewPaletteFromPreferences(isPrivateFavouritesHost()) != null
		val showInlineHeading = modern && !usesLandscapeToolbarHeading()
		findViewById<android.widget.TextView>(R.id.text_favourites_title)?.isVisible = showInlineHeading
		findViewById<android.widget.TextView>(R.id.text_favourites_subtitle)?.isVisible = showInlineHeading
		headingControls.sync(modern, isPrivateFavouritesHost(), usesLandscapeToolbarHeading())
	}

	private fun applyModernPresentation() {
		stopTitleMotion()
		val privateFavourites = isPrivateFavouritesHost()
		val sharedNormalBackdrop = usesSharedNormalFavouritesBackdrop(privateFavourites)
		val palette = context.miyorareViewPaletteFromPreferences(privateFavourites)
		if (palette == null) {
			updateModernOnlyCopyVisibility()
			restoreGlobalAppBarChrome()
			return
		}
		if (!isShown) {
			restoreGlobalAppBarChrome()
			return
		}

		val density = resources.displayMetrics.density
		fun dp(value: Float) = (value * density).roundToInt()
		val surfaceRadius = MiyorareVisualTokens.RADIUS_SURFACE_DP * density
		val controlRadius = dp(MiyorareVisualTokens.RADIUS_CONTROL_DP)
		val strokeWidth = dp(1f).coerceAtLeast(1)
		val surfaceStyleConfig = SurfaceStyleConfig.fromPreferences(context)
		val glass = if (privateFavourites) null else palette.neonGlass()
		val isNightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
			Configuration.UI_MODE_NIGHT_YES
		// Normal Favourites uses authored hero artwork that remains dark even when the app is in light
		// mode. Keep hero copy independent from light-theme surface colors so it cannot become dark-on-dark.
		// Private Favourites has its own visual treatment and intentionally keeps its existing palette.
		val useLightHeroForeground = !privateFavourites && !isNightMode
		val heroTitleColor = if (privateFavourites) palette.onSurface else Color.WHITE
		val heroSubtitleColor = if (privateFavourites) {
			ColorUtils.setAlphaComponent(palette.onSurfaceVariant, 224)
		} else {
			ColorUtils.setAlphaComponent(Color.WHITE, 232)
		}

		applyGlobalAppBarChrome(palette, privateFavourites, sharedNormalBackdrop)
		if (privateFavourites) findViewById<android.widget.EditText>(R.id.private_search)?.apply {
			val fill = palette.favouritesControlFill(privateFavourites)
			val foreground = favouritesControlForeground(fill)
			backgroundTintList = ColorStateList.valueOf(fill)
			setHintTextColor(foreground)
			setTextColor(foreground)
			compoundDrawableTintList = ColorStateList.valueOf(foreground)
		}

		val showToolbarHeading = usesLandscapeToolbarHeading()
		val inlineTitle = findViewById<FavouritesTitleView>(R.id.text_favourites_title)
		val toolbarTitle = rootView.findViewById<FavouritesTitleView>(R.id.text_landscape_favourites_title)
		for (titleView in listOfNotNull(inlineTitle, toolbarTitle)) titleView.apply {
			isVisible = titleView !== inlineTitle || !showToolbarHeading
			if (privateFavourites) setText(R.string.private_favourites)
			setTextColor(heroTitleColor)
			setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
			textSize = MiyorareFavouritesVisualSpec.TITLE_TEXT_SP
			letterSpacing = -0.014f
			if (!privateFavourites) {
				// Keep the heart attached to the title instead of placing it at the far edge of a
				// match-parent TextView.
				layoutParams = layoutParams.apply { width = ViewGroup.LayoutParams.WRAP_CONTENT }
				bindFavouritesHeart(heroTitleColor)
				motion = selectedTitleMotion()
			}
		}
		val inlineSubtitle = findViewById<android.widget.TextView>(R.id.text_favourites_subtitle)
		val toolbarSubtitle = rootView.findViewById<android.widget.TextView>(R.id.text_landscape_favourites_subtitle)
		for (subtitleView in listOfNotNull(inlineSubtitle, toolbarSubtitle)) subtitleView.apply {
			isVisible = subtitleView !== inlineSubtitle || !showToolbarHeading
			setTextColor(heroSubtitleColor)
			if (useLightHeroForeground) {
				setShadowLayer(1.8f * density, 0f, 1f * density, ColorUtils.setAlphaComponent(Color.BLACK, 136))
			} else {
				setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
			}
		}

		applyingModernBackground = true
		try {
			super.setBackground(
				if (sharedNormalBackdrop) {
					null
				} else {
					createFavouritesHeaderDrawable(
						palette,
						MiyorareHeaderShapeDrawable.Variant.FAVOURITES_BODY,
						privateFavourites,
					)
				},
			)
		} finally {
			applyingModernBackground = false
		}
		// A full-width View elevation produced a dark horizontal seam under the category rail.
		// Keep the header flat; individual glass controls carry their own restrained depth.
		elevation = 0f
		val cardInnerPadH = if (!privateFavourites && sharedNormalBackdrop) dp(8f) else 0
		val cardInnerPadBottom = if (!privateFavourites && sharedNormalBackdrop) {
			dp(MiyorareFavouritesVisualSpec.HEADER_BOTTOM_PADDING_DP + 6f)
		} else {
			dp(MiyorareFavouritesVisualSpec.HEADER_BOTTOM_PADDING_DP)
		}
		setPadding(
			cardInnerPadH,
			dp(MiyorareFavouritesVisualSpec.HEADER_TOP_PADDING_DP),
			cardInnerPadH,
			cardInnerPadBottom,
		)
		if (!privateFavourites) {
			applyNormalHeaderGeometry(
				palette = palette,
				glass = checkNotNull(glass),
				density = density,
			)
		}

		val innerTrackFill = if (privateFavourites) {
			if (isNightMode) Color.parseColor("#1A1A1A") else palette.surfaceContainer
		} else {
			favouritesInnerTrackFillInt(surfaceStyleConfig, palette, isNightMode)
		}

		findViewById<MaterialButtonToggleGroup>(R.id.toggle_content_type)?.apply {
			val toggleInset = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_INSET_DP)
			setPadding(toggleInset, toggleInset, toggleInset, toggleInset)
			background = if (privateFavourites) {
				GradientDrawable().apply {
					cornerRadius = surfaceRadius
					setColor(innerTrackFill)
				}
			} else {
				this@MiyorareFavouritesHeaderLayout.findViewById<View>(R.id.favourites_content_controls)
					?.let {
						it.background = GradientDrawable().apply {
							cornerRadius = surfaceRadius
							setColor(innerTrackFill)
						}
					}
				null
			}
			val states = arrayOf(
				intArrayOf(android.R.attr.state_checked, android.R.attr.state_enabled),
				intArrayOf(-android.R.attr.state_enabled),
				intArrayOf(),
			)
			val selectedFill = activeGlassFillColorInt(palette.primary, isNightMode, surfaceStyleConfig.entireUi.style)
			val selectedForeground = activeGlassContentColorInt(palette.primary, isNightMode, surfaceStyleConfig.entireUi.style)
			val fills = ColorStateList(
				states,
				intArrayOf(
					selectedFill,
					ColorUtils.setAlphaComponent(palette.surfaceContainerHigh, 150),
					Color.TRANSPARENT,
				),
			)
			val text = ColorStateList(
				states,
				intArrayOf(
					selectedForeground,
					ColorUtils.setAlphaComponent(palette.onSurfaceVariant, 110),
					if (isNightMode) Color.parseColor("#B3B3B3") else palette.onSurfaceVariant,
				),
			)
			val luminousTopRim = ColorUtils.setAlphaComponent(luminousAccentOrWhiteInt(palette.primary), 97)
			val luminousBottomRim = ColorUtils.setAlphaComponent(Color.WHITE, 15)
			for (index in 0 until childCount) {
				(getChildAt(index) as? MaterialButton)?.apply {
					setTextColor(text)
					cornerRadius = controlRadius
					backgroundTintList = fills
					iconTint = text
					this.strokeWidth = 0
					strokeColor = ColorStateList.valueOf(Color.TRANSPARENT)
					foreground = if (surfaceStyleConfig.entireUi.isLuminousGlass) {
						StateListDrawable().apply {
							addState(
								intArrayOf(android.R.attr.state_checked),
								LiquidGlassSurfaceDrawable(
									fillColor = Color.TRANSPARENT,
									cornerRadiusPx = controlRadius.toFloat(),
									strokeWidthPx = (0.8f * density).coerceAtLeast(1f),
									darkTheme = isNightMode,
									elevated = true,
									rimTopColor = luminousTopRim,
									rimBottomColor = luminousBottomRim,
								),
							)
						}
					} else if (surfaceStyleConfig.entireUi.isLiquidGlass) {
						StateListDrawable().apply {
							addState(
								intArrayOf(android.R.attr.state_checked),
								LiquidGlassSurfaceDrawable(
									fillColor = Color.TRANSPARENT,
									cornerRadiusPx = controlRadius.toFloat(),
									strokeWidthPx = strokeWidth.toFloat(),
									darkTheme = isNightMode,
									elevated = true,
								),
							)
						}
					} else {
						null
					}
					insetTop = 0
					insetBottom = 0
					stateListAnimator = null
					elevation = 0f
				}
			}
		}

		findViewById<TabLayout>(R.id.tabs)?.apply {
			val selectedTabFill = if (privateFavourites) {
				val surface = palette.surface
				val container = palette.primaryContainer
				ColorUtils.blendARGB(surface, container, 0.52f)
			} else {
				activeGlassFillColorInt(palette.primary, isNightMode, surfaceStyleConfig.entireUi.style)
			}
			val selectedTabFg = if (privateFavourites) {
				dynamicContentColorInt(selectedTabFill)
			} else {
				activeGlassContentColorInt(palette.primary, isNightMode, surfaceStyleConfig.entireUi.style)
			}
			setSelectedTabIndicatorColor(Color.TRANSPARENT)
			setTabTextColors(
				if (isNightMode) Color.parseColor("#B3B3B3") else palette.onSurfaceVariant,
				selectedTabFg,
			)
			setTabRippleColor(
				ColorStateList.valueOf(
					ColorUtils.setAlphaComponent(palette.primary, 28),
				),
			)
			if (!privateFavourites) {
				for (i in 0 until tabCount) {
					val tabView = getTabAt(i)?.view ?: continue
					val activeDrawable = surfaceStyleConfig.createActiveGlassDrawable(
						accentColor = palette.primary,
						cornerRadiusPx = MiyorareVisualTokens.RADIUS_SMALL_DP * density,
						darkTheme = isNightMode,
						strokeWidthPx = strokeWidth,
						isFloatingNavBar = false,
					)
					val tabStates = StateListDrawable().apply {
						addState(intArrayOf(android.R.attr.state_selected), activeDrawable)
						addState(intArrayOf(), android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
					}
					val bg = RippleDrawable(
						ColorStateList.valueOf(glass?.glow ?: ColorUtils.setAlphaComponent(palette.primary, 16)),
						InsetDrawable(
							tabStates,
							0,
							(1f * density).roundToInt(),
							0,
							(1f * density).roundToInt(),
						),
						null,
					)
					val start = tabView.paddingStart
					val top = tabView.paddingTop
					val end = tabView.paddingEnd
					val bottom = tabView.paddingBottom
					tabView.background = bg
					tabView.setPaddingRelative(start, top, end, bottom)
					tabView.refreshDrawableState()
					tabView.invalidate()
				}
			}
		}

		// Category rail sits inside the unified Header Card using the inner layer contrast fill.
		findViewById<View>(R.id.category_navigation_row)?.background = GradientDrawable().apply {
			cornerRadius = surfaceRadius
			setColor(innerTrackFill)
		}
		findViewById<android.widget.TextView>(R.id.button_category_set)?.apply {
			val content = if (privateFavourites) palette.onSurfaceVariant else Color.WHITE
			setTextColor(ColorStateList(
				arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
				intArrayOf(ColorUtils.setAlphaComponent(content, 110), content),
			))
			compoundDrawableTintList = textColors
			background = RippleDrawable(
				ColorStateList.valueOf(
					if (privateFavourites) ColorUtils.setAlphaComponent(palette.primary, 28) else glass!!.glow,
				),
				GradientDrawable().apply {
					cornerRadius = controlRadius.toFloat()
					// Set selection is an action within the shared rail, not a second capsule.
					setColor(if (privateFavourites) ColorUtils.setAlphaComponent(content, 12) else Color.TRANSPARENT)
				},
				null,
			)
		}
		findViewById<MaterialButton>(R.id.button_category_picker)?.apply {
			val pickerBg = if (privateFavourites) palette.primaryContainer else Color.TRANSPARENT
			backgroundTintList = ColorStateList.valueOf(pickerBg)
			val pickerFg = if (privateFavourites) dynamicContentColorInt(pickerBg) else glass!!.content
			setTextColor(pickerFg)
			iconTint = ColorStateList.valueOf(if (privateFavourites) pickerFg else glass!!.selectedBorder)
			cornerRadius = controlRadius
			this.strokeWidth = 0
			foreground = null
			elevation = 0f
		}
		headingControls.sync(true, privateFavourites, showToolbarHeading)
	}

	private fun applyNormalHeaderGeometry(
		palette: MiyorareViewPalette,
		glass: MiyorareNeonGlassColors,
		density: Float,
	) {
		fun dp(value: Float) = (value * density).roundToInt()
		findViewById<android.widget.TextView>(R.id.text_favourites_title)?.apply {
			textSize = MiyorareFavouritesVisualSpec.TITLE_TEXT_SP
			includeFontPadding = false
			(layoutParams as? LinearLayout.LayoutParams)?.let { params ->
				params.marginStart = dp(MiyorareFavouritesVisualSpec.TITLE_HORIZONTAL_MARGIN_DP)
				params.marginEnd = dp(MiyorareFavouritesVisualSpec.TITLE_HORIZONTAL_MARGIN_DP)
				params.topMargin = 0
				params.bottomMargin = 0
				layoutParams = params
			}
		}
		findViewById<android.widget.TextView>(R.id.text_favourites_subtitle)?.apply {
			textSize = MiyorareFavouritesVisualSpec.SUBTITLE_TEXT_SP
			includeFontPadding = false
			(layoutParams as? LinearLayout.LayoutParams)?.let { params ->
				params.marginStart = dp(MiyorareFavouritesVisualSpec.TITLE_HORIZONTAL_MARGIN_DP)
				params.marginEnd = dp(MiyorareFavouritesVisualSpec.TITLE_HORIZONTAL_MARGIN_DP)
				params.topMargin = dp(MiyorareFavouritesVisualSpec.TITLE_SUBTITLE_GAP_DP)
				params.bottomMargin = 0
				layoutParams = params
			}
		}
		findViewById<LinearLayout>(R.id.favourites_content_controls)?.apply {
			(layoutParams as? LinearLayout.LayoutParams)?.let { params ->
				params.marginStart = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_HORIZONTAL_MARGIN_DP)
				params.marginEnd = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_HORIZONTAL_MARGIN_DP)
				params.topMargin = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_TOP_GAP_DP)
				params.bottomMargin = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_BOTTOM_GAP_DP)
				layoutParams = params
			}
		}
		findViewById<MaterialButtonToggleGroup>(R.id.toggle_content_type)?.apply {
			val toggleInset = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_INSET_DP)
			setPadding(toggleInset, toggleInset, toggleInset, toggleInset)
			(layoutParams as? LinearLayout.LayoutParams)?.let { params ->
				params.width = 0
				params.weight = 1f
				params.height = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_HEIGHT_DP)
				params.setMargins(0, 0, 0, 0)
				params.marginStart = 0
				params.marginEnd = 0
				layoutParams = params
			}
		}
		val headingButtons = listOfNotNull(
			findViewById<ImageButton>(R.id.button_favourites_heading_hide),
			findViewById<ImageButton>(R.id.button_favourites_heading_show),
			if (parent is AppBarLayout && usesLandscapeToolbarHeading()) {
				rootView.findViewById<ImageButton>(R.id.button_landscape_favourites_heading_hide)
			} else null,
		)
		for (button in headingButtons) {
			button.imageTintList = ColorStateList.valueOf(glass.content)
			val fill = GradientDrawable().apply {
				shape = GradientDrawable.OVAL
				setColor(glass.surfaceStrong)
			}
			button.background = RippleDrawable(
				ColorStateList.valueOf(glass.glow),
				InsetDrawable(fill, dp(9f)),
				null,
			)
		}
		for (buttonId in intArrayOf(R.id.button_content_manga, R.id.button_content_novel)) {
			findViewById<MaterialButton>(buttonId)?.apply {
				minimumHeight = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_BUTTON_MIN_HEIGHT_DP)
				setPaddingRelative(paddingStart, 0, paddingEnd, 0)
				textSize = MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_TEXT_SP
				setIconResource(
					if (buttonId == R.id.button_content_manga) R.drawable.ic_book_page else R.drawable.ic_novel_book,
				)
				iconSize = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_ICON_DP)
				iconPadding = dp(MiyorareFavouritesVisualSpec.CONTENT_TOGGLE_ICON_GAP_DP)
				iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
			}
		}
		findViewById<LinearLayout>(R.id.category_navigation_row)?.apply {
			minimumHeight = dp(MiyorareFavouritesVisualSpec.CATEGORY_RAIL_HEIGHT_DP)
			setPadding(dp(3f), dp(1f), dp(3f), dp(1f))
			(layoutParams as? LinearLayout.LayoutParams)?.let { params ->
				params.marginStart = dp(MiyorareFavouritesVisualSpec.CATEGORY_RAIL_HORIZONTAL_MARGIN_DP)
				params.marginEnd = dp(MiyorareFavouritesVisualSpec.CATEGORY_RAIL_HORIZONTAL_MARGIN_DP)
				params.topMargin = dp(MiyorareFavouritesVisualSpec.CATEGORY_RAIL_TOP_GAP_DP)
				params.bottomMargin = dp(MiyorareFavouritesVisualSpec.CATEGORY_RAIL_BOTTOM_GAP_DP)
				layoutParams = params
			}
		}
		findViewById<TabLayout>(R.id.tabs)?.apply {
			// The sibling Set chip stays pinned while this remaining-width viewport scrolls.
			minimumHeight = dp(MiyorareFavouritesVisualSpec.CATEGORY_RAIL_HEIGHT_DP)
			background = null
			setPadding(0, 0, 0, 0)
			elevation = 0f
			(getChildAt(0) as? LinearLayout)?.apply {
				showDividers = LinearLayout.SHOW_DIVIDER_BEGINNING or LinearLayout.SHOW_DIVIDER_MIDDLE
				dividerDrawable = GradientDrawable().apply {
					setColor(ColorUtils.setAlphaComponent(Color.WHITE, 128))
					setSize(dp(1f).coerceAtLeast(1), dp(20f))
				}
				dividerPadding = dp(7f)
			}
		}
	}

	private fun createNormalGlassOutline(
		glass: MiyorareNeonGlassColors,
		radius: Float,
		density: Float,
	): Drawable = GradientDrawable().apply {
		setColor(Color.TRANSPARENT)
		cornerRadius = radius
		setStroke(density.roundToInt().coerceAtLeast(1), glass.border)
	}

	private fun createNormalContentToggleBackground(
		glass: MiyorareNeonGlassColors,
		radius: Float,
	): Drawable {
		// The selected half is only a tonal fill. The parent owns the sole border.
		val selectedFill = GradientDrawable(
			GradientDrawable.Orientation.LEFT_RIGHT,
			intArrayOf(
				glass.selectedSurface,
				ColorUtils.blendARGB(glass.selectedSurface, glass.innerHighlight, 0.30f),
				glass.selectedSurface,
			),
		).apply {
			cornerRadius = radius
		}
		val states = StateListDrawable().apply {
			addState(
				intArrayOf(android.R.attr.state_checked, android.R.attr.state_enabled),
				selectedFill,
			)
			addState(intArrayOf(), GradientDrawable().apply {
				setColor(Color.TRANSPARENT)
				cornerRadius = radius
			})
		}
		val mask = GradientDrawable().apply {
			setColor(Color.WHITE)
			cornerRadius = radius
		}
		return RippleDrawable(
			ColorStateList.valueOf(
				ColorUtils.setAlphaComponent(glass.glow, (Color.alpha(glass.glow) * 0.46f).roundToInt()),
			),
			states,
			mask,
		)
	}

	private fun createNormalGlassSurface(
		glass: MiyorareNeonGlassColors,
		radius: Float,
		density: Float,
		selected: Boolean,
	): Drawable {
		val surface = if (selected) glass.selectedSurface else glass.railSurface
		val highlight = if (selected) glass.innerHighlight else glass.surfaceStrong
		val edge = if (selected) glass.selectedBorder else glass.border
		return GradientDrawable(
			GradientDrawable.Orientation.LEFT_RIGHT,
			intArrayOf(
				surface,
				ColorUtils.blendARGB(surface, highlight, if (selected) 0.18f else 0.24f),
				surface,
			),
		).apply {
			cornerRadius = radius
			// One tinted plane and one outline rather than concentric halo strokes.
			setStroke(
				density.roundToInt().coerceAtLeast(1),
				ColorUtils.setAlphaComponent(edge, (Color.alpha(edge) * 0.74f).roundToInt()),
			)
		}
	}

	private fun createFavouritesHeaderDrawable(
		palette: MiyorareViewPalette,
		variant: MiyorareHeaderShapeDrawable.Variant,
		privateFavourites: Boolean,
	): Drawable {
		val privateSpec = if (privateFavourites) context.privateFavouritesVisualSpecFromPreferences() else null
		return if (privateSpec != null) {
			MiyorarePrivateFavouritesHeaderDrawable(
				palette = palette,
				variant = variant,
				spec = privateSpec,
				density = resources.displayMetrics.density,
			)
		} else {
			MiyorareHeaderShapeDrawable(
				palette = palette,
				variant = variant,
				density = resources.displayMetrics.density,
				extendFavouritesArtwork = !privateFavourites &&
					variant == MiyorareHeaderShapeDrawable.Variant.FAVOURITES_BODY,
			)
		}
	}

	private fun usesSharedNormalFavouritesBackdrop(privateFavourites: Boolean): Boolean =
		!privateFavourites && rootView.findViewById<View>(R.id.app_background) != null

	private fun applyGlobalAppBarChrome(
		palette: MiyorareViewPalette,
		privateFavourites: Boolean,
		sharedNormalBackdrop: Boolean,
	) {
		val appBar = rootView.findViewById<AppBarLayout>(R.id.appbar) ?: return
		val searchBar = rootView.findViewById<SearchBar>(R.id.search_bar)
		val searchRow = rootView.findViewById<LinearLayout>(R.id.layout_search)
		if (decoratedAppBar !== appBar) {
			restoreGlobalAppBarChrome()
			decoratedAppBar = appBar
			decoratedSearchBar = searchBar
			originalAppBarBackground = appBar.background
			originalSearchBackgroundTint = searchBar?.backgroundTintList
			originalSearchForeground = searchBar?.foreground
			originalSearchHintColors = searchBar?.textView?.hintTextColors
			originalSearchTextColors = searchBar?.textView?.textColors
			originalSearchIcon = searchBar?.navigationIcon
			originalSearchElevation = searchBar?.elevation
			originalSearchGeometry = searchBar?.let {
				SearchBarGeometry(
					layoutHeight = it.layoutParams.height,
					minimumHeight = it.minimumHeight,
					marginEnd = (it.layoutParams as? ViewGroup.MarginLayoutParams)?.marginEnd ?: 0,
				)
			}
			originalSearchRowGeometry = searchRow?.takeIf { it.childCount >= 3 }?.let { row ->
				// The landscape row starts with a title, not with the Settings control.
				val startFrame = row.findViewById<MaterialButton>(R.id.button_settings)?.parent as? View
					?: return@let null
				val endFrame = row.findViewById<MaterialButton>(R.id.button_overflow)?.parent as? View
					?: return@let null
				SearchRowGeometry(
					paddingStart = row.paddingStart,
					paddingTop = row.paddingTop,
					paddingEnd = row.paddingEnd,
					paddingBottom = row.paddingBottom,
					startFrameWidth = startFrame.layoutParams.width,
					startFrameHeight = startFrame.layoutParams.height,
					startFrameMarginEnd = (startFrame.layoutParams as? ViewGroup.MarginLayoutParams)?.marginEnd ?: 0,
					endFrameWidth = endFrame.layoutParams.width,
					endFrameHeight = endFrame.layoutParams.height,
				)
			}
			for (id in intArrayOf(R.id.button_settings, R.id.button_overflow)) {
				rootView.findViewById<MaterialButton>(id)?.let { button ->
					originalIconButtonChrome[id] = IconButtonChrome(
						backgroundTint = button.backgroundTintList,
						iconTint = button.iconTint,
						strokeColor = button.strokeColor,
						strokeWidth = button.strokeWidth,
						cornerRadius = button.cornerRadius,
						elevation = button.elevation,
						foreground = button.foreground,
						layoutWidth = button.layoutParams.width,
						layoutHeight = button.layoutParams.height,
						minimumWidth = button.minimumWidth,
						minimumHeight = button.minimumHeight,
						layoutGravity = (button.layoutParams as? FrameLayout.LayoutParams)?.gravity
							?: Gravity.NO_GRAVITY,
					)
				}
			}
		}

		appBar.background = if (sharedNormalBackdrop) {
			null
		} else {
			createFavouritesHeaderDrawable(
				palette,
				MiyorareHeaderShapeDrawable.Variant.FAVOURITES_TOP,
				privateFavourites,
			)
		}
		appBar.elevation = 0f
		searchBar?.apply {
			val fill = palette.favouritesControlFill(privateFavourites)
			val foreground = favouritesControlForeground(fill)
			backgroundTintList = ColorStateList.valueOf(fill)
			textView.setHintTextColor(foreground)
			textView.setTextColor(foreground)
			originalSearchIcon?.constantState?.newDrawable(resources)?.mutate()?.let { icon ->
				navigationIcon = icon
				navigationIcon?.setTint(foreground)
			}
		}
		if (privateFavourites) return

		val density = resources.displayMetrics.density
		fun dp(value: Float) = (value * density).roundToInt()
		val darkMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
			Configuration.UI_MODE_NIGHT_YES
		val surfaceStyleConfig = SurfaceStyleConfig.fromPreferences(context)
		val neutralFill = if (darkMode) Color.parseColor("#141418") else palette.surfaceContainer
		val neutralIcon = if (darkMode) Color.parseColor("#F2F2F2") else palette.onSurface
		val statusTopInset = androidx.core.view.ViewCompat.getRootWindowInsets(appBar)
			?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top ?: 0
		val strokeWidthPx = dp(1f).coerceAtLeast(1)

		// Single unified flush top edge-to-edge blurred Header Card (0dp top/horizontal margin,
		// 24dp bottom-only rounded corners) rendered by a ComposeView behind AppBarLayout using
		// the exact same hazeState + SurfaceStyle pipeline as FloatingBottomNavigationView.
		if (sharedNormalBackdrop) {
			appBar.background = null
			appBar.elevation = 0f
			headerBaseColorState.value = neutralFill
			headerAccentColorState.value = palette.primary
			headerDarkThemeState.value = darkMode
			ensureHeaderBackdropAttached(appBar)
		} else {
			detachHeaderBackdrop()
		}

		// Ensure insetsHolder provides status bar height so controls sit cleanly below the status bar.
		val insetsHolder = appBar.findViewById<View>(R.id.insetsHolder)
		if (sharedNormalBackdrop && insetsHolder != null && insetsHolder.height == 0 && statusTopInset > 0) {
			insetsHolder.minimumHeight = statusTopInset
		}

		// Use the inner layer contrast fill for controls inside the unified Header Card
		val searchBgColor = favouritesInnerTrackFillInt(surfaceStyleConfig, palette, darkMode)
		val sideControlSize = dp(MiyorareFavouritesVisualSpec.SEARCH_SIDE_BUTTON_DP)
		val innerHorizontalPadding = dp(MiyorareFavouritesVisualSpec.SEARCH_ROW_HORIZONTAL_MARGIN_DP + 6f)
		searchRow?.takeIf { it.childCount >= 3 }?.apply {
			setPaddingRelative(
				innerHorizontalPadding,
				dp(8f),
				innerHorizontalPadding,
				dp(MiyorareFavouritesVisualSpec.SEARCH_ROW_BOTTOM_PADDING_DP),
			)
			val startFrame = findViewById<MaterialButton>(R.id.button_settings)?.parent as? View
			(startFrame?.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
				params.width = sideControlSize
				params.height = sideControlSize
				params.marginEnd = dp(MiyorareFavouritesVisualSpec.SEARCH_CONTROL_GAP_DP)
				startFrame?.layoutParams = params
			}
			val endFrame = findViewById<MaterialButton>(R.id.button_overflow)?.parent as? View
			(endFrame?.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
				params.width = sideControlSize
				params.height = sideControlSize
				endFrame?.layoutParams = params
			}
		}
		searchBar?.apply {
			val visualHeight = dp(MiyorareFavouritesVisualSpec.SEARCH_VISUAL_HEIGHT_DP)
			(layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
				val gap = dp(MiyorareFavouritesVisualSpec.SEARCH_CONTROL_GAP_DP)
				params.height = visualHeight
				// SearchBar's Material style contributes horizontal margins of its own. The golden
				// chrome already owns the inter-control gap, so reset both resolved and relative margins.
				params.leftMargin = 0
				params.rightMargin = gap
				params.marginStart = 0
				params.marginEnd = gap
				layoutParams = params
			} ?: run {
				layoutParams = layoutParams.apply { height = visualHeight }
			}
			minimumHeight = visualHeight
			backgroundTintList = ColorStateList.valueOf(searchBgColor)
			foreground = null
			elevation = 0f
		}
		for (id in intArrayOf(R.id.button_settings, R.id.button_overflow)) {
			rootView.findViewById<MaterialButton>(id)?.apply {
				val visualSize = sideControlSize
				layoutParams = layoutParams.apply {
					width = visualSize
					height = visualSize
					if (this is FrameLayout.LayoutParams) gravity = Gravity.CENTER
				}
				minimumWidth = visualSize
				minimumHeight = visualSize
				backgroundTintList = ColorStateList.valueOf(searchBgColor)
				iconTint = ColorStateList.valueOf(neutralIcon)
				cornerRadius = dp(MiyorareFavouritesVisualSpec.SEARCH_RADIUS_DP)
				strokeWidth = 0
				strokeColor = ColorStateList.valueOf(Color.TRANSPARENT)
				foreground = null
				elevation = 0f
			}
		}
	}

	private fun favouritesInnerTrackFillInt(
		config: SurfaceStyleConfig,
		palette: MiyorareViewPalette,
		darkTheme: Boolean,
	): Int = when {
		config.entireUi.isLuminousGlass && darkTheme -> ColorUtils.setAlphaComponent(Color.WHITE, 23)  // ~0.09f
		config.entireUi.isLuminousGlass -> ColorUtils.setAlphaComponent(Color.WHITE, 56)               // ~0.22f
		config.entireUi.isLiquidGlass && darkTheme -> ColorUtils.setAlphaComponent(Color.WHITE, 18)    // ~0.07f
		config.entireUi.isLiquidGlass -> ColorUtils.setAlphaComponent(Color.BLACK, 13)                 // ~0.05f
		darkTheme -> Color.parseColor("#242428")
		else -> ColorUtils.setAlphaComponent(palette.surfaceContainerHigh, 190)
	}

	private fun isPrivateFavouritesHost(): Boolean {
		val activity = context.findActivity() ?: return false
		return activity.intent?.getIntExtra(EXTRA_FAVOURITE_SPACE, FavouriteSpace.NORMAL.dbValue) ==
			FavouriteSpace.PRIVATE.dbValue
	}

	fun setHazeState(hazeState: HazeState) {
		// Keep header hazeSource isolated from MainActivity.sharedHazeState so
		// it does not collide with FloatingBottomNavigationView's hazeSource.
		@Suppress("UNUSED_EXPRESSION")
		hazeState
	}

	fun setBackdropBackgroundView(view: View?) {
		backdropBackgroundView = view
		if (isAttachedToWindow && isHeaderGlass) {
			captureBackdropIfNeeded(force = true)
		}
	}

	fun setBackdropSource(sourceView: View?) {
		if (backdropSourceView === sourceView) return
		backdropSourceView?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDrawListener)
		backdropSourceView = sourceView
		if (isAttachedToWindow && sourceView != null) {
			sourceView.viewTreeObserver.addOnPreDrawListener(preDrawListener)
			captureBackdropIfNeeded(force = true)
		}
	}

	fun invalidateBackdrop() {
		if (isAttachedToWindow && isHeaderGlass) {
			post { captureBackdropIfNeeded(force = true) }
		}
	}

	private fun connectMainActivityBackdropIfNeeded() {
		val host = context.findActivity() as? MainActivity ?: return
		if (backdropSourceView == null) {
			setBackdropBackgroundView(host.backdropBackgroundView)
			setBackdropSource(host.backdropSourceView)
		}
	}

	private fun applyPinnedScrollFlags() {
		val appBar = (parent as? AppBarLayout) ?: rootView.findViewById<AppBarLayout>(R.id.appbar) ?: return
		val navPinned = surfacePrefs.getBoolean(AppSettings.KEY_NAV_PINNED, false)
		val favouritesPinned = FavouriteHeaderScrollMode.current(context) == FavouriteHeaderScrollMode.PINNED
		val pinned = navPinned || favouritesPinned
		val targetFlags = if (pinned) {
			0
		} else {
			AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or
				AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS or
				AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP
		}
		for (index in 0 until appBar.childCount) {
			val child = appBar.getChildAt(index)
			val lp = child.layoutParams as? AppBarLayout.LayoutParams ?: continue
			if (lp.scrollFlags != targetFlags) {
				lp.scrollFlags = targetFlags
				child.layoutParams = lp
			}
		}
		if (pinned) {
			appBar.setExpanded(true, false)
		}
		appBar.requestLayout()
	}

	private fun createHeaderBackdropView(): ComposeView = ComposeView(context).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		isClickable = false
		isFocusable = false
		importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
		setContent {
			MiyorareTheme {
				val activeHazeState by sharedHazeStateFlow.collectAsState()
				CompositionLocalProvider(LocalHazeState provides activeHazeState) {
					val surfaceConfig = LocalSurfaceStyleConfig.current
					val profile = surfaceConfig.entireUi
					val baseColorInt by headerBaseColorState.collectAsState()
					val accentColorInt by headerAccentColorState.collectAsState()
					val isDark by headerDarkThemeState.collectAsState()
					val baseColor = ComposeColor(baseColorInt)
					val accentColor = ComposeColor(accentColorInt)
					val backdropBitmap = backdropImageState.value
					val backdropFrame = backdropFrameState.intValue
					val headerShape = RoundedCornerShape(
						topStart = 0.dp,
						topEnd = 0.dp,
						bottomStart = 24.dp,
						bottomEnd = 24.dp,
					)
					val useLiveHaze = profile.isGlass && backdropBitmap != null

					Box(
						modifier = Modifier
							.fillMaxSize()
							.clip(headerShape),
					) {
						if (useLiveHaze && backdropBitmap != null) {
							@Suppress("UNUSED_EXPRESSION")
							backdropFrame
							Image(
								bitmap = backdropBitmap,
								contentDescription = null,
								contentScale = ContentScale.Crop,
								modifier = Modifier
									.matchParentSize()
									.hazeSource(state = activeHazeState),
							)
						}
						val surfaceModifier = if (useLiveHaze) {
							Modifier
								.matchParentSize()
								.clip(headerShape)
								.surfaceStyleFinish(
									config = surfaceConfig,
									baseColor = baseColor,
									shape = headerShape,
									darkTheme = isDark,
									accent = accentColor,
									isFloatingNavBar = false,
									minSolidAlpha = 0.55f,
									hazeState = activeHazeState,
								)
						} else {
							val fallbackColor = when {
								profile.isLuminousGlass -> luminousGlassTintColor(
									profile = profile,
									accent = accentColor,
									darkTheme = isDark,
									forLiveHaze = false,
								)
								profile.isLiquidGlass -> smokedGlassBaseColor(
									baseColor = baseColor,
									accent = accentColor,
									darkTheme = isDark,
								).copy(alpha = profile.glassTintAlpha(darkTheme = isDark))
								else -> baseColor.copy(alpha = profile.solidAlpha(minSolidAlpha = 0.55f))
							}
							val fallbackBorder = if (profile.isLuminousGlass) {
								Modifier.border(
									width = 0.8.dp,
									brush = luminousGlassRimBrush(accentColor),
									shape = headerShape,
								)
							} else {
								Modifier
							}
							Modifier
								.matchParentSize()
								.clip(headerShape)
								.background(fallbackColor, headerShape)
								.then(fallbackBorder)
						}
						Box(modifier = surfaceModifier)
					}
				}
			}
		}
	}

	private fun ensureHeaderBackdropAttached(appBar: AppBarLayout) {
		connectMainActivityBackdropIfNeeded()
		val parentGroup = appBar.parent as? ViewGroup ?: return
		val backdrop = headerBackdropView ?: createHeaderBackdropView().also {
			headerBackdropView = it
		}
		if (backdrop.parent !== parentGroup) {
			(backdrop.parent as? ViewGroup)?.removeView(backdrop)
			val appBarIndex = parentGroup.indexOfChild(appBar).coerceAtLeast(0)
			val lp = ViewGroup.MarginLayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				appBar.height.coerceAtLeast(0),
			).apply {
				setMargins(0, 0, 0, 0)
			}
			parentGroup.addView(backdrop, appBarIndex, lp)
			backdropHostParent = parentGroup
		}
		backdrop.visibility = View.VISIBLE
		if (trackedAppBar !== appBar) {
			trackedAppBar?.removeOnOffsetChangedListener(appBarOffsetListener)
			trackedAppBar?.removeOnLayoutChangeListener(appBarLayoutListener)
			trackedAppBar = appBar
			appBar.addOnOffsetChangedListener(appBarOffsetListener)
			appBar.addOnLayoutChangeListener(appBarLayoutListener)
		}
		syncBackdropBounds(appBar, lastAppBarOffset)
		if (isHeaderGlass) {
			captureBackdropIfNeeded(force = true)
		}
	}

	private fun syncBackdropBounds(appBar: AppBarLayout, verticalOffset: Int) {
		val backdrop = headerBackdropView ?: return
		val targetHeight = appBar.height.coerceAtLeast(0)
		val lp = backdrop.layoutParams
		if (lp != null && lp.height != targetHeight) {
			lp.height = targetHeight
			backdrop.layoutParams = lp
		}
		backdrop.translationY = verticalOffset.toFloat()
	}

	private fun detachHeaderBackdrop() {
		trackedAppBar?.removeOnOffsetChangedListener(appBarOffsetListener)
		trackedAppBar?.removeOnLayoutChangeListener(appBarLayoutListener)
		trackedAppBar = null
		headerBackdropView?.let { backdrop ->
			backdrop.visibility = View.GONE
			(backdrop.parent as? ViewGroup)?.removeView(backdrop)
		}
		backdropHostParent = null
	}

	private fun captureBackdropIfNeeded(force: Boolean) {
		val appBar = trackedAppBar ?: return
		if (isCapturingBackdrop || !isHeaderGlass || !isShown || !appBar.isShown) return
		val source = backdropSourceView ?: return
		if (source.width <= 0 || source.height <= 0 || appBar.width <= 0 || appBar.height <= 0) return
		val now = SystemClock.uptimeMillis()
		if (!force && now - lastCaptureTimeMs < 8L) return
		lastCaptureTimeMs = now
		isCapturingBackdrop = true
		try {
			val scale = 0.22f
			val targetW = (appBar.width * scale).toInt().coerceAtLeast(16)
			val targetH = (appBar.height * scale).toInt().coerceAtLeast(16)
			val bmp = backdropBitmap?.takeIf { it.width == targetW && it.height == targetH && !it.isRecycled }
				?: Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also {
					backdropBitmap = it
				}
			appBar.getLocationInWindow(appBarLocation)
			val targetLeft = appBarLocation[0].toFloat()
			val targetTop = appBarLocation[1].toFloat()
			bmp.eraseColor(Color.TRANSPARENT)
			val canvas = Canvas(bmp)
			canvas.scale(scale, scale)

			// 1) Draw custom wallpaper background if visible so blur reacts to wallpaper + covers together.
			backdropBackgroundView?.takeIf { it.isShown && it.width > 0 && it.height > 0 }?.let { bg ->
				bg.getLocationInWindow(bgLocation)
				canvas.save()
				canvas.translate(bgLocation[0].toFloat() - targetLeft, bgLocation[1].toFloat() - targetTop)
				bg.draw(canvas)
				canvas.restore()
			}

			// 2) Draw scrolling fragment content (manga/novel covers & grids).
			source.getLocationInWindow(sourceLocation)
			canvas.translate(sourceLocation[0].toFloat() - targetLeft, sourceLocation[1].toFloat() - targetTop)
			source.draw(canvas)

			backdropImageState.value = bmp.asImageBitmap()
			backdropFrameState.intValue++
		} catch (_: Throwable) {
			// Guard against transient hardware canvas draw exceptions during transitions.
		} finally {
			isCapturingBackdrop = false
		}
	}

	private fun restoreGlobalAppBarChrome() {
		detachHeaderBackdrop()
		decoratedAppBar?.background = originalAppBarBackground
		decoratedSearchBar?.apply {
			backgroundTintList = originalSearchBackgroundTint
			foreground = originalSearchForeground
			originalSearchHintColors?.let { textView.setHintTextColor(it) }
			originalSearchTextColors?.let { textView.setTextColor(it) }
			navigationIcon = originalSearchIcon
			originalSearchElevation?.let { elevation = it }
			originalSearchGeometry?.let { geometry ->
				layoutParams = layoutParams.apply {
					height = geometry.layoutHeight
					if (this is ViewGroup.MarginLayoutParams) marginEnd = geometry.marginEnd
				}
				minimumHeight = geometry.minimumHeight
			}
		}
		rootView.findViewById<LinearLayout>(R.id.layout_search)?.let { row ->
			originalSearchRowGeometry?.let { geometry ->
				row.setPaddingRelative(
					geometry.paddingStart,
					geometry.paddingTop,
					geometry.paddingEnd,
					geometry.paddingBottom,
				)
				if (row.childCount >= 3) {
					val startFrame = row.findViewById<MaterialButton>(R.id.button_settings)?.parent as? View
					(startFrame?.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
						params.width = geometry.startFrameWidth
						params.height = geometry.startFrameHeight
						params.marginEnd = geometry.startFrameMarginEnd
						startFrame?.layoutParams = params
					}
					val endFrame = row.findViewById<MaterialButton>(R.id.button_overflow)?.parent as? View
					(endFrame?.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
						params.width = geometry.endFrameWidth
						params.height = geometry.endFrameHeight
						endFrame?.layoutParams = params
					}
				}
			}
		}
		for ((id, chrome) in originalIconButtonChrome) {
			rootView.findViewById<MaterialButton>(id)?.apply {
				backgroundTintList = chrome.backgroundTint
				iconTint = chrome.iconTint
				strokeColor = chrome.strokeColor
				strokeWidth = chrome.strokeWidth
				cornerRadius = chrome.cornerRadius
				elevation = chrome.elevation
				foreground = chrome.foreground
				layoutParams = layoutParams.apply {
					width = chrome.layoutWidth
					height = chrome.layoutHeight
					if (this is FrameLayout.LayoutParams) gravity = chrome.layoutGravity
				}
				minimumWidth = chrome.minimumWidth
				minimumHeight = chrome.minimumHeight
			}
		}
		originalIconButtonChrome.clear()
		decoratedAppBar = null
		decoratedSearchBar = null
		originalAppBarBackground = null
		originalSearchBackgroundTint = null
		originalSearchForeground = null
		originalSearchHintColors = null
		originalSearchTextColors = null
		originalSearchIcon = null
		originalSearchElevation = null
		originalSearchGeometry = null
		originalSearchRowGeometry = null
	}
}

/** Preset-aware Semi Decorative top chrome for the Compose manga-details hero. */
class MiyorareDetailsHeaderAppBarLayout @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyleAttr: Int = com.google.android.material.R.attr.appBarLayoutStyle,
) : AppBarLayout(context, attrs, defStyleAttr) {

	private var detailsMaterial: MangaDetailsMaterial? = null
	private data class HostChrome(val drawable: Drawable?, val padding: androidx.core.graphics.Insets)
	private val hostBackgrounds = mutableMapOf<View, HostChrome>()

	internal fun showDetailsMaterial(material: MangaDetailsMaterial?) {
		if (detailsMaterial == material) return
		detailsMaterial = material
		if (material == null) {
			restoreHostBackgrounds()
		} else {
			findViewById<MaterialToolbar>(R.id.toolbar)?.let(::applyMaterialChrome)
			// ActionMenuView may be attached only after menu inflation.
			post { findViewById<MaterialToolbar>(R.id.toolbar)?.let(::applyMaterialChrome) }
		}
	}

	private fun restoreHostBackgrounds() {
		for ((view, chrome) in hostBackgrounds) {
			view.background = chrome.drawable
			val padding = chrome.padding
			view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
		}
		hostBackgrounds.clear()
	}

	private fun applyMaterialChrome(toolbar: MaterialToolbar) {
		val material = detailsMaterial ?: return
		val density = resources.displayMetrics.density
		val (roundness, orientation) = when (material.style) {
			MangaDetailsVisualStyle.AURORA, MangaDetailsVisualStyle.BLOOM -> 22f to GradientDrawable.Orientation.TL_BR
			MangaDetailsVisualStyle.MANGA_INK, MangaDetailsVisualStyle.NEXUS -> 8f to GradientDrawable.Orientation.LEFT_RIGHT
			MangaDetailsVisualStyle.ROYAL, MangaDetailsVisualStyle.ATELIER -> 12f to GradientDrawable.Orientation.LEFT_RIGHT
			MangaDetailsVisualStyle.TITANIUM -> 16f to GradientDrawable.Orientation.BL_TR
			else -> 18f to GradientDrawable.Orientation.TOP_BOTTOM
		}
		val glint = lerp(material.surface, material.decoration, if (material.dark) 0.17f else 0.20f)
		val colors = intArrayOf(glint.toArgb(), material.surface.toArgb(), lerp(material.surface, material.edge, 0.13f).toArgb())
		for (index in 0 until toolbar.childCount) {
			val child = toolbar.getChildAt(index)
			if (child !is ImageButton && child !is ActionMenuView) continue
			val padding = hostBackgrounds.getOrPut(child) {
				HostChrome(child.background, androidx.core.graphics.Insets.of(
					child.paddingLeft, child.paddingTop, child.paddingRight, child.paddingBottom,
				))
			}.padding
			val background = GradientDrawable(orientation, colors).apply {
				cornerRadius = density * roundness
			}
			child.background = if (child is ImageButton) RippleDrawable(
				ColorStateList.valueOf(material.accent.copy(alpha = 0.22f).toArgb()), background, null,
			) else background
			child.setPadding(padding.left, padding.top, padding.right, padding.bottom)
		}
	}

	override fun onAttachedToWindow() {
		super.onAttachedToWindow()
		post(::applyModernPresentation)
	}

	override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
		super.onWindowFocusChanged(hasWindowFocus)
		if (hasWindowFocus && isAttachedToWindow && isShown) {
			post(::applyModernPresentation)
		}
	}

	private fun applyModernPresentation() {
		val palette = context.miyorareViewPaletteFromPreferences()
		if (palette == null) {
			findViewById<MaterialToolbar>(R.id.toolbar)?.let(::applyMaterialChrome)
			return
		}
		val density = resources.displayMetrics.density
		fun dp(value: Float) = (value * density).roundToInt()

		setBackgroundColor(Color.TRANSPARENT)
		elevation = 0f
		findViewById<MaterialToolbar>(R.id.toolbar)?.apply {
			setBackgroundColor(Color.TRANSPARENT)
			setTitleTextColor(palette.onSurface)
			setContentInsetsRelative(dp(12f), dp(12f))
			contentInsetStartWithNavigation = dp(12f)
			contentInsetEndWithActions = dp(12f)
			minimumHeight = dp(58f)
			setPadding(0, dp(3f), 0, dp(3f))
			navigationIcon?.setTint(palette.onSurface)
			overflowIcon?.setTint(palette.onSurface)
			for (index in 0 until menu.size()) {
				menu.getItem(index).icon?.setTint(palette.onSurface)
			}
			post {
				restoreHostBackgrounds()
				applyFloatingDetailsToolbar(this, palette, density)
				applyMaterialChrome(this)
			}
		}
	}

	private fun applyFloatingDetailsToolbar(
		toolbar: MaterialToolbar,
		palette: MiyorareViewPalette,
		density: Float,
	) {
		fun dp(value: Float) = (value * density).roundToInt()
		val darkTheme = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
			Configuration.UI_MODE_NIGHT_YES
		val neutralFill = if (darkTheme) Color.parseColor("#1A1A1A") else palette.surfaceContainerHigh
		val navigationButton = (0 until toolbar.childCount)
			.map { toolbar.getChildAt(it) }
			.filterIsInstance<ImageButton>()
			.firstOrNull { it.parent === toolbar }
		navigationButton?.apply {
			background = GradientDrawable().apply {
				shape = GradientDrawable.OVAL
				setColor(neutralFill)
			}
			elevation = 0f
			layoutParams = layoutParams.apply {
				width = dp(48f)
				height = dp(48f)
			}
			setPadding(dp(11f), dp(11f), dp(11f), dp(11f))
		}

		val actionMenu = (0 until toolbar.childCount)
			.map { toolbar.getChildAt(it) }
			.filterIsInstance<ActionMenuView>()
			.firstOrNull()
		actionMenu?.apply {
			background = GradientDrawable().apply {
				setColor(neutralFill)
				cornerRadius = dp(24f).toFloat()
			}
			elevation = 0f
			minimumHeight = dp(48f)
			setPadding(dp(4f), 0, dp(4f), 0)
		}
	}
}
