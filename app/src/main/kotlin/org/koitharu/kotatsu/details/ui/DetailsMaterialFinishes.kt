package org.koitharu.kotatsu.details.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.core.prefs.MangaDetailsVisualStyle
import org.koitharu.kotatsu.core.prefs.VisualEffectLevel
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import kotlin.math.min

/** Static artwork around the content. All paths and shaders are cached at their actual draw size. */
internal fun Modifier.refinedMaterialDecoration(m: MangaDetailsMaterial, role: DetailsMaterialRole): Modifier = drawWithCache {
	val w = size.width.coerceAtLeast(1f)
	val h = size.height.coerceAtLeast(1f)
	val hero = role == DetailsMaterialRole.HERO
	val panel = role == DetailsMaterialRole.PANEL || role == DetailsMaterialRole.COVER
	val row = role == DetailsMaterialRole.CHAPTER
	val strength = when (m.effectLevel) {
		VisualEffectLevel.LIGHT -> 0.52f
		VisualEffectLevel.BALANCED -> 0.80f
		VisualEffectLevel.FULL -> 1f
	}
	val line = min(1.dp.toPx(), min(w, h) / 8f)
	val unit = min(if (hero) 36.dp.toPx() else 13.dp.toPx(), min(w, h) / 4f)
	val clear = Color.Transparent
	fun edge(alpha: Float) = m.edge.copy(alpha = alpha * strength)
	fun tint(alpha: Float) = m.decoration.copy(alpha = alpha * strength)
	fun point(x: Float, y: Float) = Offset(x * w, y * h)

	// Only a single cached shader or a short rule on repeated rows. Preserve their state and icon contrast.
	if (row) {
		val gloss = when (m.style) {
			MangaDetailsVisualStyle.AURORA -> Brush.linearGradient(0f to edge(0.36f), 0.18f to clear,
				0.79f to clear, 1f to tint(0.31f), end = Offset(w, h))
			MangaDetailsVisualStyle.OBSIDIAN -> Brush.verticalGradient(
				0f to Color.White.copy(alpha = strength * if (m.dark) 0.10f else 0.78f),
				0.26f to clear, 0.69f to clear,
				1f to Color.Black.copy(alpha = strength * if (m.dark) 0.24f else 0.11f))
			else -> null
		}
		onDrawBehind {
			if (gloss != null) drawRect(gloss)
			else when (m.style) {
				MangaDetailsVisualStyle.ROYAL -> drawLine(edge(0.71f), Offset(unit, line * 2), Offset(w - unit, line * 2), line * 0.66f)
				MangaDetailsVisualStyle.MANGA_INK -> drawLine(edge(0.82f), Offset(unit, h - line * 2), Offset(w - unit, h - line), line)
				else -> Unit
			}
		}
	} else when (m.style) {
		MangaDetailsVisualStyle.AURORA -> {
			// Concentrate spectral light along the rim; the center stays quiet for text.
			val radius = min(w, h) * if (hero) 1.45f else 0.92f
			val ice = Brush.radialGradient(listOf(edge(0.47f), edge(0.15f), clear),
				point(0.03f, if (hero) 0.12f else 0.04f), radius)
			val pearl = Brush.radialGradient(listOf(tint(0.48f), tint(0.11f), clear),
				point(0.98f, if (hero) 0.24f else 0.97f), radius * 0.94f)
			val lens = Path().apply {
				moveTo(w, h * 0.40f)
				cubicTo(w * 0.96f, h * 0.87f, w * 0.83f, h * 0.93f, w * 0.66f, h)
				lineTo(w, h)
				close()
			}
			val refraction = Brush.radialGradient(
				0f to tint(0.48f), 0.32f to edge(0.38f), 0.72f to edge(0.08f), 1f to clear,
				center = point(1f, 1f), radius = min(w, h) * 0.84f)
			val fringe = Brush.linearGradient(0f to edge(0.73f), 0.38f to clear,
				0.72f to Color(0xFFFFC4D6).copy(alpha = 0.24f * strength),
				1f to tint(0.76f), end = Offset(w, h))
			onDrawBehind {
				drawRect(ice)
				drawRect(pearl)
				if (panel) drawPath(lens, refraction)
				if (!hero) drawLine(fringe, Offset(unit, h - line), Offset(w - unit, h - line), line * 1.5f)
			}
		}
		MangaDetailsVisualStyle.OBSIDIAN -> {
			// A broad diffuse light and soft edge shadow rather than a shiny inset stroke.
			val sculptedDark = m.dark && (hero || panel)
			val topLight = Color.White.copy(alpha = strength * if (sculptedDark) 0.19f else if (m.dark) 0.13f else 0.82f)
			val shade = Color.Black.copy(alpha = strength * if (sculptedDark) 0.43f else if (m.dark) 0.29f else 0.13f)
			val relief = if (sculptedDark) Brush.linearGradient(
				0f to topLight, 0.16f to topLight.copy(alpha = topLight.alpha * 0.48f),
				0.36f to clear, 0.61f to clear, 1f to shade, end = Offset(w * 0.55f, h),
			) else Brush.verticalGradient(
				0f to topLight, 0.19f to topLight.copy(alpha = topLight.alpha * 0.33f),
				0.37f to clear, 0.68f to clear, 1f to shade)
			val ambient = Brush.radialGradient(listOf(
				Color.White.copy(alpha = strength * if (sculptedDark) 0.035f else if (m.dark) 0.065f else 0.32f), clear),
				if (sculptedDark) point(0.03f, 0.07f) else point(0.13f, 0.14f),
				min(w, h) * if (sculptedDark) 0.90f else 1.20f)
			onDrawBehind {
				drawRect(relief)
				if (hero || panel) drawRect(ambient)
			}
		}
		MangaDetailsVisualStyle.MANGA_INK -> {
			// The splash illustration bleeds into the page edges; quiet interior gutters frame the type.
			val scale = if (hero) min(w * 0.52f, h * 0.35f) else unit * 2
			val hatch = Path()
			val dots = Path()
			for (i in 0 until (if (hero) 17 else if (panel) 9 else 4)) {
				val x = w - scale * (0.24f + i * 0.046f)
				val y = scale * (0.15f + (i * 7 % 11) * 0.037f)
				hatch.moveTo(x, 0f)
				hatch.lineTo(x + line * (if (i % 4 == 0) 3.4f else 1f), 0f)
				hatch.lineTo(w, y)
				hatch.close()
			}
			val pitch = if (hero) 4.dp.toPx() else 2.6.dp.toPx()
			val count = min(if (hero) 19 else if (panel) 13 else 4, (min(w, h) / pitch).toInt())
			for (y in 0 until count) for (x in 0 until count - y) {
				val inset = (x + 0.5f + (y % 2) * 0.5f) * pitch
				val cx = if (hero) inset else w - inset
				val cy = h - (y + 0.5f) * pitch
				val r = pitch * 0.36f * (count - x - y) / count
				dots.addOval(Rect(cx - r, cy - r, cx + r, cy + r))
			}
			onDrawBehind {
				drawPath(hatch, edge(if (hero) 0.72f else 0.43f))
				drawPath(dots, edge(if (hero) 0.79f else if (panel) 0.68f else 0.50f))
				if (panel) drawLine(edge(0.68f), Offset(unit, h - line * 2), Offset(w * 0.82f, h - line), line * 1.5f)
			}
		}
		MangaDetailsVisualStyle.ROYAL -> {
			val silk = Brush.linearGradient(0f to tint(0.20f), 0.22f to clear,
				0.52f to Color.White.copy(alpha = strength * if (m.dark) 0.035f else 0.32f),
				0.74f to clear, 1f to edge(0.18f), end = Offset(w, h * 0.53f))
			val gilt = if (m.dark && (hero || panel)) Brush.horizontalGradient(
				0f to edge(0.52f), 0.20f to tint(0.96f), 0.39f to edge(0.48f),
				0.68f to tint(0.94f), 1f to edge(0.64f),
			) else Brush.horizontalGradient(listOf(edge(0.31f), tint(0.93f), edge(0.31f)))
			val tooling = Path().apply {
				moveTo(unit * 0.2f, unit * 1.43f)
				quadraticBezierTo(unit * 0.2f, unit * 0.24f, unit * 1.42f, unit * 0.21f)
				quadraticBezierTo(unit * 0.9f, unit * 0.89f, unit * 0.50f, unit * 0.55f)
				quadraticBezierTo(unit * 0.69f, unit * 0.41f, unit * 0.85f, unit * 0.48f)
				moveTo(unit * 0.37f, unit * 1.07f)
				quadraticBezierTo(unit * 0.95f, unit * 0.37f, unit * 1.62f, unit * 0.37f)
			}
			onDrawBehind {
				drawRect(silk)
				drawLine(gilt, Offset(unit, line * 3), Offset(w - unit, line * 3), line)
				if (hero || panel) {
					val ornament = if (m.dark) tint(0.95f) else edge(0.85f)
					drawPath(tooling, ornament, style = Stroke(line))
					rotate(180f, pivot = center) { drawPath(tooling, ornament, style = Stroke(line)) }
					drawLine(gilt, Offset(unit, h - line * 3), Offset(w - unit, h - line * 3), line)
				}
			}
		}
		else -> onDrawBehind {}
	}
}

