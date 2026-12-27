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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.SurfaceApplyScope
import org.koitharu.kotatsu.core.prefs.SurfaceProfile
import org.koitharu.kotatsu.core.prefs.SurfaceStyle
import org.koitharu.kotatsu.core.prefs.VisualEffectPreferences
import org.koitharu.kotatsu.core.ui.SurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.activeGlassContentColor
import org.koitharu.kotatsu.core.ui.activeGlassFillColor
import org.koitharu.kotatsu.core.ui.activeGlassPill
import org.koitharu.kotatsu.core.ui.activeGlassRimBrush
import org.koitharu.kotatsu.core.ui.glassOnGlassSurface
import org.koitharu.kotatsu.core.ui.luminousGlassRimBrush
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import kotlin.math.roundToInt

/**
 * Replaces the legacy Visual effects dropdown with two rounded Material cards:
 * 1) Surface style controls (Solid vs Liquid Glass, thick volume-style pill slider + reset, Apply to toggle)
 * 2) Live preview (artwork backdrop with real Favourites top tabs/filter bar and mini FloatingNavBar)
 */
@Composable
fun SurfaceStyleSection(
    applyScope: SurfaceApplyScope,
    onApplyScopeChange: (SurfaceApplyScope) -> Unit,
    entireUiStyle: SurfaceStyle,
    onEntireUiStyleChange: (SurfaceStyle) -> Unit,
    entireUiSolidTransparency: Int,
    onEntireUiSolidTransparencyChange: (Int) -> Unit,
    entireUiGlassLightPass: Int,
    onEntireUiGlassLightPassChange: (Int) -> Unit,
    entireUiGlassTransparency: Int,
    onEntireUiGlassTransparencyChange: (Int) -> Unit,
    navBarStyle: SurfaceStyle,
    onNavBarStyleChange: (SurfaceStyle) -> Unit,
    navBarSolidTransparency: Int,
    onNavBarSolidTransparencyChange: (Int) -> Unit,
    navBarGlassLightPass: Int,
    onNavBarGlassLightPassChange: (Int) -> Unit,
    navBarGlassTransparency: Int,
    onNavBarGlassTransparencyChange: (Int) -> Unit,
    darkTheme: Boolean,
    amoled: Boolean,
    shape: Shape = RoundedCornerShape(24.dp),
    modifier: Modifier = Modifier,
) {
    val entireUiProfile = remember(
        entireUiStyle,
        entireUiSolidTransparency,
        entireUiGlassLightPass,
        entireUiGlassTransparency,
    ) {
        SurfaceProfile(
            style = entireUiStyle,
            solidTransparency = entireUiSolidTransparency.coerceIn(0, 100),
            glassLightPass = entireUiGlassLightPass.coerceIn(0, 100),
            glassTransparency = entireUiGlassTransparency.coerceIn(0, 100),
        )
    }
    val navBarProfile = remember(
        navBarStyle,
        navBarSolidTransparency,
        navBarGlassLightPass,
        navBarGlassTransparency,
    ) {
        SurfaceProfile(
            style = navBarStyle,
            solidTransparency = navBarSolidTransparency.coerceIn(0, 100),
            glassLightPass = navBarGlassLightPass.coerceIn(0, 100),
            glassTransparency = navBarGlassTransparency.coerceIn(0, 100),
        )
    }
    val config = remember(entireUiProfile, navBarProfile, applyScope) {
        SurfaceStyleConfig(
            entireUi = entireUiProfile,
            navBar = navBarProfile,
            applyScope = applyScope,
        )
    }
    val editingNavBar = applyScope == SurfaceApplyScope.FLOATING_ONLY

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SurfaceStyleControlCard(
            config = config,
            surfaceStyle = if (editingNavBar) navBarStyle else entireUiStyle,
            onSurfaceStyleChange = if (editingNavBar) onNavBarStyleChange else onEntireUiStyleChange,
            solidTransparency = if (editingNavBar) navBarSolidTransparency else entireUiSolidTransparency,
            onSolidTransparencyChange = if (editingNavBar) onNavBarSolidTransparencyChange else onEntireUiSolidTransparencyChange,
            glassLightPass = if (editingNavBar) navBarGlassLightPass else entireUiGlassLightPass,
            onGlassLightPassChange = if (editingNavBar) onNavBarGlassLightPassChange else onEntireUiGlassLightPassChange,
            glassTransparency = if (editingNavBar) navBarGlassTransparency else entireUiGlassTransparency,
            onGlassTransparencyChange = if (editingNavBar) onNavBarGlassTransparencyChange else onEntireUiGlassTransparencyChange,
            applyScope = applyScope,
            onApplyScopeChange = onApplyScopeChange,
            darkTheme = darkTheme,
            amoled = amoled,
            shape = shape,
        )
        SurfaceStyleLivePreviewCard(
            config = config,
            darkTheme = darkTheme,
            amoled = amoled,
            shape = shape,
        )
    }
}

