package org.koitharu.kotatsu.core.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.google.android.material.button.MaterialButton
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import org.koitharu.kotatsu.settings.compose.MiyorareTheme
import kotlin.math.roundToInt

data class MiyorareMenuEntry(
    val title: CharSequence,
    val icon: Drawable? = null,
    val enabled: Boolean = true,
    val checkable: Boolean = false,
    val checked: Boolean = false,
    val onClick: () -> Unit,
)

enum class MiyorarePopupPlacement {
    DROPDOWN_END,
    TOP_END,
}

/**
 * Shared View-system overlay used by Modern popup menus and filter panels.
 * Uses SurfaceStyle glass colors with an opaque-enough fallback so text behind never clashes.
 */
fun Context.createMiyorareOverlayBackground(radiusDp: Float = 28f): Drawable {
    val palette = miyorareViewPaletteFromPreferences()
    val density = resources.displayMetrics.density
    val radius = radiusDp * density
    val surfaceStyleConfig = SurfaceStyleConfig.fromPreferences(this)
    if (palette == null) {
        val darkTheme = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return surfaceStyleConfig.createSurfaceDrawable(
            baseColor = if (darkTheme) Color.parseColor("#1A1A1A") else Color.parseColor("#F5F5F7"),
            cornerRadiusPx = radius,
            darkTheme = darkTheme,
            strokeWidthPx = density.roundToInt().coerceAtLeast(1),
        )
    }
    val light = ColorUtils.calculateLuminance(palette.background) >= 0.5
    val base = if (light) {
        ColorUtils.blendARGB(palette.surfaceContainerHigh, Color.WHITE, 0.10f)
    } else {
        ColorUtils.blendARGB(palette.surfaceContainerHigh, Color.BLACK, 0.16f)
    }
    return surfaceStyleConfig.createSurfaceDrawable(
        baseColor = base,
        cornerRadiusPx = radius,
        darkTheme = !light,
        strokeWidthPx = density.roundToInt().coerceAtLeast(1),
        accentColor = palette.primary,
    )
}

