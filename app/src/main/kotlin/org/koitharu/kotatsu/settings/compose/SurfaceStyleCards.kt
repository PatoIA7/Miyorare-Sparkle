package org.koitharu.kotatsu.settings.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.SurfaceApplyScope
import org.koitharu.kotatsu.core.prefs.SurfaceStyle
import org.koitharu.kotatsu.core.prefs.VisualEffectPreferences
import kotlin.math.roundToInt

/**
 * Replaces the legacy Visual effects dropdown with two rounded Material cards:
 * 1) Surface style controls (Solid vs Liquid Glass, volume-style pill slider + reset, Apply to toggle)
 * 2) Live preview (artwork backdrop with notification card and mini FloatingNavBar)
 */
@Composable
fun SurfaceStyleSection(
    surfaceStyle: SurfaceStyle,
    onSurfaceStyleChange: (SurfaceStyle) -> Unit,
    solidTransparency: Int,
    onSolidTransparencyChange: (Int) -> Unit,
    glassLightPass: Int,
    onGlassLightPassChange: (Int) -> Unit,
    applyScope: SurfaceApplyScope,
    onApplyScopeChange: (SurfaceApplyScope) -> Unit,
    darkTheme: Boolean,
    amoled: Boolean,
    shape: Shape = RoundedCornerShape(24.dp),
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SurfaceStyleControlCard(
            surfaceStyle = surfaceStyle,
            onSurfaceStyleChange = onSurfaceStyleChange,
            solidTransparency = solidTransparency,
            onSolidTransparencyChange = onSolidTransparencyChange,
            glassLightPass = glassLightPass,
            onGlassLightPassChange = onGlassLightPassChange,
            applyScope = applyScope,
            onApplyScopeChange = onApplyScopeChange,
            amoled = amoled,
            shape = shape,
        )
        SurfaceStyleLivePreviewCard(
            surfaceStyle = surfaceStyle,
            solidTransparency = solidTransparency,
            glassLightPass = glassLightPass,
            darkTheme = darkTheme,
            amoled = amoled,
            shape = shape,
        )
    }
}

@Composable
private fun SurfaceStyleControlCard(
    surfaceStyle: SurfaceStyle,
    onSurfaceStyleChange: (SurfaceStyle) -> Unit,
    solidTransparency: Int,
    onSolidTransparencyChange: (Int) -> Unit,
    glassLightPass: Int,
    onGlassLightPassChange: (Int) -> Unit,
    applyScope: SurfaceApplyScope,
    onApplyScopeChange: (SurfaceApplyScope) -> Unit,
    amoled: Boolean,
    shape: Shape,
) {
    val colorScheme = MaterialTheme.colorScheme
    val cardColor = if (amoled) Color(0xFF0E0E10) else colorScheme.surfaceContainerLow
    val accent = colorScheme.primary
    val accentContent = if (accent.luminance() > 0.55f) Color(0xFF101014) else Color.White
    val trackBg = colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)

    val isLiquidGlass = surfaceStyle == SurfaceStyle.LIQUID_GLASS
    val activePercent = if (isLiquidGlass) glassLightPass else solidTransparency
    val sliderLabel = if (isLiquidGlass) {
        stringResource(R.string.surface_style_light_pass)
    } else {
        stringResource(R.string.surface_style_transparency)
    }
    val defaultPercent = if (isLiquidGlass) {
        VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS
    } else {
        VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = cardColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_appearance),
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.surface_style_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                )
            }

            // 2-pill toggle: Solid vs Liquid Glass
            SegmentedPillRow(
                leftLabel = stringResource(R.string.surface_style_solid),
                rightLabel = stringResource(R.string.surface_style_liquid_glass),
                leftSelected = !isLiquidGlass,
                onLeftClick = { onSurfaceStyleChange(SurfaceStyle.SOLID) },
                onRightClick = { onSurfaceStyleChange(SurfaceStyle.LIQUID_GLASS) },
                accent = accent,
                accentContent = accentContent,
                trackBg = trackBg,
                showCheckmark = true,
                height = 46.dp,
            )

            // Thick volume-style pill slider + reset button
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = sliderLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = colorScheme.onSurface,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "$activePercent%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (isLiquidGlass) {
                                        onGlassLightPassChange(defaultPercent)
                                    } else {
                                        onSolidTransparencyChange(defaultPercent)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = stringResource(R.string.reset),
                                tint = if (activePercent != defaultPercent) {
                                    colorScheme.onSurface
                                } else {
                                    colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                },
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                VolumePillSlider(
                    value = activePercent,
                    onValueChange = { next ->
                        if (isLiquidGlass) onGlassLightPassChange(next) else onSolidTransparencyChange(next)
                    },
                    activeColor = accent,
                    trackColor = trackBg,
                )
            }

            // Compact 2-pill Apply to toggle
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.surface_style_apply_to),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                SegmentedPillRow(
                    leftLabel = stringResource(R.string.surface_style_scope_entire_ui),
                    rightLabel = stringResource(R.string.surface_style_scope_floating_only),
                    leftSelected = applyScope == SurfaceApplyScope.ENTIRE_UI,
                    onLeftClick = { onApplyScopeChange(SurfaceApplyScope.ENTIRE_UI) },
                    onRightClick = { onApplyScopeChange(SurfaceApplyScope.FLOATING_ONLY) },
                    accent = accent,
                    accentContent = accentContent,
                    trackBg = trackBg,
                    showCheckmark = false,
                    height = 38.dp,
                )
            }
        }
    }
}

