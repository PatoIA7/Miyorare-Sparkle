package org.koitharu.kotatsu.core.ui.widgets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.text.Selection
import android.text.Spannable
import android.text.SpannableString
import android.util.AttributeSet
import android.view.ActionMode
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.PointerIcon
import androidx.annotation.AttrRes
import androidx.core.content.getSystemService
import androidx.core.view.PointerIconCompat
import com.google.android.material.textview.MaterialTextView
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.applyNormalTextColors

class SelectableTextView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	@AttrRes defStyleAttr: Int = android.R.attr.textViewStyle,
) : MaterialTextView(context, attrs, defStyleAttr) {

	/**
	 * When enabled, long-pressing selects the word at the touch position and opens a floating
	 * Copy / Select All / Share / Translate toolbar without triggering Android's oversized
	 * [android.widget.Magnifier] bubble over the text.
	 */
	var disableMagnifier: Boolean = false

	private var lastTouchX: Float = 0f
	private var lastTouchY: Float = 0f
	private var suppressMagnifierDrag: Boolean = false
	private var activeActionMode: ActionMode? = null

	init {
		if (attrs != null) applyNormalTextColors(attrs)
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
			pointerIcon = PointerIcon.getSystemIcon(context, PointerIconCompat.TYPE_TEXT)
		}
	}

	override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
		fixSelectionRange()
		if (event != null && event.actionMasked == MotionEvent.ACTION_DOWN) {
			lastTouchX = event.x
			lastTouchY = event.y
			suppressMagnifierDrag = false
		}
		return super.dispatchTouchEvent(event)
	}

	override fun onTouchEvent(event: MotionEvent): Boolean {
		if (disableMagnifier && suppressMagnifierDrag) {
			when (event.actionMasked) {
				MotionEvent.ACTION_MOVE -> return true
				MotionEvent.ACTION_UP,
				MotionEvent.ACTION_CANCEL,
				-> {
					suppressMagnifierDrag = false
					parent?.requestDisallowInterceptTouchEvent(false)
					return true
				}
			}
		}
		return super.onTouchEvent(event)
	}

	override fun performLongClick(): Boolean {
		if (!disableMagnifier || !isTextSelectable) {
			return super.performLongClick()
		}
		val rawText = text
		if (rawText.isNullOrEmpty() || layout == null) {
			return super.performLongClick()
		}
		val spannable = ensureSpannable() ?: return super.performLongClick()
		val offset = getOffsetForPosition(lastTouchX, lastTouchY).coerceIn(0, spannable.length)
		val (start, end) = findWordBounds(spannable, offset)
		if (start >= end) {
			return super.performLongClick()
		}
		suppressMagnifierDrag = true
		parent?.requestDisallowInterceptTouchEvent(true)
		requestFocus()
		Selection.setSelection(spannable, start, end)
		performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
		activeActionMode?.finish()
		activeActionMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
			startActionMode(FloatingSelectionCallback(), ActionMode.TYPE_FLOATING)
		} else {
			startActionMode(FloatingSelectionCallback())
		}
		return true
	}

	override fun cancelLongPress() {
		suppressMagnifierDrag = false
		super.cancelLongPress()
	}

	override fun onDetachedFromWindow() {
		activeActionMode?.finish()
		activeActionMode = null
		suppressMagnifierDrag = false
		super.onDetachedFromWindow()
	}

	// https://stackoverflow.com/questions/22810147/error-when-selecting-text-from-textview-java-lang-indexoutofboundsexception-se
	private fun fixSelectionRange() {
		if (selectionStart < 0 || selectionEnd < 0) {
			val spannableText = text as? Spannable ?: return
			Selection.setSelection(spannableText, spannableText.length)
		}
	}

	private fun ensureSpannable(): Spannable? {
		val current = text ?: return null
		if (current is Spannable) return current
		val spannable = SpannableString(current)
		setText(spannable, BufferType.SPANNABLE)
		return text as? Spannable
	}

	private fun findWordBounds(text: CharSequence, offset: Int): Pair<Int, Int> {
		if (text.isEmpty()) return 0 to 0
		val clamped = offset.coerceIn(0, text.length - 1)
		fun isWordChar(c: Char): Boolean = Character.isLetterOrDigit(c) || c == '_' || c == '\'' || c == '’'
		if (!isWordChar(text[clamped])) {
			val prev = (clamped - 1).coerceAtLeast(0)
			if (!isWordChar(text[prev])) {
				return clamped to (clamped + 1).coerceAtMost(text.length)
			}
		}
		var start = if (isWordChar(text[clamped])) clamped else (clamped - 1).coerceAtLeast(0)
		var end = start
		while (start > 0 && isWordChar(text[start - 1])) start--
		while (end < text.length && isWordChar(text[end])) end++
		return start to end
	}

	private fun getSelectedText(): String {
		val s = selectionStart.coerceAtLeast(0)
		val e = selectionEnd.coerceAtLeast(0)
		val start = minOf(s, e)
		val end = maxOf(s, e)
		return if (end > start && end <= text.length) {
			text.subSequence(start, end).toString()
		} else {
			""
		}
	}

	override fun scrollTo(x: Int, y: Int) {
		super.scrollTo(0, 0)
	}

	fun selectAll() {
		val spannableText = text as? Spannable ?: return
		Selection.selectAll(spannableText)
	}

	fun clearSelection() {
		(text as? Spannable)?.let { Selection.removeSelection(it) }
		activeActionMode?.finish()
		activeActionMode = null
		clearFocus()
	}

	private inner class FloatingSelectionCallback : ActionMode.Callback2() {

		override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
			menu.add(Menu.NONE, android.R.id.copy, 0, android.R.string.copy)
				.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
			menu.add(Menu.NONE, android.R.id.selectAll, 1, android.R.string.selectAll)
				.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
			menu.add(Menu.NONE, android.R.id.shareText, 2, R.string.share)
				.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
				val processTextIntent = Intent(Intent.ACTION_PROCESS_TEXT)
					.setType("text/plain")
					.putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
				val pm = context.packageManager
				val resolveInfos = pm.queryIntentActivities(processTextIntent, 0)
				resolveInfos.forEachIndexed { index, info ->
					val intent = Intent(processTextIntent)
						.setClassName(info.activityInfo.packageName, info.activityInfo.name)
					menu.add(Menu.CATEGORY_ALTERNATIVE, MENU_ID_PROCESS_TEXT_BASE + index, 10 + index, info.loadLabel(pm))
						.setIntent(intent)
						.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
				}
			}
			return true
		}

		override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

		override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
			val selected = getSelectedText()
			when (item.itemId) {
				android.R.id.copy -> {
					if (selected.isNotEmpty()) {
						val clipboard = context.getSystemService<ClipboardManager>()
						clipboard?.setPrimaryClip(ClipData.newPlainText(null, selected))
					}
					mode.finish()
					return true
				}

				android.R.id.selectAll -> {
					selectAll()
					if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
						mode.invalidateContentRect()
					}
					return true
				}

				android.R.id.shareText -> {
					if (selected.isNotEmpty()) {
						val intent = Intent(Intent.ACTION_SEND)
							.setType("text/plain")
							.putExtra(Intent.EXTRA_TEXT, selected)
						context.startActivity(Intent.createChooser(intent, context.getString(R.string.share)))
					}
					mode.finish()
					return true
				}

				else -> {
					val itemIntent = item.intent
					if (itemIntent != null && selected.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
						itemIntent.putExtra(Intent.EXTRA_PROCESS_TEXT, selected)
						runCatching { context.startActivity(itemIntent) }
						mode.finish()
						return true
					}
				}
			}
			return false
		}

		override fun onDestroyActionMode(mode: ActionMode) {
			if (activeActionMode === mode) {
				activeActionMode = null
			}
		}

		override fun onGetContentRect(mode: ActionMode, view: android.view.View, outRect: Rect) {
			val textLayout = layout
			if (textLayout == null) {
				super.onGetContentRect(mode, view, outRect)
				return
			}
			val s = selectionStart.coerceIn(0, text.length)
			val e = selectionEnd.coerceIn(0, text.length)
			val start = minOf(s, e)
			val end = maxOf(s, e)
			val startLine = textLayout.getLineForOffset(start)
			val endLine = textLayout.getLineForOffset(end)
			val left = if (startLine == endLine) {
				textLayout.getPrimaryHorizontal(start).toInt()
			} else {
				0
			}
			val right = if (startLine == endLine) {
				textLayout.getPrimaryHorizontal(end).toInt()
			} else {
				width
			}
			val padLeft = totalPaddingLeft
			val padTop = totalPaddingTop
			outRect.set(
				padLeft + minOf(left, right),
				padTop + textLayout.getLineTop(startLine),
				padLeft + maxOf(left, right),
				padTop + textLayout.getLineBottom(endLine),
			)
		}
	}

	private companion object {
		const val MENU_ID_PROCESS_TEXT_BASE = 10000
	}
}