/**
 * Returns true only when the global Surface style scope is set to **Entire UI**.
 * When set to **Navigation bar only** ([org.koitharu.kotatsu.core.prefs.SurfaceApplyScope.FLOATING_ONLY]),
 * Details keeps its default solid surfaces.
 */
internal fun org.koitharu.kotatsu.core.ui.SurfaceStyleConfig.appliesToDetailsUi(): Boolean =
	applyScope == org.koitharu.kotatsu.core.prefs.SurfaceApplyScope.ENTIRE_UI

/**
 * Returns true when Details should apply a non-default Surface style finish (Glass or Solid transparency > 0%)
 * under the **Entire UI** scope.
 */
internal fun org.koitharu.kotatsu.core.ui.SurfaceStyleConfig.isDetailsStyleActive(): Boolean =
	appliesToDetailsUi() && (entireUi.isGlass || entireUi.solidTransparency > 0)

/**
 * Resolves a high-contrast translucent/glass container color for Compose overlays
 * (dialogs, bottom sheets, dropdown menus) when Details is in classic style and **Entire UI** scope is active.
 * Because Android popups, dialogs, and bottom sheets render in separate windows outside the main screen's
 * [dev.chrisbanes.haze.HazeState], opacity is clamped to a high-legibility floor and blended over
 * [baseColor] so labels, stars, and inputs remain crisp.
 */