@Composable
private fun SurfaceStyleControlCard(
    config: SurfaceStyleConfig,
    surfaceStyle: SurfaceStyle,
    onSurfaceStyleChange: (SurfaceStyle) -> Unit,
    solidTransparency: Int,
    onSolidTransparencyChange: (Int) -> Unit,
    glassLightPass: Int,
    onGlassLightPassChange: (Int) -> Unit,
    glassTransparency: Int,
    onGlassTransparencyChange: (Int) -> Unit,
    applyScope: SurfaceApplyScope,
    onApplyScopeChange: (SurfaceApplyScope) -> Unit,
    darkTheme: Boolean,
    amoled: Boolean,
    shape: Shape,
) {
    val colorScheme = MaterialTheme.colorScheme
    val cardColor = if (amoled) Color(0xFF0E0E10) else colorScheme.surfaceContainerLow
    val accent = colorScheme.primary
    val accentContent = if (accent.luminance() > 0.55f) Color(0xFF101014) else Color.White
    val trackBg = colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)

    val isGlass = surfaceStyle != SurfaceStyle.SOLID
    val isLuminousGlass = surfaceStyle == SurfaceStyle.LUMINOUS_GLASS
    val activeFill = activeGlassFillColor(accent, darkTheme = darkTheme, style = surfaceStyle)
    val activeContent = activeGlassContentColor(accent, darkTheme = darkTheme, style = surfaceStyle)
    val activePercent = if (isGlass) glassLightPass else solidTransparency
    val sliderLabel = if (isGlass) {
        stringResource(R.string.surface_style_light_pass)
    } else {
        stringResource(R.string.surface_style_transparency)
    }
    val defaultPercent = if (isGlass) {
        VisualEffectPreferences.DEFAULT_GLASS_LIGHT_PASS
    } else {
        VisualEffectPreferences.DEFAULT_SOLID_TRANSPARENCY
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .surfaceStyleFinish(
                config = config,
                baseColor = cardColor,
                shape = shape,
                darkTheme = darkTheme,
                accent = accent,
                isFloatingNavBar = false,
            ),
        shape = shape,
        color = Color.Transparent,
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

            // 3-pill toggle: Solid vs Liquid Glass vs Luminous glass
            SurfaceStylePillRow(
                selectedStyle = surfaceStyle,
                onStyleSelected = onSurfaceStyleChange,
                accent = activeFill,
                accentContent = activeContent,
                rawAccent = accent,
                trackBg = trackBg,
                darkTheme = darkTheme,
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
                                    if (isGlass) {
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
                        if (isGlass) onGlassLightPassChange(next) else onSolidTransparencyChange(next)
                    },
                    activeColor = activeFill,
                    trackColor = trackBg,
                    isLiquidGlass = isGlass,
                    isLuminousGlass = isLuminousGlass,
                    rawAccent = accent,
                    darkTheme = darkTheme,
                )
            }

            // Second slider for Glass background fill opacity/transparency
            if (isGlass) {
                val defaultGlassTransparency = VisualEffectPreferences.DEFAULT_GLASS_TRANSPARENCY
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.surface_style_transparency),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = colorScheme.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "$glassTransparency%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        onGlassTransparencyChange(defaultGlassTransparency)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_refresh),
                                    contentDescription = stringResource(R.string.reset),
                                    tint = if (glassTransparency != defaultGlassTransparency) {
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
                        value = glassTransparency,
                        onValueChange = onGlassTransparencyChange,
                        activeColor = activeFill,
                        trackColor = trackBg,
                        isLiquidGlass = true,
                        isLuminousGlass = isLuminousGlass,
                        rawAccent = accent,
                        darkTheme = darkTheme,
                    )
                }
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
                    accent = activeFill,
                    accentContent = activeContent,
                    trackBg = trackBg,
                    isLiquidGlass = isGlass,
                    isLuminousGlass = isLuminousGlass,
                    rawAccent = accent,
                    darkTheme = darkTheme,
                    showCheckmark = false,
                    height = 44.dp,
                )
            }
        }
    }
}

