package org.koitharu.kotatsu.core.ui.widgets

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.annotation.IdRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.NavItem
import org.koitharu.kotatsu.core.prefs.NavigationMotion
import org.koitharu.kotatsu.core.prefs.VisualEffectPreferences
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.MiyorareFavouritesVisualSpec
import org.koitharu.kotatsu.core.ui.SurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.miyorareViewPaletteFromPreferences
import org.koitharu.kotatsu.core.util.ext.findActivity
import org.koitharu.kotatsu.core.util.ext.getThemeColor
import org.koitharu.kotatsu.favourites.data.EXTRA_FAVOURITE_SPACE
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.main.ui.nav.FloatingNavBar
import org.koitharu.kotatsu.main.ui.nav.FloatingNavBarColors
import org.koitharu.kotatsu.main.ui.nav.FloatingNavBarItem
import org.koitharu.kotatsu.main.ui.nav.LegacyGlowNavBar
import org.koitharu.kotatsu.main.ui.protect.ProtectActivity
import com.google.android.material.R as materialR

/**
 * A SlidingBottomNavigationView whose visible face is rendered with Jetpack Compose as a
 * floating, pill-shaped toolbar (inspired by the Tomato app's HorizontalFloatingToolbar).
 *
 * It still owns the underlying NavigationBarView menu, so MainNavigationDelegate keeps
 * driving it through the standard menu / selectedItemId / listener APIs. The inherited
 * NavigationBarMenuView is hidden, and a ComposeView sibling renders the visible bar on top.
 * Legacy mode keeps the same navigation behaviour but uses its own lightweight glowing style.
 */