internal fun org.koitharu.kotatsu.core.ui.SurfaceStyleConfig.detailsOverlayContainerColor(
	baseColor: Color,
	darkTheme: Boolean,
	accent: Color = Color.Unspecified,
	minSolidAlpha: Float = 0.84f,
	hasScrim: Boolean = false,
): Color {
	if (!isDetailsStyleActive()) return baseColor
	val glassFloor = if (hasScrim) {
		if (darkTheme) 0.82f else 0.88f
	} else {
		if (darkTheme) 0.88f else 0.92f
	}
	return when (entireUi.style) {
		org.koitharu.kotatsu.core.prefs.SurfaceStyle.LUMINOUS_GLASS -> {
			val tint = org.koitharu.kotatsu.core.ui.luminousGlassTintColor(
				profile = entireUi,
				accent = accent,
				darkTheme = darkTheme,
				forLiveHaze = false,
			)
			val targetAlpha = tint.alpha.coerceIn(glassFloor, 0.96f)
			val frosted = tint.copy(alpha = (tint.alpha * 0.65f).coerceIn(0.18f, 0.55f)).compositeOver(baseColor)
			frosted.copy(alpha = targetAlpha)
		}
		org.koitharu.kotatsu.core.prefs.SurfaceStyle.LIQUID_GLASS -> {
			val smoked = org.koitharu.kotatsu.core.ui.smokedGlassBaseColor(baseColor, accent, darkTheme)
			val alpha = entireUi.glassTintAlpha(darkTheme).coerceIn(glassFloor, 0.96f)
			smoked.copy(alpha = alpha)
		}
		org.koitharu.kotatsu.core.prefs.SurfaceStyle.SOLID ->
			baseColor.copy(alpha = entireUi.solidAlpha(minSolidAlpha.coerceAtLeast(0.82f)))
	}
}

/**
 * Resolves an optional specular glass border for Compose overlays when glass mode is active.
 */
internal fun org.koitharu.kotatsu.core.ui.SurfaceStyleConfig.detailsOverlayBorder(
	darkTheme: Boolean,
	accent: Color = Color.Unspecified,
): androidx.compose.foundation.BorderStroke? {
	if (!isDetailsStyleActive() || !entireUi.isGlass) return null
	return if (entireUi.isLuminousGlass) {
		androidx.compose.foundation.BorderStroke(
			1.dp,
			org.koitharu.kotatsu.core.ui.luminousGlassRimBrush(accent),
		)
	} else {
		androidx.compose.foundation.BorderStroke(
			0.9.dp,
			org.koitharu.kotatsu.core.ui.liquidGlassRimBrush(darkTheme, accent),
		)
	}
}

/**
 * Android View equivalent of [detailsOverlayContainerColor] + [detailsOverlayBorder] for
 * separate popup/dialog windows that do not share the Compose [dev.chrisbanes.haze.HazeState].
 */