@Composable
private fun SurfaceStylePillRow(
    selectedStyle: SurfaceStyle,
    onStyleSelected: (SurfaceStyle) -> Unit,
    accent: Color,
    accentContent: Color,
    rawAccent: Color,
    trackBg: Color,
    darkTheme: Boolean,
    height: androidx.compose.ui.unit.Dp,
) {
    val isGlass = selectedStyle != SurfaceStyle.SOLID
    val isLuminous = selectedStyle == SurfaceStyle.LUMINOUS_GLASS
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SurfaceStyle.entries.forEach { style ->
            SegmentedPillOption(
                label = stringResource(style.titleResId),
                selected = style == selectedStyle,
                showCheckmark = false,
                accent = accent,
                accentContent = accentContent,
                unselectedContent = MaterialTheme.colorScheme.onSurface,
                isLiquidGlass = isGlass,
                isLuminousGlass = isLuminous,
                rawAccent = rawAccent,
                darkTheme = darkTheme,
                onClick = { onStyleSelected(style) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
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
    isLiquidGlass: Boolean,
    isLuminousGlass: Boolean = false,
    rawAccent: Color = Color.Unspecified,
    darkTheme: Boolean,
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
            isLiquidGlass = isLiquidGlass,
            isLuminousGlass = isLuminousGlass,
            rawAccent = rawAccent,
            darkTheme = darkTheme,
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
            isLiquidGlass = isLiquidGlass,
            isLuminousGlass = isLuminousGlass,
            rawAccent = rawAccent,
            darkTheme = darkTheme,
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
    isLiquidGlass: Boolean,
    isLuminousGlass: Boolean = false,
    rawAccent: Color = Color.Unspecified,
    darkTheme: Boolean,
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
    val rimModifier = if (selected && isLuminousGlass) {
        Modifier.border(
            width = 0.8.dp,
            brush = luminousGlassRimBrush(rawAccent),
            shape = CircleShape,
        )
    } else if (selected && isLiquidGlass) {
        Modifier.border(
            width = 0.75.dp,
            brush = activeGlassRimBrush(darkTheme),
            shape = CircleShape,
        )
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .then(rimModifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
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
                fontSize = 11.5.sp,
                lineHeight = 13.5.sp,
            ),
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Thick volume-style pill slider (44.dp height, CircleShape, NO protruding circle thumb).
 * Uses [rememberUpdatedState] so gesture callbacks always invoke the active mode's setter.
 */
@Composable
private fun VolumePillSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    activeColor: Color,
    trackColor: Color,
    isLiquidGlass: Boolean,
    isLuminousGlass: Boolean = false,
    rawAccent: Color = Color.Unspecified,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val clamped = value.coerceIn(0, 100)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(clamped / 100f) }

    val animatedFraction by animateFloatAsState(
        targetValue = clamped / 100f,
        animationSpec = tween(durationMillis = 80),
        label = "volumeFraction",
    )
    val displayFraction = if (isDragging) dragFraction else animatedFraction

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(CircleShape)
            .background(trackColor)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    dragFraction = fraction
                    currentOnValueChange((fraction * 100f).roundToInt().coerceIn(0, 100))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val fraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = fraction
                        currentOnValueChange((fraction * 100f).roundToInt().coerceIn(0, 100))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val fraction = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = fraction
                        currentOnValueChange((fraction * 100f).roundToInt().coerceIn(0, 100))
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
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
                    .background(activeColor)
                    .let { m ->
                        if (isLuminousGlass) {
                            m.border(0.8.dp, luminousGlassRimBrush(rawAccent), CircleShape)
                        } else if (isLiquidGlass) {
                            m.border(0.75.dp, activeGlassRimBrush(darkTheme), CircleShape)
                        } else m
                    },
            )
        }
    }
}

