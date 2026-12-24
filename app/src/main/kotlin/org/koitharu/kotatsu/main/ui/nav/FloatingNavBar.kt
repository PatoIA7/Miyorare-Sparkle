package org.koitharu.kotatsu.main.ui.nav

import android.content.res.ColorStateList
import android.graphics.PorterDuff
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import androidx.preference.PreferenceManager
import dev.chrisbanes.haze.hazeSource
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.MiyorareAppearance
import org.koitharu.kotatsu.core.prefs.MiyorareDesignStyle
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.MiyorareFavouritesVisualSpec
import org.koitharu.kotatsu.core.ui.MiyorareVisualTokens
import org.koitharu.kotatsu.core.ui.activeGlassContentColor
import org.koitharu.kotatsu.core.ui.activeGlassFillColor
import org.koitharu.kotatsu.core.ui.activeGlassRimBrush
import org.koitharu.kotatsu.core.ui.liquidGlassRimBrush
import org.koitharu.kotatsu.core.ui.miyorareViewPaletteFromPreferences
import org.koitharu.kotatsu.core.ui.normalFavouritesLuminousAccent
import org.koitharu.kotatsu.core.ui.smokedGlassBaseColor
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import org.koitharu.kotatsu.core.util.ext.HapticEffect
import org.koitharu.kotatsu.core.util.ext.getEnumValue
import org.koitharu.kotatsu.core.util.ext.rememberHapticEffect

data class FloatingNavBarItem(
	@IdRes val id: Int,
	val titleRes: Int,
	@DrawableRes val icon: Int,
	val badgeCount: Int = 0,
)

data class FloatingNavBarColors(
	val container: Int,
	val selectedContainer: Int,
	val selectedContent: Int,
	val unselectedContent: Int,
)

private val FloatSpec_Float = spring<Float>(dampingRatio = 0.9f, stiffness = 380f)
private val FloatSpec_Size = spring<IntSize>(dampingRatio = 0.9f, stiffness = 380f)

