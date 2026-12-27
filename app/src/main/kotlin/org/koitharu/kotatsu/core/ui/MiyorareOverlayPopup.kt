package org.koitharu.kotatsu.core.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import com.google.android.material.button.MaterialButton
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
 * Static color math only: no runtime blur or continuously running shader.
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
    val light = palette?.let { ColorUtils.calculateLuminance(it.background) >= 0.5 } ?: false
    val contentColor = palette?.onSurface ?: if (light) Color.BLACK else Color.WHITE
    val mutedColor = palette?.onSurfaceVariant ?: ColorUtils.setAlphaComponent(contentColor, 170)
    val selectedColor = palette?.primary ?: contentColor
    val fill = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(6), dp(6), dp(6), dp(6))
        background = context.createMiyorareOverlayBackground(radiusDp = 17f)
    }

    entries.forEach { entry ->
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(42)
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
                iconSize = dp(19)
                minimumWidth = dp(24)
                minimumHeight = dp(24)
                setPadding(0, 0, 0, 0)
                insetTop = 0
                insetBottom = 0
                backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
                isClickable = false
                isFocusable = false
            }
            row.addView(button, LinearLayout.LayoutParams(dp(24), dp(24)))
        }
        val title = TextView(context).apply {
            text = entry.title
            textSize = 13.5f
            setTextColor(if (entry.checked) selectedColor else contentColor)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(if (entry.icon != null) dp(10) else dp(2), 0, dp(6), 0)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        row.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (entry.checkable) {
            val check = TextView(context).apply {
                text = if (entry.checked) "✓" else "○"
                textSize = if (entry.checked) 15f else 14f
                setTextColor(if (entry.checked) selectedColor else mutedColor)
                gravity = Gravity.CENTER
            }
            row.addView(check, LinearLayout.LayoutParams(dp(22), ViewGroup.LayoutParams.MATCH_PARENT))
        }
        fill.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    val maxWidth = minOf((resources.displayMetrics.widthPixels * 0.58f).roundToInt(), dp(220))
    fill.measure(
        View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
    )
    val popupWidth = fill.measuredWidth.coerceIn(dp(180).coerceAtMost(maxWidth), maxWidth)
    val scroll = ScrollView(context).apply {
        isFillViewport = false
        clipToPadding = false
        addView(fill, ViewGroup.LayoutParams(popupWidth, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    val popup = PopupWindow(scroll, popupWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
        setBackgroundDrawable(null)
        isOutsideTouchable = true
        elevation = 0f
        setOnDismissListener { onDismiss?.invoke() }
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

    when (placement) {
        MiyorarePopupPlacement.DROPDOWN_END -> popup.showAsDropDown(this, width - popupWidth, dp(4), Gravity.NO_GRAVITY)
        MiyorarePopupPlacement.TOP_END -> {
            val statusBarTop = androidx.core.view.ViewCompat.getRootWindowInsets(this)
                ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top ?: 0
            val actionBarHeight = android.util.TypedValue().let { tv ->
                if (context.theme.resolveAttribute(android.R.attr.actionBarSize, tv, true)) {
                    android.util.TypedValue.complexToDimensionPixelSize(tv.data, resources.displayMetrics)
                } else {
                    dp(56)
                }
            }
            popup.showAtLocation(
                rootView,
                Gravity.TOP or Gravity.END,
                dp(10),
                statusBarTop + actionBarHeight,
            )
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            val config = SurfaceStyleConfig.fromPreferences(context)
            if (config.isEntireUiActive && config.entireUi.isGlass) {
                val container = popup.contentView.rootView
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                val params = container.layoutParams as? WindowManager.LayoutParams
                if (wm != null && params != null) {
                    params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                    params.blurBehindRadius = dp(24)
                    wm.updateViewLayout(container, params)
                }
            }
        }
    }
}