@Composable
private fun SurfaceStyleLivePreviewCard(
    config: SurfaceStyleConfig,
    darkTheme: Boolean,
    amoled: Boolean,
    shape: Shape,
) {
    val colorScheme = MaterialTheme.colorScheme
    val cardColor = if (amoled) Color(0xFF0E0E10) else colorScheme.surfaceContainerLow
    val accent = colorScheme.primary
    val accentContent = if (accent.luminance() > 0.55f) Color(0xFF101014) else Color.White

    val activeProfile = if (config.applyScope == SurfaceApplyScope.FLOATING_ONLY) {
        config.navBar
    } else {
        config.entireUi
    }
    val statusText = if (activeProfile.isGlass) {
        "${stringResource(activeProfile.style.titleResId)} · ${activeProfile.glassLightPass}% / ${activeProfile.glassTransparency}%"
    } else {
        "${stringResource(activeProfile.style.titleResId)} · ${activeProfile.solidTransparency}%"
    }

    // Real Favourites surface base colors
    val railBaseColor = if (darkTheme) {
        if (amoled) Color(0xFF141416) else Color(0xFF1A1A1A)
    } else {
        colorScheme.surfaceContainer
    }
    val navBaseColor = if (darkTheme) {
        Color(0xFF141414)
    } else {
        Color(0xFFF2F2F2)
    }
    val inactiveTextColor = if (darkTheme) Color(0xFFD0D0D4) else Color(0xFF42424A)
    val inactiveIconColor = if (darkTheme) Color(0xFFAEAEB4) else Color(0xFF6B6B73)
    val dividerColor = if (darkTheme) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)

    // Haze state for real-time per-surface backdrop blur behind Liquid Glass elements
    val hazeState = remember { HazeState() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .surfaceStyleFinish(
                config = config,
                baseColor = cardColor,
                shape = shape,
                darkTheme = darkTheme,
                accent = accent,
                isFloatingNavBar = false,
            ),
        shape = shape,
        color = Color.Transparent,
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

            // Artwork backdrop container matching real Favourites controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(228.dp)
                    .clip(RoundedCornerShape(20.dp)),
            ) {
                // Sharp, rich colorful city-lights artwork backdrop (source for Haze blur)
                PreviewArtworkBackdrop(
                    accent = accent,
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(state = hazeState),
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Top controls: real Favourites Row 1 (Manga / Novels) + Row 2 (Default | < | All favourites | Downloaded)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Row 1: Manga | Novels segmented capsule
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .clip(CircleShape)
                                .surfaceStyleFinish(
                                    config = config,
                                    baseColor = railBaseColor,
                                    shape = CircleShape,
                                    darkTheme = darkTheme,
                                    accent = accent,
                                    isFloatingNavBar = false,
                                    minSolidAlpha = 0.50f,
                                    hazeState = hazeState,
                                )
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val previewEntireContent = activeGlassContentColor(
                                accent = accent,
                                darkTheme = darkTheme,
                                style = config.entireUi.style,
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .activeGlassPill(
                                        config = config,
                                        accent = accent,
                                        shape = CircleShape,
                                        darkTheme = darkTheme,
                                        isFloatingNavBar = false,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_book_page),
                                    contentDescription = null,
                                    tint = previewEntireContent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.content_type_manga),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                    ),
                                    color = previewEntireContent,
                                    maxLines = 1,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .glassOnGlassSurface(
                                        config = config,
                                        shape = CircleShape,
                                        darkTheme = darkTheme,
                                        isFloatingNavBar = false,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_novel_book),
                                    contentDescription = null,
                                    tint = inactiveIconColor,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.content_type_novel),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                    ),
                                    color = inactiveTextColor,
                                    maxLines = 1,
                                )
                            }
                        }

                        // Row 2: Default v | < | ♡ All favourites | Downloaded filter capsule
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(CircleShape)
                                .surfaceStyleFinish(
                                    config = config,
                                    baseColor = railBaseColor,
                                    shape = CircleShape,
                                    darkTheme = darkTheme,
                                    accent = accent,
                                    isFloatingNavBar = false,
                                    minSolidAlpha = 0.50f,
                                    hazeState = hazeState,
                                )
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Default v
                            Row(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .glassOnGlassSurface(
                                        config = config,
                                        shape = CircleShape,
                                        darkTheme = darkTheme,
                                        isFloatingNavBar = false,
                                    )
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_stacks),
                                    contentDescription = null,
                                    tint = inactiveTextColor,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Default",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.sp,
                                    ),
                                    color = inactiveTextColor,
                                    maxLines = 1,
                                )
                                Icon(
                                    painter = painterResource(R.drawable.ic_expand_more),
                                    contentDescription = null,
                                    tint = inactiveIconColor,
                                    modifier = Modifier.size(12.dp),
                                )
                            }

                            // < collapse chevron
                            Icon(
                                painter = painterResource(R.drawable.ic_expand_more),
                                contentDescription = null,
                                tint = inactiveTextColor,
                                modifier = Modifier
                                    .size(13.dp)
                                    .rotate(90f),
                            )

                            // Hairline divider
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(dividerColor),
                            )

                            // Active pill: ♡ All favourites
                            val activeFavContent = activeGlassContentColor(
                                accent = accent,
                                darkTheme = darkTheme,
                                style = config.entireUi.style,
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(12.dp))
                                    .activeGlassPill(
                                        config = config,
                                        accent = accent,
                                        shape = RoundedCornerShape(12.dp),
                                        darkTheme = darkTheme,
                                        isFloatingNavBar = false,
                                    )
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_heart_outline),
                                    contentDescription = null,
                                    tint = activeFavContent,
                                    modifier = Modifier.size(11.dp),
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = stringResource(R.string.all_favourites),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 9.5.sp,
                                    ),
                                    color = activeFavContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            // Hairline divider
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(dividerColor),
                            )

                            // Downloaded
                            Row(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .glassOnGlassSurface(
                                        config = config,
                                        shape = CircleShape,
                                        darkTheme = darkTheme,
                                        isFloatingNavBar = false,
                                    )
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_download),
                                    contentDescription = null,
                                    tint = inactiveIconColor,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = stringResource(R.string.downloaded),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 9.5.sp,
                                    ),
                                    color = inactiveTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Bottom: Real FloatingNavBar miniature (always reacts in both scopes)
                    val navActiveContent = activeGlassContentColor(
                        accent = accent,
                        darkTheme = darkTheme,
                        style = config.navBar.style,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(CircleShape)
                            .surfaceStyleFinish(
                                config = config,
                                baseColor = navBaseColor,
                                shape = CircleShape,
                                darkTheme = darkTheme,
                                accent = accent,
                                isFloatingNavBar = true,
                                minSolidAlpha = 0.50f,
                                hazeState = hazeState,
                            )
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(CircleShape)
                                .activeGlassPill(
                                    config = config,
                                    accent = accent,
                                    shape = CircleShape,
                                    darkTheme = darkTheme,
                                    isFloatingNavBar = true,
                                )
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_heart),
                                contentDescription = null,
                                tint = navActiveContent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.favourites),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                ),
                                color = navActiveContent,
                                maxLines = 1,
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_feed),
                            contentDescription = null,
                            tint = inactiveIconColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_storage),
                            contentDescription = null,
                            tint = inactiveIconColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_history),
                            contentDescription = null,
                            tint = inactiveIconColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(
                            modifier = Modifier.padding(end = 6.dp),
                            contentAlignment = Alignment.TopEnd,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_explore_normal),
                                contentDescription = null,
                                tint = inactiveIconColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF8A80)),
                            )
                        }
                    }
                }
            }
        }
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

        // Deep vibrant twilight sky gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF141838),
                    Color(0xFF2B1F54),
                    Color(0xFF171330),
                ),
            ),
        )

        // Rich glowing ambient city-lights orbs so backdrop blur is unmistakably visible
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.72f), Color.Transparent),
                center = Offset(w * 0.18f, h * 0.25f),
                radius = w * 0.44f,
            ),
            center = Offset(w * 0.18f, h * 0.25f),
            radius = w * 0.44f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF39D0FF).copy(alpha = 0.65f), Color.Transparent),
                center = Offset(w * 0.80f, h * 0.24f),
                radius = w * 0.40f,
            ),
            center = Offset(w * 0.80f, h * 0.24f),
            radius = w * 0.40f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFF5E8E).copy(alpha = 0.60f), Color.Transparent),
                center = Offset(w * 0.52f, h * 0.50f),
                radius = w * 0.36f,
            ),
            center = Offset(w * 0.52f, h * 0.50f),
            radius = w * 0.36f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFF6B4A).copy(alpha = 0.68f), Color.Transparent),
                center = Offset(w * 0.75f, h * 0.82f),
                radius = w * 0.38f,
            ),
            center = Offset(w * 0.75f, h * 0.82f),
            radius = w * 0.38f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFCA58).copy(alpha = 0.64f), Color.Transparent),
                center = Offset(w * 0.24f, h * 0.82f),
                radius = w * 0.36f,
            ),
            center = Offset(w * 0.24f, h * 0.82f),
            radius = w * 0.36f,
        )

        // High-contrast bokeh discs directly behind the top header bars and bottom nav pill
        drawCircle(
            color = Color(0xFF00E5FF).copy(alpha = 0.85f),
            center = Offset(w * 0.14f, h * 0.16f),
            radius = 18f,
        )
        drawCircle(
            color = Color(0xFFFFD54F).copy(alpha = 0.90f),
            center = Offset(w * 0.34f, h * 0.22f),
            radius = 14f,
        )
        drawCircle(
            color = Color(0xFFFF4081).copy(alpha = 0.88f),
            center = Offset(w * 0.56f, h * 0.18f),
            radius = 20f,
        )
        drawCircle(
            color = Color(0xFF7C4DFF).copy(alpha = 0.88f),
            center = Offset(w * 0.78f, h * 0.20f),
            radius = 16f,
        )
        drawCircle(
            color = Color(0xFF69F0AE).copy(alpha = 0.82f),
            center = Offset(w * 0.90f, h * 0.30f),
            radius = 15f,
        )

        // Stylized skyline blocks with bright neon windows behind both top and bottom bars
        val barColors = listOf(
            Color(0xFF0E1024),
            Color(0xFF1A1C3C),
            Color(0xFF12142C),
            Color(0xFF21183E),
        )
        val widths = listOf(0.11f, 0.09f, 0.13f, 0.08f, 0.12f, 0.10f, 0.14f, 0.11f, 0.12f)
        val heights = listOf(0.48f, 0.66f, 0.42f, 0.58f, 0.52f, 0.74f, 0.45f, 0.62f, 0.50f)
        var x = 0f
        widths.forEachIndexed { idx, wf ->
            val bw = w * wf
            val bh = h * heights[idx]
            val top = h - bh
            drawRoundRect(
                color = barColors[idx % barColors.size].copy(alpha = 0.82f),
                topLeft = Offset(x, top),
                size = Size(bw * 0.92f, bh),
                cornerRadius = CornerRadius(4f, 4f),
            )
            val glowColor = when (idx % 3) {
                0 -> Color(0xFFFFCA58).copy(alpha = 0.88f)
                1 -> Color(0xFF39D0FF).copy(alpha = 0.88f)
                else -> Color(0xFFFF5E8E).copy(alpha = 0.88f)
            }
            drawRect(
                color = glowColor,
                topLeft = Offset(x + bw * 0.16f, top + bh * 0.16f),
                size = Size(bw * 0.36f, 5f),
            )
            drawRect(
                color = Color.White.copy(alpha = 0.65f),
                topLeft = Offset(x + bw * 0.16f, top + bh * 0.32f),
                size = Size(bw * 0.50f, 4f),
            )
            drawRect(
                color = glowColor.copy(alpha = 0.72f),
                topLeft = Offset(x + bw * 0.20f, top + bh * 0.58f),
                size = Size(bw * 0.40f, 5f),
            )
            x += bw
        }
    }
}