private const val LIGHT_NAV_BASE_ACCENT_MIX = 0.055f
private const val LIGHT_NAV_GLASS_ACCENT_MIX = 0.08f
private const val LIGHT_NAV_SELECTED_ACCENT_MIX = 0.16f
private const val LIGHT_NAV_INACTIVE_CONTENT_ALPHA = 0.82f
private const val LIGHT_NAV_BORDER_ALPHA = 0.56f
private const val LIGHT_NAV_OUTER_GLOW_ALPHA = 0.07f
private const val LIGHT_NAV_MID_GLOW_ALPHA = 0.11f
private const val LIGHT_NAV_NEAR_GLOW_ALPHA = 0.18f

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingNavBar(
	items: List<FloatingNavBarItem>,
	selectedId: Int,
	showLabels: Boolean,
	colors: FloatingNavBarColors,
	onItemSelected: (Int) -> Unit,
	onItemReselected: (Int) -> Unit,
	modifier: Modifier = Modifier,
	onItemLongClick: (Int) -> Unit = {},
	showContinue: Boolean = false,
	continueOnLeft: Boolean = false,
	emphasizeFavourites: Boolean = false,
	onContinueClick: () -> Unit = {},
	onContinueLongClick: () -> Unit = {},
	previewId: Int? = null,
	indicatorMoving: Boolean = false,
	onTabBounds: (Int, Rect) -> Unit = { _, _ -> },
	motionDecoration: Modifier = Modifier,
	solidBackground: Boolean = false,
	backdropBitmap: ImageBitmap? = null,
	backdropFrame: Int = 0,
	onPillBounds: (Rect) -> Unit = {},
) {
	if (items.isEmpty()) return
	val context = LocalContext.current
	val cs = MaterialTheme.colorScheme
	val lightMode = cs.background.luminance() >= 0.5f
	val isMiyorareModern = remember(context) {
		PreferenceManager.getDefaultSharedPreferences(context).getEnumValue(
			MiyorareAppearance.KEY_DESIGN_STYLE,
			MiyorareDesignStyle.MODERN,
		) == MiyorareDesignStyle.MODERN
	}
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val navProfile = surfaceConfig.navBar
	val effectiveColors = if (isMiyorareModern) {
		val neutralContainer = if (lightMode) Color(0xFFF2F2F2).toArgb() else Color(0xFF141418).toArgb()
		val neutralUnselected = if (lightMode) Color(0xFF6B6B6B).toArgb() else Color(0xFFB0B0B8).toArgb()
		val pillColor = activeGlassFillColor(cs.primary, darkTheme = !lightMode, isLiquidGlass = navProfile.isLiquidGlass)
		val selectedFgColor = activeGlassContentColor(cs.primary, darkTheme = !lightMode, isLiquidGlass = navProfile.isLiquidGlass)
		FloatingNavBarColors(
			container = neutralContainer,
			selectedContainer = pillColor.toArgb(),
			selectedContent = selectedFgColor.toArgb(),
			unselectedContent = neutralUnselected,
		)
	} else {
		val neutralContainer = if (lightMode) colors.container else Color(0xFF141418).toArgb()
		val neutralUnselected = if (lightMode) colors.unselectedContent else Color(0xFFB0B0B8).toArgb()
		val pillColor = if (lightMode) Color(colors.selectedContainer) else activeGlassFillColor(cs.primary, darkTheme = true, isLiquidGlass = navProfile.isLiquidGlass)
		val selectedFgColor = if (lightMode) Color(colors.selectedContent) else activeGlassContentColor(cs.primary, darkTheme = true, isLiquidGlass = navProfile.isLiquidGlass)
		FloatingNavBarColors(
			container = neutralContainer,
			selectedContainer = pillColor.toArgb(),
			selectedContent = selectedFgColor.toArgb(),
			unselectedContent = neutralUnselected,
		)
	}
	val barShape = if (isMiyorareModern) {
		RoundedCornerShape(
			if (emphasizeFavourites) MiyorareFavouritesVisualSpec.BOTTOM_NAV_RADIUS_DP.dp
			else MiyorareVisualTokens.RADIUS_SURFACE_DP.dp,
		)
	} else {
		RoundedCornerShape(50)
	}
	val hazeState = LocalHazeState.current
	val applyBarStyle = !solidBackground
	val isGlass = applyBarStyle && navProfile.isLiquidGlass
	val useLiveHaze = isGlass && hazeState != null && backdropBitmap != null
	val barBaseColor = Color(effectiveColors.container)
	val barOutline: BorderStroke? = if (isGlass) {
		BorderStroke(1.dp, liquidGlassRimBrush(darkTheme = !lightMode, accent = cs.primary))
	} else {
		null
	}
	val barContainerColor = if (applyBarStyle) {
		if (navProfile.isLiquidGlass) {
			val tintAlpha = navProfile.glassTintAlpha(darkTheme = !lightMode)
			val smokedBase = smokedGlassBaseColor(
				baseColor = barBaseColor,
				accent = cs.primary,
				darkTheme = !lightMode,
			)
			smokedBase.copy(alpha = if (useLiveHaze) tintAlpha * 0.45f else tintAlpha)
		} else {
			barBaseColor.copy(alpha = navProfile.solidAlpha(minSolidAlpha = 0.55f))
		}
	} else {
		barBaseColor
	}
	val normalFavouritesGlassBrush: Brush? = null
	val haptic = rememberHapticEffect()
	val continueAction: @Composable () -> Unit = {
		AnimatedVisibility(
			visible = showContinue,
			enter = fadeIn(animationSpec = FloatSpec_Float) +
				expandHorizontally(animationSpec = FloatSpec_Size, expandFrom = Alignment.Start),
			exit = fadeOut(animationSpec = FloatSpec_Float) +
				shrinkHorizontally(animationSpec = FloatSpec_Size, shrinkTowards = Alignment.Start),
		) {
			FloatingContinueButton(
				colors = effectiveColors,
				isMiyorareModern = isMiyorareModern,
				onClick = {
					haptic(HapticEffect.CONFIRM)
					onContinueClick()
				},
				onLongClick = {
					haptic(HapticEffect.LONG_PRESS)
					onContinueLongClick()
				},
			)
		}
	}

	val barSurfaceModifier = if (useLiveHaze) {
		Modifier
			.wrapContentWidth()
			.clip(barShape)
			.surfaceStyleFinish(
				config = surfaceConfig,
				baseColor = barBaseColor,
				shape = barShape,
				darkTheme = !lightMode,
				accent = cs.primary,
				isFloatingNavBar = true,
				minSolidAlpha = 0.55f,
				hazeState = hazeState,
			)
	} else {
		Modifier.wrapContentWidth()
	}

	Row(
		modifier = modifier.wrapContentWidth(),
		horizontalArrangement = Arrangement.spacedBy(if (isMiyorareModern) 6.dp else 8.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		if (continueOnLeft) continueAction()
		Box(
			modifier = Modifier
				.wrapContentWidth()
				.clip(barShape)
				.onGloballyPositioned { onPillBounds(it.boundsInWindow()) },
		) {
			if (useLiveHaze && backdropBitmap != null) {
				// Observe backdropFrame so Compose recomposes/redraws the captured live backdrop strip.
				@Suppress("UNUSED_EXPRESSION")
				backdropFrame
				Image(
					bitmap = backdropBitmap,
					contentDescription = null,
					contentScale = ContentScale.Crop,
					modifier = Modifier
						.matchParentSize()
						.hazeSource(state = hazeState),
				)
			}
			NavigationMotionSurface(
				modifier = barSurfaceModifier,
				shape = barShape,
				color = if (useLiveHaze) Color.Transparent else barContainerColor,
				contentColor = cs.onSurface,
				border = if (useLiveHaze) null else barOutline,
				glass = normalFavouritesGlassBrush,
			) {
			Row(
				modifier = Modifier
					.heightIn(
						min = if (isMiyorareModern && emphasizeFavourites) {
							MiyorareFavouritesVisualSpec.BOTTOM_NAV_HEIGHT_DP.dp
						} else if (isMiyorareModern) {
							60.dp
						} else {
							64.dp
						},
					)
					.then(motionDecoration)
					.clip(barShape)
					.padding(
						horizontal = if (isMiyorareModern) 6.dp else 8.dp,
						vertical = if (isMiyorareModern) 6.dp else 8.dp,
					)
					.animateContentSize(animationSpec = FloatSpec_Size),
				horizontalArrangement = Arrangement.spacedBy(if (isMiyorareModern) 2.dp else 4.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				items.forEach { item ->
					FloatingNavItem(
						item = item,
						selected = item.id == (previewId ?: selectedId),
						showSelectionChrome = !indicatorMoving,
						layoutSelected = item.id == selectedId,
						hideLabel = previewId != null && previewId != selectedId,
						modifier = Modifier.onGloballyPositioned { onTabBounds(item.id, it.boundsInWindow()) },
						showLabel = showLabels,
						colors = effectiveColors,
						isMiyorareModern = isMiyorareModern,
						emphasizeFavourites = emphasizeFavourites,
						onClick = {
							if (item.id == selectedId) onItemReselected(item.id) else onItemSelected(item.id)
						},
						onLongClick = {
							haptic(HapticEffect.LONG_PRESS)
							onItemLongClick(item.id)
						},
					)
				}
				}
			}
		}
		if (!continueOnLeft) continueAction()
	}
}

/** Keep the static shaped Surface separate from the motion/content layer.
 * The latter draws a single continuous material before the clipped icon content.
 * A match-parent background does not participate in sizing or move tab hit targets.
 */
@Composable
internal fun NavigationMotionSurface(
	modifier: Modifier,
	shape: Shape,
	color: Color,
	contentColor: Color,
	border: BorderStroke?,
	glass: Brush?,
	content: @Composable () -> Unit,
) {
	Box(modifier = modifier, propagateMinConstraints = true) {
		Surface(
			modifier = Modifier.matchParentSize(),
			shape = shape,
			color = color,
			contentColor = contentColor,
			tonalElevation = 0.dp,
			shadowElevation = 0.dp,
			border = border,
		) {
			if (glass != null) Box(Modifier.fillMaxSize().background(glass, shape))
		}
		CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
	}
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun FloatingContinueButton(
	colors: FloatingNavBarColors,
	isMiyorareModern: Boolean,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
) {
	val container = Color(colors.selectedContainer)
	val content = Color(colors.selectedContent)
	val label = stringResource(R.string.continue_reading)
	val tooltipState = rememberTooltipState()
	TooltipBox(
		positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
		tooltip = { PlainTooltip { Text(label) } },
		state = tooltipState,
	) {
		Surface(
			shape = RoundedCornerShape(if (isMiyorareModern) MiyorareVisualTokens.RADIUS_CONTROL_DP.dp else 16.dp),
			color = container,
			contentColor = content,
			tonalElevation = 0.dp,
			shadowElevation = 0.dp,
			modifier = Modifier
				.size(if (isMiyorareModern) 54.dp else 56.dp)
				.semantics { contentDescription = label },
		) {
			Box(
				contentAlignment = Alignment.Center,
				modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
			) {
				Icon(
					painter = painterResource(R.drawable.ic_read),
					contentDescription = null,
					tint = content,
					modifier = Modifier.size(24.dp),
				)
			}
		}
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FloatingNavItem(
	item: FloatingNavBarItem,
	selected: Boolean,
	showSelectionChrome: Boolean,
	layoutSelected: Boolean,
	hideLabel: Boolean,
	showLabel: Boolean,
	colors: FloatingNavBarColors,
	isMiyorareModern: Boolean,
	emphasizeFavourites: Boolean,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val container = if (selected && showSelectionChrome) Color(colors.selectedContainer) else Color.Transparent
	val content = if (selected) Color(colors.selectedContent) else Color(colors.unselectedContent)
	val title = stringResource(item.titleRes)
	val itemShape = if (isMiyorareModern) {
		RoundedCornerShape(
			if (emphasizeFavourites) MiyorareFavouritesVisualSpec.BOTTOM_NAV_ITEM_RADIUS_DP.dp
			else MiyorareVisualTokens.RADIUS_CONTROL_DP.dp,
		)
	} else {
		CircleShape
	}
	val selectedChrome = if (selected && showSelectionChrome && colors.selectedContainer != 0) {
		val navConfig = LocalSurfaceStyleConfig.current
		if (navConfig.navBar.isLiquidGlass) {
			Modifier
				.background(container, itemShape)
				.border(
					width = 0.75.dp,
					brush = activeGlassRimBrush(darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f),
					shape = itemShape,
				)
		} else {
			Modifier.background(container, itemShape)
		}
	} else {
		Modifier
	}
	val selectedBrush: Brush? = null

	Box(
		modifier = modifier
			.height(
				if (isMiyorareModern && emphasizeFavourites) {
					MiyorareFavouritesVisualSpec.BOTTOM_NAV_SELECTED_HEIGHT_DP.dp
				} else if (isMiyorareModern) {
					44.dp
				} else {
					48.dp
				},
			)
			.then(selectedChrome)
			.combinedClickable(onClick = onClick, onLongClick = onLongClick)
			.semantics {
				this.selected = selected
				role = Role.Tab
				contentDescription = title
			},
		contentAlignment = Alignment.Center,
	) {
		Row(
			modifier = Modifier.padding(horizontal = if (isMiyorareModern) 12.dp else 14.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.Center,
		) {
			BadgedBox(
				badge = {
					if (item.badgeCount > 0) Badge { Text(if (item.badgeCount > 99) "99+" else item.badgeCount.toString()) }
					else if (item.badgeCount < 0) Badge()
				},
			) {
				NavIcon(
					resId = item.icon,
					selected = selected,
					tint = content,
					modifier = Modifier.size(
						when {
							isMiyorareModern && emphasizeFavourites && layoutSelected ->
								MiyorareFavouritesVisualSpec.BOTTOM_NAV_SELECTED_ICON_DP.dp
							isMiyorareModern && emphasizeFavourites ->
								MiyorareFavouritesVisualSpec.BOTTOM_NAV_ICON_DP.dp
							isMiyorareModern -> 22.dp
							else -> 24.dp
						},
					),
				)
			}
			AnimatedVisibility(
				// Keep the committed label's space until UP so the hit regions and
				// the icons agree throughout the gesture.
				visible = layoutSelected && showLabel,
				enter = expandHorizontally(animationSpec = FloatSpec_Size, expandFrom = Alignment.Start) +
					fadeIn(animationSpec = FloatSpec_Float),
				exit = shrinkHorizontally(animationSpec = FloatSpec_Size, shrinkTowards = Alignment.Start) +
					fadeOut(animationSpec = FloatSpec_Float),
			) {
				Text(
					text = title,
					color = content,
					fontSize = when {
						isMiyorareModern && emphasizeFavourites ->
							MiyorareFavouritesVisualSpec.BOTTOM_NAV_LABEL_TEXT_SP.sp
						isMiyorareModern -> 13.sp
						else -> 14.sp
					},
					lineHeight = when {
						isMiyorareModern && emphasizeFavourites ->
							MiyorareFavouritesVisualSpec.BOTTOM_NAV_LABEL_LINE_HEIGHT_SP.sp
						isMiyorareModern -> 18.sp
						else -> 20.sp
					},
					maxLines = 1,
					modifier = Modifier
						.alpha(if (hideLabel) 0f else 1f)
						.padding(start = if (isMiyorareModern) 6.dp else 8.dp),
				)
			}
		}
	}
}

private val SELECTOR_STATE_CHECKED = intArrayOf(android.R.attr.state_checked)
private val SELECTOR_STATE_UNCHECKED = intArrayOf(-android.R.attr.state_checked)

@Composable
private fun NavIcon(
	@DrawableRes resId: Int,
	selected: Boolean,
	tint: Color,
	modifier: Modifier = Modifier,
) {
	AndroidView(
		modifier = modifier,
		factory = { ctx ->
			ImageView(ctx).apply {
				scaleType = ImageView.ScaleType.FIT_CENTER
				setImageResource(resId)
				setImageState(IntArray(0), false)
				jumpDrawablesToCurrentState()
			}
		},
		update = { iv ->
			val targetResId = when {
				resId == R.drawable.ic_explore_selector && selected -> R.drawable.ic_explore_checked
				resId == R.drawable.ic_explore_selector -> R.drawable.ic_explore_normal
				else -> resId
			}
			val resourceChanged = iv.tag != targetResId
			if (resourceChanged) {
				iv.setImageResource(targetResId)
				iv.tag = targetResId
			}
			val targetState = if (selected) SELECTOR_STATE_CHECKED else SELECTOR_STATE_UNCHECKED
			if (resourceChanged || iv.isSelected != selected) {
				iv.isSelected = selected
				iv.isActivated = selected
				iv.setImageState(targetState, false)
			}
			val tintColor = tint.toArgb()
			iv.imageTintList = ColorStateList.valueOf(tintColor)
			iv.drawable?.mutate()?.setTint(tintColor)
			iv.setColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
		},
	)
}