class FloatingBottomNavigationView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
) : SlidingBottomNavigationView(context, attrs) {

	private val composeItemsState = MutableStateFlow<List<FloatingNavBarItem>>(emptyList())
	private val selectedIdState = MutableStateFlow(0)
	private val previewIdState = MutableStateFlow<Int?>(null)
	private val tabBounds = mutableMapOf<Int, Rect>()
	private val movingIndicator = MutableStateFlow(false)
	private val motionFrame = mutableIntStateOf(0)
	private val labeledState = MutableStateFlow(true)
	private val navColorsState = MutableStateFlow(readNavColors())
	private val continueVisibleState = MutableStateFlow(false)
	private val continueOnLeftState = MutableStateFlow(false)
	private val legacyNavigationState = MutableStateFlow(false)
	private val solidBackgroundState = MutableStateFlow(false)
	private val sharedHazeStateFlow = MutableStateFlow(HazeState())
	private var pillWindowBounds: Rect = Rect.Zero
	private var backdropSourceView: View? = null
	private var backdropBitmap: Bitmap? = null
	private val backdropImageState = mutableStateOf<ImageBitmap?>(null)
	private val backdropFrameState = mutableIntStateOf(0)
	private var isCapturingBackdrop = false
	private var lastCaptureTimeMs = 0L
	private val sourceLocation = IntArray(2)
	private val barLocation = IntArray(2)
	private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(context) }
	private var isNavGlass = SurfaceStyleConfig.fromPreferences(context).navBar.isGlass
	private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
		when (key) {
			VisualEffectPreferences.KEY_NAV_BAR_STYLE,
			VisualEffectPreferences.KEY_NAV_BAR_GLASS_LIGHT_PASS,
			VisualEffectPreferences.KEY_NAV_BAR_GLASS_TRANSPARENCY,
			VisualEffectPreferences.KEY_NAV_BAR_SOLID_TRANSPARENCY,
			VisualEffectPreferences.KEY_ENTIRE_UI_STYLE,
			VisualEffectPreferences.KEY_SURFACE_APPLY_SCOPE,
			VisualEffectPreferences.KEY_SURFACE_STYLE,
			VisualEffectPreferences.KEY_GLASS_LIGHT_PASS,
			VisualEffectPreferences.KEY_GLASS_TRANSPARENCY,
			VisualEffectPreferences.KEY_SOLID_TRANSPARENCY -> {
				isNavGlass = SurfaceStyleConfig.fromPreferences(context).navBar.isGlass
				if (!isNavGlass) {
					backdropImageState.value = null
				} else {
					captureBackdropIfNeeded(force = true)
				}
			}
		}
	}
	private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
		captureBackdropIfNeeded(force = false)
		true
	}
	private var continueClickListener: (() -> Unit)? = null
	private var continueLongClickListener: (() -> Unit)? = null
	private var itemLongClickListener: ((Int) -> Unit)? = null
	private val sourceItems = mutableListOf<NavItem>()
	private val hiddenIds = mutableSetOf<Int>()
	private val badgeCounts = mutableMapOf<Int, Int>()
	private var useLegacyNavigation = false
	private val privateFavouritesHost = context.findActivity()?.intent?.getIntExtra(
		EXTRA_FAVOURITE_SPACE,
		FavouriteSpace.NORMAL.dbValue,
	) == FavouriteSpace.PRIVATE.dbValue

	private val tabDrag = NavigationTabDrag(
		host = this,
		vertical = false,
		visibleSlots = {
			val items = composeItemsState.value
			items.mapNotNull { item -> tabBounds[item.id]?.takeUnless { it.isEmpty }?.let { item.id to it } }
				.takeIf { it.size == items.size }.orEmpty()
		},
		selectedId = { selectedItemId },
		accent = {
			if (navColorsState.value.selectedContainer == Color.BLACK) Color.WHITE
			else context.getThemeColor(androidx.appcompat.R.attr.colorPrimary)
		},
		onIndicatorChanged = { movingIndicator.value = it },
		onVisualFrameChanged = { motionFrame.intValue++ },
		surfaceColor = { navColorsState.value.container },
	)

	private val composeView: ComposeView = ComposeView(context).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent {
			// MiyorareTheme bakes in both the gflex variable font typography and the
			// activity's color scheme — gives both nav styles the same active theme colours.
			org.koitharu.kotatsu.settings.compose.MiyorareTheme {
				val activeHazeState by sharedHazeStateFlow.collectAsState()
				CompositionLocalProvider(LocalHazeState provides activeHazeState) {
					val items by composeItemsState.collectAsState()
					val selectedId by selectedIdState.collectAsState()
					val previewId by previewIdState.collectAsState()
					val indicatorMoving by movingIndicator.collectAsState()
					val labeled by labeledState.collectAsState()
					val navColors by navColorsState.collectAsState()
					val showContinue by continueVisibleState.collectAsState()
					val continueOnLeft by continueOnLeftState.collectAsState()
					val useLegacy by legacyNavigationState.collectAsState()
					val solidBackground by solidBackgroundState.collectAsState()
					val backdropImage = backdropImageState.value
					val backdropFrame = backdropFrameState.intValue
					// Normal navigation keeps the approved Favourites glass/geometry on every destination.
					// selectedId still moves the active indicator; only the container style remains stable.
					val emphasizeFavourites = !privateFavouritesHost
					// Draw the enhanced material behind icons in the existing Surface, not as an opaque overlay.
					val motionDecoration = Modifier.onGloballyPositioned { coordinates ->
						val position = coordinates.positionInWindow()
						tabDrag.setMotionViewport(Rect(position.x, position.y,
							position.x + coordinates.size.width, position.y + coordinates.size.height))
					}.drawBehind {
						motionFrame.intValue // invalidate just drawing, not layout/composition
						drawIntoCanvas { tabDrag.drawInMotionViewport(it.nativeCanvas) }
					}
					Box(
						modifier = Modifier
							.fillMaxWidth()
							.padding(
								horizontal = if (emphasizeFavourites) {
									MiyorareFavouritesVisualSpec.BOTTOM_NAV_HORIZONTAL_MARGIN_DP.dp
								} else {
									12.dp
								},
								vertical = if (emphasizeFavourites) {
									MiyorareFavouritesVisualSpec.BOTTOM_NAV_VERTICAL_MARGIN_DP.dp
								} else {
									8.dp
								},
							),
						contentAlignment = Alignment.Center,
					) {
						if (useLegacy) {
							LegacyGlowNavBar(
								items = items,
								selectedId = selectedId,
								showLabels = labeled,
								colors = navColors,
								onItemSelected = ::selectFromUser,
								onItemReselected = { id ->
									menu.findItem(id)?.let { reselectedListener?.invoke(it) }
								},
								onItemLongClick = ::dispatchItemLongClick,
								modifier = Modifier.fillMaxWidth(),
								emphasizeFavourites = emphasizeFavourites,
								solidBackground = solidBackground,
								previewId = previewId,
								indicatorMoving = indicatorMoving,
								motionDecoration = motionDecoration,
								onTabBounds = { id, bounds -> if (useLegacyNavigation) tabBounds[id] = bounds },
							)
						} else {
							FloatingNavBar(
								items = items,
								selectedId = selectedId,
								showLabels = labeled,
								colors = navColors,
								onItemSelected = ::selectFromUser,
								onItemReselected = { id ->
									menu.findItem(id)?.let { reselectedListener?.invoke(it) }
								},
								onItemLongClick = ::dispatchItemLongClick,
								modifier = Modifier.wrapContentWidth(),
								showContinue = showContinue,
								continueOnLeft = continueOnLeft,
								emphasizeFavourites = emphasizeFavourites,
								solidBackground = solidBackground,
								onContinueClick = { continueClickListener?.invoke() },
								onContinueLongClick = { continueLongClickListener?.invoke() },
								previewId = previewId,
								indicatorMoving = indicatorMoving,
								motionDecoration = motionDecoration,
								backdropBitmap = backdropImage,
								backdropFrame = backdropFrame,
								onPillBounds = { bounds ->
									if (!bounds.isEmpty && bounds != pillWindowBounds) {
										pillWindowBounds = bounds
										if (isNavGlass) {
											captureBackdropIfNeeded(force = true)
										}
									}
								},
								onTabBounds = { id, bounds -> if (!useLegacyNavigation) tabBounds[id] = bounds },
							)
						}
					}
				}
			}
		}
	}

	private var reselectedListener: ((android.view.MenuItem) -> Unit)? = null

	init {
		// The parent NavigationBarView paints a solid surface — clear it so Compose can render the
		// floating face in both modes without a second opaque layer underneath it.
		background = null
		elevation = 0f
		// Hide everything the parent NavigationBarView added (the native menu view) BEFORE
		// our composeView gets added — we identify it by exclusion because the concrete class is
		// restricted to the Material library group.
		hideNativeChildren()
		addView(
			composeView,
			ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			),
		)
	}

	override val maxItemCountOverride: Int
		get() = MAX_RENDERED_ITEMS

	internal var isUserSelection = false
		private set

	internal fun selectFromUser(@IdRes itemId: Int) {
		val before = selectedItemId
		isUserSelection = true
		try {
			selectedItemId = itemId
		} finally {
			isUserSelection = false
		}
		if (before != selectedItemId) tabDrag.animateSelection(before, selectedItemId)
	}

	internal fun setNavigationMotion(motion: NavigationMotion) = tabDrag.setMotion(motion)
	internal val isRefractionActive: Boolean get() = tabDrag.isRefractionActive

	override fun setSelectedItemId(@IdRes itemId: Int) {
		cancelTabDrag()
		super.setSelectedItemId(itemId)
		selectedIdState.value = selectedItemId
	}

	override fun setOnItemReselectedListener(listener: OnItemReselectedListener?) {
		super.setOnItemReselectedListener(listener)
		reselectedListener = listener?.let { l -> { item -> l.onNavigationItemReselected(item) } }
	}

	/**
	 * Maximum number of items the floating bar will render. Four slots remain configurable and the
	 * fifth slot is reserved for Reader Journey.
	 */
	val maxRenderedItems: Int = MAX_RENDERED_ITEMS

	/**
	 * Set the list of nav items currently configured in settings. The bar renders up to
	 * [maxRenderedItems] of them, skipping any temporarily hidden via [setComposeItemVisibility].
	 */
	fun setComposeItems(items: List<NavItem>) {
		sourceItems.clear()
		sourceItems.addAll(items)
		rebuildComposeItems()
	}

	fun setComposeLabeled(value: Boolean) {
		if (labeledState.value != value) cancelTabDrag()
		labeledState.value = value
	}

	/** Toggle the standalone circular "continue reading" button rendered next to the Classic bar. */
	fun setContinueVisible(value: Boolean) {
		if (continueVisibleState.value != value) cancelTabDrag()
		continueVisibleState.value = value
	}

	/** Relocates only the standalone Continue Reading control, without changing menu item order. */
	fun setContinueButtonOnLeft(value: Boolean) {
		if (continueOnLeftState.value != value) cancelTabDrag()
		continueOnLeftState.value = value
	}

	fun setOnContinueClickListener(listener: (() -> Unit)?) {
		continueClickListener = listener
	}

	fun setOnContinueLongClickListener(listener: (() -> Unit)?) {
		continueLongClickListener = listener
	}

	/** Long-press hook for individual nav items. Normal taps still flow through NavigationBarView. */
	fun setOnItemLongClickListener(listener: ((Int) -> Unit)?) {
		itemLongClickListener = listener
	}

	/** Presentation only; Private hosts retain their existing visual contract. */
	internal var solidBackground: Boolean
		get() = solidBackgroundState.value
		set(value) { solidBackgroundState.value = value && !privateFavouritesHost }

	fun setUseLegacyNavigation(value: Boolean) {
		if (useLegacyNavigation == value) return
		cancelTabDrag()
		tabBounds.clear()
		tabDrag.setMotionViewport(null)
		useLegacyNavigation = value
		legacyNavigationState.value = value
		updateNavigationMode()
	}

	fun setComposeBadge(@IdRes itemId: Int, count: Int) {
		if (count == 0) badgeCounts.remove(itemId) else badgeCounts[itemId] = count
		rebuildComposeItems()
	}

	fun setComposeItemVisibility(@IdRes itemId: Int, isVisible: Boolean) {
		if (isVisible) hiddenIds.remove(itemId) else hiddenIds.add(itemId)
		rebuildComposeItems()
	}

	internal fun setTabDragListeners(
		preview: (Int?) -> Boolean,
		commit: (Int) -> Unit,
		slideFrame: ((TabSlideFrame) -> Unit)? = null,
	) {
		tabDrag.preview = { id ->
			val accepted = preview(id)
			previewIdState.value = id.takeIf { accepted }
			accepted
		}
		tabDrag.commit = commit
		tabDrag.slideFrame = slideFrame
	}

	internal fun cancelTabDrag() = tabDrag.cancel()

	fun setHazeState(hazeState: HazeState) {
		sharedHazeStateFlow.value = hazeState
	}

	private var backdropBackgroundView: View? = null
	private val bgLocation = IntArray(2)

	fun setBackdropBackgroundView(view: View?) {
		backdropBackgroundView = view
		if (isAttachedToWindow && isNavGlass) {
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
		if (isAttachedToWindow && isNavGlass) {
			post { captureBackdropIfNeeded(force = true) }
		}
	}

	private fun captureBackdropIfNeeded(force: Boolean) {
		if (isCapturingBackdrop || !isNavGlass || solidBackgroundState.value || !isShown) return
		val source = backdropSourceView ?: return
		if (source.width <= 0 || source.height <= 0 || width <= 0 || height <= 0) return
		val now = android.os.SystemClock.uptimeMillis()
		if (!force && now - lastCaptureTimeMs < 8L) return
		lastCaptureTimeMs = now
		isCapturingBackdrop = true
		try {
			val usePill = !pillWindowBounds.isEmpty
			val capW = if (usePill) pillWindowBounds.width else width.toFloat()
			val capH = if (usePill) pillWindowBounds.height else height.toFloat()
			val scale = 0.22f
			val targetW = (capW * scale).toInt().coerceAtLeast(16)
			val targetH = (capH * scale).toInt().coerceAtLeast(16)
			val bmp = backdropBitmap?.takeIf { it.width == targetW && it.height == targetH && !it.isRecycled }
				?: Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also {
					backdropBitmap = it
				}
			val targetLeft: Float
			val targetTop: Float
			if (usePill) {
				targetLeft = pillWindowBounds.left
				targetTop = pillWindowBounds.top
			} else {
				getLocationInWindow(barLocation)
				targetLeft = barLocation[0].toFloat()
				targetTop = barLocation[1].toFloat()
			}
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

			// 2) Draw scrolling fragment content (manga covers/grids).
			source.getLocationInWindow(sourceLocation)
			canvas.translate(sourceLocation[0].toFloat() - targetLeft, sourceLocation[1].toFloat() - targetTop)
			source.draw(canvas)

			// Refresh the ImageBitmap wrapper reference so Compose and hazeSource invalidate immediately.
			backdropImageState.value = bmp.asImageBitmap()
			backdropFrameState.intValue++
		} catch (_: Throwable) {
			// Guard against transient hardware canvas draw exceptions during transitions.
		} finally {
			isCapturingBackdrop = false
		}
	}

	override fun onAttachedToWindow() {
		super.onAttachedToWindow()
		prefs.registerOnSharedPreferenceChangeListener(prefListener)
		isNavGlass = SurfaceStyleConfig.fromPreferences(context).navBar.isGlass
		backdropSourceView?.viewTreeObserver?.takeIf { it.isAlive }?.addOnPreDrawListener(preDrawListener)
		captureBackdropIfNeeded(force = true)
	}

	override fun onDetachedFromWindow() {
		prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
		backdropSourceView?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDrawListener)
		tabDrag.reset()
		super.onDetachedFromWindow()
	}

	override fun dispatchTouchEvent(event: MotionEvent): Boolean =
		tabDrag.dispatch(event) { super.dispatchTouchEvent(it) }

	override fun dispatchDraw(canvas: Canvas) {
		super.dispatchDraw(canvas)
		tabDrag.draw(canvas)
	}

	private fun dispatchItemLongClick(@IdRes itemId: Int) {
		itemLongClickListener?.let {
			it(itemId)
			return
		}
		if (itemId == R.id.nav_favorites) {
			context.startActivity(
				Intent(context, ProtectActivity::class.java)
					.putExtra(ProtectActivity.EXTRA_PRIVATE_FAVOURITES, true),
			)
		}
	}

	private fun rebuildComposeItems() {
		val out = ArrayList<FloatingNavBarItem>(sourceItems.size.coerceAtMost(maxRenderedItems))
		for (item in sourceItems) {
			if (item.id in hiddenIds) continue
			out += FloatingNavBarItem(
				id = item.id,
				titleRes = item.navTitle,
				icon = item.icon,
				badgeCount = badgeCounts[item.id] ?: 0,
			)
			if (out.size >= maxRenderedItems) break
		}
		if (composeItemsState.value.map { it.id } != out.map { it.id }) cancelTabDrag()
		composeItemsState.value = out
		selectedIdState.value = selectedItemId
	}

	private fun hideNativeChildren() {
		for (i in 0 until childCount) {
			val child = getChildAt(i)
			if (child !== composeView) {
				child.visibility = View.GONE
				child.translationY = 0f
			}
		}
	}

	private fun updateNavigationMode() {
		navColorsState.value = readNavColors()
		composeView.visibility = View.VISIBLE
		hideNativeChildren()
		background = null
		elevation = 0f
	}

	private fun readNavColors(): FloatingNavBarColors {
		val customAccentIdentity = context.miyorareViewPaletteFromPreferences()?.customAccentIdentity
		if (customAccentIdentity == Color.BLACK) {
			return FloatingNavBarColors(
				container = Color.BLACK,
				selectedContainer = Color.BLACK,
				selectedContent = Color.WHITE,
				unselectedContent = Color.WHITE,
			)
		}

		val unselectedState = intArrayOf(android.R.attr.state_enabled, -android.R.attr.state_checked)
		val fallbackContainer = context.getThemeColor(materialR.attr.colorSurfaceContainer)
		val fallbackUnselectedContent = context.getThemeColor(materialR.attr.colorOnSurfaceVariant)
		// The theme's own active indicator (colorSecondaryContainer) is nearly the same tone as the
		// bar itself, so the selected item barely reads as selected. The primary container pair is
		// the strongest on-theme option and carries its own guaranteed-contrast content colour.
		return FloatingNavBarColors(
			container = backgroundTintList?.defaultColor ?: fallbackContainer,
			selectedContainer = context.getThemeColor(materialR.attr.colorPrimaryContainer),
			selectedContent = context.getThemeColor(materialR.attr.colorOnPrimaryContainer),
			unselectedContent = itemIconTintList?.getColorForState(unselectedState, fallbackUnselectedContent)
				?: itemTextColor?.getColorForState(unselectedState, fallbackUnselectedContent)
				?: fallbackUnselectedContent,
		)
	}

	companion object {
		const val MAX_RENDERED_ITEMS = 5
	}
}