fun View.showMiyorareGlassMenu(
    entries: List<MiyorareMenuEntry>,
    placement: MiyorarePopupPlacement = MiyorarePopupPlacement.DROPDOWN_END,
    onDismiss: (() -> Unit)? = null,
) {
    if (entries.isEmpty()) return
    val palette = context.miyorareViewPaletteFromPreferences()
    val density = resources.displayMetrics.density
    fun dp(value: Int) = (value * density).roundToInt()
    val cornerRadiusDp = 28f
    val cornerRadiusPx = cornerRadiusDp * density
    val light = palette?.let { ColorUtils.calculateLuminance(it.background) >= 0.5 }
        ?: ((resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) !=
            android.content.res.Configuration.UI_MODE_NIGHT_YES)
    val isDark = !light
    val baseColorInt = if (palette == null) {
        if (isDark) Color.parseColor("#1A1A1A") else Color.parseColor("#F5F5F7")
    } else if (light) {
        ColorUtils.blendARGB(palette.surfaceContainerHigh, Color.WHITE, 0.10f)
    } else {
        ColorUtils.blendARGB(palette.surfaceContainerHigh, Color.BLACK, 0.16f)
    }
    val accentColorInt = palette?.primary ?: if (isDark) Color.WHITE else Color.BLACK
    val contentColor = palette?.onSurface ?: if (light) Color.BLACK else Color.WHITE
    val mutedColor = palette?.onSurfaceVariant ?: ColorUtils.setAlphaComponent(contentColor, 170)
    val selectedColor = palette?.primary ?: contentColor

    val popupHazeState = HazeState()
    val backdropImageState = mutableStateOf<ImageBitmap?>(null)
    var backdropBitmap: Bitmap? = null

    val fill = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), dp(10), dp(8), dp(10))
    }

    entries.forEach { entry ->
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(54)
            setPadding(dp(10), 0, dp(10), 0)
            isEnabled = entry.enabled
            alpha = if (entry.enabled) 1f else 0.48f
            isClickable = entry.enabled
            isFocusable = entry.enabled
        }
        entry.icon?.let { source ->
            val icon = source.constantState?.newDrawable()?.mutate() ?: source.mutate()
            DrawableCompat.setTint(icon, if (entry.checked) selectedColor else mutedColor)
            val button = MaterialButton(context).apply {
                iconTint = ColorStateList.valueOf(if (entry.checked) selectedColor else mutedColor)
                setIcon(icon)
                iconSize = dp(24)
                minimumWidth = dp(38)
                minimumHeight = dp(38)
                setPadding(0, 0, 0, 0)
                backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
                isClickable = false
                isFocusable = false
            }
            row.addView(button, LinearLayout.LayoutParams(dp(42), dp(42)))
        }
        val title = TextView(context).apply {
            text = entry.title
            textSize = 18f
            setTextColor(if (entry.checked) selectedColor else contentColor)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
            maxLines = 2
        }
        row.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        if (entry.checkable) {
            val check = TextView(context).apply {
                text = if (entry.checked) "✓" else "○"
                textSize = if (entry.checked) 22f else 20f
                setTextColor(if (entry.checked) selectedColor else mutedColor)
                gravity = Gravity.CENTER
            }
            row.addView(check, LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.MATCH_PARENT))
        }
        fill.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    val maxWidth = minOf((resources.displayMetrics.widthPixels * 0.82f).roundToInt(), dp(360))
    val scroll = ScrollView(context).apply {
        isFillViewport = false
        clipToPadding = false
        addView(fill, ViewGroup.LayoutParams(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    val backdropView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            MiyorareTheme {
                CompositionLocalProvider(LocalHazeState provides popupHazeState) {
                    val surfaceConfig = LocalSurfaceStyleConfig.current
                    val profile = surfaceConfig.entireUi
                    val shape = RoundedCornerShape(cornerRadiusDp.dp)
                    val baseColor = ComposeColor(baseColorInt)
                    val accentColor = ComposeColor(accentColorInt)
                    val captured = backdropImageState.value
                    val useLiveHaze = profile.isGlass && captured != null

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(shape),
                    ) {
                        if (useLiveHaze && captured != null) {
                            Image(
                                bitmap = captured,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .matchParentSize()
                                    .hazeSource(state = popupHazeState),
                            )
                        }
                        val surfaceModifier = if (useLiveHaze) {
                            Modifier
                                .matchParentSize()
                                .clip(shape)
                                .surfaceStyleFinish(
                                    config = surfaceConfig,
                                    baseColor = baseColor,
                                    shape = shape,
                                    darkTheme = isDark,
                                    accent = accentColor,
                                    isFloatingNavBar = false,
                                    minSolidAlpha = 0.82f,
                                    hazeState = popupHazeState,
                                )
                        } else {
                            val fallbackColor = when {
                                profile.isLuminousGlass -> luminousGlassTintColor(
                                    profile = profile,
                                    accent = accentColor,
                                    darkTheme = isDark,
                                    forLiveHaze = false,
                                ).let { it.copy(alpha = it.alpha.coerceAtLeast(0.84f)) }
                                profile.isLiquidGlass -> smokedGlassBaseColor(
                                    baseColor = baseColor,
                                    accent = accentColor,
                                    darkTheme = isDark,
                                ).copy(alpha = profile.glassTintAlpha(darkTheme = isDark).coerceAtLeast(0.84f))
                                else -> baseColor.copy(alpha = profile.solidAlpha(minSolidAlpha = 0.90f))
                            }
                            val fallbackBorder = if (profile.isLuminousGlass) {
                                Modifier.border(
                                    width = 0.8.dp,
                                    brush = luminousGlassRimBrush(accentColor),
                                    shape = shape,
                                )
                            } else {
                                Modifier
                            }
                            Modifier
                                .matchParentSize()
                                .clip(shape)
                                .background(fallbackColor, shape)
                                .then(fallbackBorder)
                        }
                        Box(modifier = surfaceModifier)
                    }
                }
            }
        }
    }

    // Propagate tree owners from anchor view so ComposeView initializes inside PopupWindow.
    val container = FrameLayout(context).apply {
        findViewTreeLifecycleOwner()?.let { setViewTreeLifecycleOwner(it) }
        findViewTreeViewModelStoreOwner()?.let { setViewTreeViewModelStoreOwner(it) }
        findViewTreeSavedStateRegistryOwner()?.let { setViewTreeSavedStateRegistryOwner(it) }
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
            }
        }
        clipToOutline = true
        addView(
            backdropView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        addView(
            scroll,
            FrameLayout.LayoutParams(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    val popup = PopupWindow(container, maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
        setBackgroundDrawable(null)
        isOutsideTouchable = true
        elevation = dp(12).toFloat()
        setOnDismissListener {
            backdropBitmap?.recycle()
            backdropBitmap = null
            onDismiss?.invoke()
        }
    }

    // Re-bind click dismissal now that PopupWindow exists.
    for (index in 0 until fill.childCount) {
        val row = fill.getChildAt(index)
        val entry = entries[index]
        row.setOnClickListener {
            if (!entry.enabled) return@setOnClickListener
            popup.dismiss()
            entry.onClick()
        }
    }

    val anchorRoot = rootView
    when (placement) {
        MiyorarePopupPlacement.DROPDOWN_END -> popup.showAsDropDown(this, width - maxWidth, dp(6), Gravity.NO_GRAVITY)
        MiyorarePopupPlacement.TOP_END -> popup.showAtLocation(
            anchorRoot,
            Gravity.TOP or Gravity.END,
            dp(20),
            dp(72),
        )
    }

    // Capture the underlying window region once the popup is laid out for real-time Haze blur.
    val config = SurfaceStyleConfig.fromPreferences(context)
    if (config.entireUi.isGlass) {
        container.doOnLayout { view ->
            val w = view.width
            val h = view.height
            if (w <= 0 || h <= 0 || !anchorRoot.isLaidOut) return@doOnLayout
            val scale = 0.25f
            val bmpW = (w * scale).roundToInt().coerceAtLeast(1)
            val bmpH = (h * scale).roundToInt().coerceAtLeast(1)
            val popupLoc = IntArray(2)
            val rootLoc = IntArray(2)
            view.getLocationOnScreen(popupLoc)
            anchorRoot.getLocationOnScreen(rootLoc)
            val dx = (popupLoc[0] - rootLoc[0]).toFloat()
            val dy = (popupLoc[1] - rootLoc[1]).toFloat()
            runCatching {
                val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.scale(scale, scale)
                canvas.translate(-dx, -dy)
                anchorRoot.draw(canvas)
                backdropBitmap?.recycle()
                backdropBitmap = bmp
                backdropImageState.value = bmp.asImageBitmap()
            }
        }
    }
}