internal fun org.koitharu.kotatsu.core.ui.SurfaceStyleConfig.detailsOverlaySurfaceDrawable(
	baseColor: Int,
	cornerRadiusPx: Float,
	darkTheme: Boolean,
	strokeWidthPx: Int = 1,
	accentColor: Int = android.graphics.Color.TRANSPARENT,
	hasScrim: Boolean = false,
): android.graphics.drawable.Drawable {
	val minAlphaFloat = if (hasScrim) {
		if (darkTheme) 0.82f else 0.88f
	} else {
		if (darkTheme) 0.88f else 0.92f
	}
	val minAlphaInt = (minAlphaFloat * 255f).toInt().coerceIn(0, 255)
	val maxAlphaInt = 245
	val stroke = strokeWidthPx.coerceAtLeast(1).toFloat()
	return when (entireUi.style) {
		org.koitharu.kotatsu.core.prefs.SurfaceStyle.LUMINOUS_GLASS -> {
			val tint = org.koitharu.kotatsu.core.ui.luminousGlassTintColorInt(entireUi, accentColor, darkTheme)
			val tintAlpha = (android.graphics.Color.alpha(tint) * 0.65f).toInt().coerceIn(46, 140)
			val frosted = androidx.core.graphics.ColorUtils.compositeColors(
				androidx.core.graphics.ColorUtils.setAlphaComponent(tint, tintAlpha),
				androidx.core.graphics.ColorUtils.setAlphaComponent(baseColor, 255),
			)
			val targetAlpha = android.graphics.Color.alpha(tint).coerceIn(minAlphaInt, maxAlphaInt)
			val topColor = androidx.core.graphics.ColorUtils.setAlphaComponent(
				org.koitharu.kotatsu.core.ui.luminousAccentOrWhiteInt(accentColor),
				97,
			)
			val bottomColor = androidx.core.graphics.ColorUtils.setAlphaComponent(android.graphics.Color.WHITE, 15)
			org.koitharu.kotatsu.core.ui.LiquidGlassSurfaceDrawable(
				fillColor = androidx.core.graphics.ColorUtils.setAlphaComponent(frosted, targetAlpha),
				cornerRadiusPx = cornerRadiusPx,
				strokeWidthPx = stroke,
				darkTheme = darkTheme,
				elevated = false,
				rimTopColor = topColor,
				rimBottomColor = bottomColor,
			)
		}
		org.koitharu.kotatsu.core.prefs.SurfaceStyle.LIQUID_GLASS -> {
			val smoked = org.koitharu.kotatsu.core.ui.smokedGlassBaseColorInt(baseColor, accentColor, darkTheme)
			val alphaInt = (entireUi.glassTintAlpha(darkTheme) * 255f).toInt().coerceIn(minAlphaInt, maxAlphaInt)
			val topColor = androidx.core.graphics.ColorUtils.setAlphaComponent(
				android.graphics.Color.WHITE,
				if (darkTheme) 36 else 122,
			)
			val bottomColor = androidx.core.graphics.ColorUtils.setAlphaComponent(
				android.graphics.Color.WHITE,
				if (darkTheme) 16 else 52,
			)
			org.koitharu.kotatsu.core.ui.LiquidGlassSurfaceDrawable(
				fillColor = androidx.core.graphics.ColorUtils.setAlphaComponent(smoked, alphaInt),
				cornerRadiusPx = cornerRadiusPx,
				strokeWidthPx = stroke * 0.9f,
				darkTheme = darkTheme,
				elevated = false,
				rimTopColor = topColor,
				rimBottomColor = bottomColor,
			)
		}
		org.koitharu.kotatsu.core.prefs.SurfaceStyle.SOLID -> {
			android.graphics.drawable.GradientDrawable().apply {
				cornerRadius = cornerRadiusPx
				val alphaInt = (entireUi.solidAlpha(0.82f) * 255f).toInt().coerceIn(209, 255)
				setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(baseColor, alphaInt))
			}
		}
	}
}

/**
 * Optional Surface style overlay for details panels/cards when Entire UI scope is active.
 */
internal fun Modifier.detailsSurfaceStyleOverlay(
	config: org.koitharu.kotatsu.core.ui.SurfaceStyleConfig,
	baseColor: Color,
	shape: androidx.compose.ui.graphics.Shape,
	darkTheme: Boolean,
	accent: Color = Color.Unspecified,
): Modifier {
	if (!config.appliesToDetailsUi()) return this
	return this.surfaceStyleFinish(
		config = config,
		baseColor = baseColor,
		shape = shape,
		darkTheme = darkTheme,
		accent = accent,
		isFloatingNavBar = false,
	)
}