@Composable
private fun SegmentedPillRow(
    leftLabel: String,
    rightLabel: String,
    leftSelected: Boolean,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit,
    accent: Color,
    accentContent: Color,
    trackBg: Color,
    showCheckmark: Boolean,
    height: androidx.compose.ui.unit.Dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SegmentedPillOption(
            label = leftLabel,
            selected = leftSelected,
            showCheckmark = showCheckmark,
            accent = accent,
            accentContent = accentContent,
            unselectedContent = MaterialTheme.colorScheme.onSurface,
            onClick = onLeftClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        SegmentedPillOption(
            label = rightLabel,
            selected = !leftSelected,
            showCheckmark = showCheckmark,
            accent = accent,
            accentContent = accentContent,
            unselectedContent = MaterialTheme.colorScheme.onSurface,
            onClick = onRightClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun SegmentedPillOption(
    label: String,
    selected: Boolean,
    showCheckmark: Boolean,
    accent: Color,
    accentContent: Color,
    unselectedContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) accent else Color.Transparent,
        animationSpec = tween(180),
        label = "pillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) accentContent else unselectedContent,
        animationSpec = tween(180),
        label = "pillContent",
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (selected && showCheckmark) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VolumePillSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val clamped = value.coerceIn(0, 100)
    var dragFraction by remember { mutableFloatStateOf(clamped / 100f) }
    val displayFraction by animateFloatAsState(
        targetValue = clamped / 100f,
        animationSpec = tween(90),
        label = "volumeFraction",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(CircleShape)
            .background(trackColor)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    dragFraction = fraction
                    onValueChange((fraction * 100f).roundToInt().coerceIn(0, 100))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragFraction = fraction
                        onValueChange((fraction * 100f).roundToInt().coerceIn(0, 100))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragFraction = fraction
                        onValueChange((fraction * 100f).roundToInt().coerceIn(0, 100))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val fillFraction = displayFraction.coerceIn(0f, 1f)
        if (fillFraction > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fillFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(activeColor),
            )
        }
    }
}

@Composable
private fun SurfaceStyleLivePreviewCard(
    surfaceStyle: SurfaceStyle,
    solidTransparency: Int,
    glassLightPass: Int,
    darkTheme: Boolean,
    amoled: Boolean,
    shape: Shape,
) {
    val colorScheme = MaterialTheme.colorScheme
    val cardColor = if (amoled) Color(0xFF0E0E10) else colorScheme.surfaceContainerLow
    val accent = colorScheme.primary
    val accentContent = if (accent.luminance() > 0.55f) Color(0xFF101014) else Color.White

    val isLiquidGlass = surfaceStyle == SurfaceStyle.LIQUID_GLASS
    val activePercent = if (isLiquidGlass) glassLightPass else solidTransparency
    val statusText = if (isLiquidGlass) {
        "${stringResource(R.string.surface_style_liquid_glass)} · $activePercent%"
    } else {
        "${stringResource(R.string.surface_style_solid)} · $activePercent%"
    }

    // Surface visual properties reacting live to mode, slider %, theme, and AMOLED
    val surfaceBaseColor = if (darkTheme) {
        if (amoled) Color(0xFF0C0C0F) else colorScheme.surfaceContainerHigh
    } else {
        colorScheme.surfaceContainerLowest
    }
    val overlayAlpha = if (isLiquidGlass) {
        (0.86f - (glassLightPass / 100f) * 0.58f).coerceIn(0.22f, 0.90f)
    } else {
        (1f - (solidTransparency / 100f) * 0.72f).coerceIn(0.25f, 1f)
    }
    val blurRadius = if (isLiquidGlass) {
        (18f - (glassLightPass / 100f) * 10f).coerceIn(6f, 18.dp.value).dp
    } else {
        0.dp
    }
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (darkTheme) 0.36f else 0.72f),
            Color.White.copy(alpha = if (darkTheme) 0.08f else 0.25f),
            accent.copy(alpha = 0.22f),
        ),
    )

    val cardTextPrimary = if (darkTheme) Color.White else Color(0xFF141418)
    val cardTextSecondary = if (darkTheme) Color.White.copy(alpha = 0.78f) else Color(0xFF2F3038)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = cardColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header + live status badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.surface_style_live_preview),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = colorScheme.onSurfaceVariant,
                )
            }

            // Artwork backdrop container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(20.dp)),
            ) {
                // Layered stylized night-city artwork backdrop (blurred behind Liquid Glass)
                PreviewArtworkBackdrop(
                    accent = accent,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isLiquidGlass) Modifier.blur(blurRadius) else Modifier),
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Mock Notification Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(surfaceBaseColor.copy(alpha = overlayAlpha))
                            .then(
                                if (isLiquidGlass) {
                                    Modifier.border(
                                        width = 1.dp,
                                        brush = glassBorderBrush,
                                        shape = RoundedCornerShape(18.dp),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .padding(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_novel_book),
                                            contentDescription = null,
                                            tint = if (darkTheme) Color.White else accent,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.surface_style_preview_title),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = cardTextPrimary,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.surface_style_preview_time),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cardTextSecondary.copy(alpha = 0.75f),
                                )
                            }

                            Text(
                                text = stringResource(R.string.surface_style_preview_message),
                                style = MaterialTheme.typography.bodySmall,
                                color = cardTextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PreviewActionChip(
                                    label = stringResource(R.string.surface_style_preview_read),
                                    darkTheme = darkTheme,
                                )
                                PreviewActionChip(
                                    label = stringResource(R.string.surface_style_preview_dismiss),
                                    darkTheme = darkTheme,
                                )
                            }
                        }
                    }

                    // Mini FloatingNavBar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(surfaceBaseColor.copy(alpha = overlayAlpha))
                            .then(
                                if (isLiquidGlass) {
                                    Modifier.border(
                                        width = 1.dp,
                                        brush = glassBorderBrush,
                                        shape = CircleShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_heart),
                                contentDescription = null,
                                tint = accentContent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.favourites),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                ),
                                color = accentContent,
                                maxLines = 1,
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_feed),
                            contentDescription = null,
                            tint = cardTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_history),
                            contentDescription = null,
                            tint = cardTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_explore_normal),
                            contentDescription = null,
                            tint = cardTextSecondary,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewActionChip(
    label: String,
    darkTheme: Boolean,
) {
    val bg = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val fg = if (darkTheme) Color.White else Color(0xFF141418)
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
        )
    }
}

@Composable
private fun PreviewArtworkBackdrop(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Deep twilight sky gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF161832),
                    Color(0xFF28204B),
                    Color(0xFF13152A),
                ),
            ),
        )

        // Glowing ambient orbs (accent + neon magenta + cyan + warm amber)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(w * 0.22f, h * 0.35f),
                radius = w * 0.42f,
            ),
            center = Offset(w * 0.22f, h * 0.35f),
            radius = w * 0.42f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF42C7FF).copy(alpha = 0.45f), Color.Transparent),
                center = Offset(w * 0.78f, h * 0.30f),
                radius = w * 0.38f,
            ),
            center = Offset(w * 0.78f, h * 0.30f),
            radius = w * 0.38f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFF6B4A).copy(alpha = 0.52f), Color.Transparent),
                center = Offset(w * 0.70f, h * 0.80f),
                radius = w * 0.38f,
            ),
            center = Offset(w * 0.70f, h * 0.80f),
            radius = w * 0.38f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFC15E).copy(alpha = 0.48f), Color.Transparent),
                center = Offset(w * 0.25f, h * 0.82f),
                radius = w * 0.32f,
            ),
            center = Offset(w * 0.25f, h * 0.82f),
            radius = w * 0.32f,
        )

        // Stylized skyline blocks with warm neon windows
        val barColors = listOf(
            Color(0xFF0E1022),
            Color(0xFF171A36),
            Color(0xFF111328),
            Color(0xFF1E1938),
        )
        val widths = listOf(0.11f, 0.09f, 0.13f, 0.08f, 0.12f, 0.10f, 0.14f, 0.11f, 0.12f)
        val heights = listOf(0.45f, 0.62f, 0.38f, 0.55f, 0.48f, 0.70f, 0.42f, 0.58f, 0.46f)
        var x = 0f
        widths.forEachIndexed { idx, wf ->
            val bw = w * wf
            val bh = h * heights[idx]
            val top = h - bh
            drawRoundRect(
                color = barColors[idx % barColors.size].copy(alpha = 0.78f),
                topLeft = Offset(x, top),
                size = Size(bw * 0.92f, bh),
                cornerRadius = CornerRadius(4f, 4f),
            )
            // Small glowing accent strips
            val glowColor = when (idx % 3) {
                0 -> Color(0xFFFFC15E).copy(alpha = 0.75f)
                1 -> Color(0xFF42C7FF).copy(alpha = 0.75f)
                else -> Color(0xFFFF5E8E).copy(alpha = 0.75f)
            }
            drawRect(
                color = glowColor,
                topLeft = Offset(x + bw * 0.18f, top + bh * 0.22f),
                size = Size(bw * 0.32f, 5f),
            )
            drawRect(
                color = Color.White.copy(alpha = 0.45f),
                topLeft = Offset(x + bw * 0.18f, top + bh * 0.38f),
                size = Size(bw * 0.48f, 4f),
            )
            x += bw
        }
    }
}
