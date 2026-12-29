package org.koitharu.kotatsu.details.ui.scrobbling

import android.annotation.SuppressLint
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.widget.PopupMenu
import androidx.core.graphics.ColorUtils
import androidx.core.text.method.LinkMovementMethodCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.activityViewModels
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.nav.AppRouter
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.ui.SurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.createSurfaceDrawable
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.core.ui.sheet.BaseAdaptiveSheet
import org.koitharu.kotatsu.core.ui.widgets.SelectableTextView
import org.koitharu.kotatsu.core.ui.widgets.StarRatingView
import org.koitharu.kotatsu.core.util.ext.adjustPopupMenuIcons
import org.koitharu.kotatsu.core.util.ext.consume
import org.koitharu.kotatsu.core.util.ext.copyToClipboard
import org.koitharu.kotatsu.core.util.ext.getDisplayMessage
import org.koitharu.kotatsu.core.util.ext.getThemeColor
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.core.util.ext.sanitize
import org.koitharu.kotatsu.core.util.ext.setOptionalIconsVisibleCompat
import org.koitharu.kotatsu.databinding.ItemScrobblingCardBinding
import org.koitharu.kotatsu.databinding.SheetScrobblingBinding
import org.koitharu.kotatsu.details.ui.DetailsViewModel
import org.koitharu.kotatsu.details.ui.TrackerVolumeUiState
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblerService
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblingInfo
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblingStatus
import kotlin.math.abs
import com.google.android.material.R as materialR

@AndroidEntryPoint
class ScrobblingInfoSheet : BaseAdaptiveSheet<SheetScrobblingBinding>() {

	private val viewModel by activityViewModels<DetailsViewModel>()
	private var initialScrobblerIndex: Int = -1

	private val cardHolders = LinkedHashMap<ScrobblerService, TrackerCardHolder>()
	private var currentScrobblings: List<ScrobblingInfo> = emptyList()
	private var originalWindowCallback: Window.Callback? = null

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		initialScrobblerIndex = arguments?.getInt(AppRouter.KEY_INDEX, -1) ?: -1
	}

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?): SheetScrobblingBinding {
		return SheetScrobblingBinding.inflate(inflater, container, false)
	}

	override fun onViewBindingCreated(binding: SheetScrobblingBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		installOutsideTapSelectionDismiss()
		viewModel.scrobblingInfo.observe(viewLifecycleOwner, ::onScrobblingInfoChanged)
		viewModel.primaryScrobblerId.observe(viewLifecycleOwner) {
			if (currentScrobblings.isNotEmpty()) {
				renderCards(binding, currentScrobblings)
			}
		}
		viewModel.trackerVolume.observe(viewLifecycleOwner) { state ->
			cardHolders[ScrobblerService.MANGAUPDATES]?.bindMangaUpdatesVolume(state)
		}
		viewModel.onError.observeEvent(viewLifecycleOwner) {
			Toast.makeText(binding.root.context, it.getDisplayMessage(binding.root.resources), Toast.LENGTH_SHORT)
				.show()
		}
		binding.buttonAddTracker.setOnClickListener(::onAddTrackerClick)
	}

	override fun onDestroyView() {
		restoreWindowCallback()
		viewModel.clearTrackerVolume()
		cardHolders.clear()
		super.onDestroyView()
	}

	private fun installOutsideTapSelectionDismiss() {
		val window = dialog?.window ?: return
		val current = window.callback ?: return
		originalWindowCallback = current
		window.callback = object : Window.Callback by current {
			private val hitRect = Rect()

			override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
				if (event != null && event.actionMasked == MotionEvent.ACTION_DOWN) {
					val rawX = event.rawX.toInt()
					val rawY = event.rawY.toInt()
					for (holder in cardHolders.values) {
						val tv = holder.binding.textViewDescription
						if (!tv.isVisible || (!tv.hasSelection() && !tv.hasFocus())) continue
						if (tv.getGlobalVisibleRect(hitRect) && !hitRect.contains(rawX, rawY)) {
							tv.clearSelection()
						}
					}
				}
				return current.dispatchTouchEvent(event)
			}
		}
	}

	private fun restoreWindowCallback() {
		originalWindowCallback?.let { dialog?.window?.callback = it }
		originalWindowCallback = null
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		viewBinding?.root?.updatePadding(
			bottom = insets.getInsets(typeMask).bottom,
		)
		return insets.consume(v, typeMask, bottom = true)
	}

	private fun onScrobblingInfoChanged(scrobblings: List<ScrobblingInfo>) {
		currentScrobblings = scrobblings
		if (scrobblings.isEmpty()) {
			dismissAllowingStateLoss()
			return
		}
		val binding = viewBinding ?: return
		renderCards(binding, scrobblings)
		val unlinked = viewModel.availableUnlinkedScrobblers(scrobblings)
		binding.buttonAddTracker.isVisible = unlinked.isNotEmpty()
	}

	private fun renderCards(binding: SheetScrobblingBinding, scrobblings: List<ScrobblingInfo>) {
		val container = binding.containerTrackers
		val inflater = LayoutInflater.from(container.context)
		val activeServices = scrobblings.mapTo(HashSet()) { it.scrobbler }
		val primaryId = viewModel.primaryScrobblerId.value ?: scrobblings.firstOrNull()?.scrobbler?.id

		// Remove holders for trackers that were unlinked.
		val iterator = cardHolders.entries.iterator()
		while (iterator.hasNext()) {
			val entry = iterator.next()
			if (entry.key !in activeServices) {
				container.removeView(entry.value.binding.root)
				entry.value.release()
				iterator.remove()
			}
		}

		// Ensure each active tracker has a holder in the exact display order (primary first).
		scrobblings.forEachIndexed { position, info ->
			val holder = cardHolders.getOrPut(info.scrobbler) {
				val cardBinding = ItemScrobblingCardBinding.inflate(inflater, container, false)
				TrackerCardHolder(cardBinding, info.scrobbler)
			}
			val currentIndex = container.indexOfChild(holder.binding.root)
			if (currentIndex == -1) {
				container.addView(holder.binding.root, position.coerceAtMost(container.childCount))
			} else if (currentIndex != position) {
				container.removeViewAt(currentIndex)
				container.addView(holder.binding.root, position.coerceAtMost(container.childCount))
			}
			val isPrimary = info.scrobbler.id == primaryId || (primaryId == null && position == 0)
			holder.bind(info, isPrimary, scrobblings.size > 1)
		}
	}

	private fun onAddTrackerClick(anchor: View) {
		val manga = viewModel.manga.value ?: return
		val unlinked = viewModel.availableUnlinkedScrobblers(currentScrobblings)
		if (unlinked.isEmpty()) return
		if (unlinked.size == 1) {
			activity?.router?.showScrobblingSelectorSheet(manga, unlinked.first())
			dismiss()
			return
		}
		PopupMenu(anchor.context, anchor).apply {
			unlinked.forEachIndexed { index, service ->
				menu.add(0, index, index, service.titleResId).setIcon(service.iconResId)
			}
			setForceShowIcon(true)
			menu.setOptionalIconsVisibleCompat(true)
			menu.adjustPopupMenuIcons(anchor.resources)
			setOnMenuItemClickListener { item ->
				val selected = unlinked.getOrNull(item.itemId) ?: return@setOnMenuItemClickListener false
				activity?.router?.showScrobblingSelectorSheet(manga, selected)
				dismiss()
				true
			}
			show()
		}
	}

	private fun showChapterEditor(
		initialChapter: Int,
		totalChapters: Int,
		onConfirmed: (Int) -> Unit,
	) {
		val input = EditText(requireContext()).apply {
			inputType = InputType.TYPE_CLASS_NUMBER
			setText(initialChapter.toString())
			selectAll()
		}
		val dialog = buildAlertDialog(requireContext()) {
			setTitle(
				if (totalChapters > 0) {
					"${getString(R.string.chapters_read)} (0–$totalChapters)"
				} else {
					getString(R.string.chapters_read)
				},
			)
			setView(input)
			setPositiveButton(android.R.string.ok, null)
			setNegativeButton(android.R.string.cancel, null)
		}
		dialog.setOnShowListener {
			dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
				val value = input.text.toString().toIntOrNull()?.takeIf { it >= 0 }
				if (value == null) {
					input.error = getString(R.string.chapter_number_invalid)
				} else {
					val clamped = if (totalChapters > 0) value.coerceAtMost(totalChapters) else value
					onConfirmed(clamped)
					dialog.dismiss()
				}
			}
		}
		dialog.show()
	}

	private fun showVolumeEditor(volume: Int) {
		val input = EditText(requireContext()).apply {
			inputType = InputType.TYPE_CLASS_NUMBER
			setText(volume.toString())
			selectAll()
		}
		val dialog = buildAlertDialog(requireContext()) {
			setTitle(R.string.mangaupdates_volume_edit)
			setView(input)
			setPositiveButton(android.R.string.ok, null)
			setNegativeButton(android.R.string.cancel, null)
		}
		dialog.setOnShowListener {
			dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
				val value = input.text.toString().toIntOrNull()?.takeIf { it >= 0 }
				if (value == null) {
					input.error = getString(R.string.mangaupdates_volume_invalid)
				} else {
					viewModel.updateTrackerVolume(value)
					dialog.dismiss()
				}
			}
		}
		dialog.show()
	}

	private fun formatRating(stars: Float): String {
		return if (stars <= 0f) "–" else "%.1f".format(stars)
	}

	private fun formatChapterProgress(chapter: Int, totalChapters: Int): String {
		return if (totalChapters > 0) "$chapter / $totalChapters" else "$chapter"
	}

	private inner class TrackerCardHolder(
		val binding: ItemScrobblingCardBinding,
		private val service: ScrobblerService,
	) {
		private var boundInfo: ScrobblingInfo? = null
		private var draftRatingStars: Float = 0f
		private var draftStatus: ScrobblingStatus? = null
		private var draftChapter: Int = 0
		private var isBinding = false
		private var isDescriptionExpanded = false
		private var boundAltTitles: List<String> = emptyList()
		private var menu: PopupMenu? = null

		init {
			buildStatusChips()
			val copyIconTint = ColorStateList.valueOf(
				binding.root.context.getThemeColor(materialR.attr.colorOnSurface),
			)
			binding.buttonCopyTitle.iconTint = copyIconTint
			binding.buttonCopyTitle.setOnClickListener {
				val title = boundInfo?.title?.trim().orEmpty()
				if (title.isNotEmpty()) {
					copyTitleToClipboard(title, R.string.tracker_copy_title)
				}
			}
			binding.textViewDescription.disableMagnifier = true
			binding.textViewDescription.movementMethod = LinkMovementMethodCompat.getInstance()
			val accentColor = binding.root.context.getThemeColor(androidx.appcompat.R.attr.colorPrimary)
			binding.textViewDescription.highlightColor = ColorUtils.setAlphaComponent(accentColor, HIGHLIGHT_ALPHA)
			@SuppressLint("ClickableViewAccessibility")
			binding.textViewDescription.setOnTouchListener { v, event ->
				val tv = v as? SelectableTextView
				when (event.actionMasked) {
					MotionEvent.ACTION_DOWN,
					MotionEvent.ACTION_MOVE,
					-> {
						if (tv?.hasSelection() == true) {
							v.parent?.requestDisallowInterceptTouchEvent(true)
						}
					}

					MotionEvent.ACTION_UP,
					MotionEvent.ACTION_CANCEL,
					-> {
						if (tv?.hasSelection() != true) {
							v.parent?.requestDisallowInterceptTouchEvent(false)
						}
					}
				}
				false
			}
			binding.textViewDescription.setOnClickListener {
				if (binding.textViewDescription.hasSelection()) {
					binding.textViewDescription.clearSelection()
					return@setOnClickListener
				}
				isDescriptionExpanded = !isDescriptionExpanded
				binding.textViewDescription.maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else DESCRIPTION_COLLAPSED_LINES
			}
			binding.ratingBar.onRatingChangeListener = { stars ->
				if (!isBinding) {
					draftRatingStars = stars
					binding.textViewRatingValue.text = formatRating(stars)
					updateSaveButtonState()
				}
			}
			binding.buttonChapterMinus.setOnClickListener {
				if (draftChapter > 0) {
					draftChapter -= 1
					updateChapterDisplay()
					updateSaveButtonState()
				}
			}
			binding.buttonChapterPlus.setOnClickListener {
				val total = boundInfo?.totalChapters ?: 0
				if (total <= 0 || draftChapter < total) {
					draftChapter += 1
					updateChapterDisplay()
					updateSaveButtonState()
				}
			}
			binding.textViewChapterProgress.setOnClickListener {
				val total = boundInfo?.totalChapters ?: 0
				showChapterEditor(draftChapter, total) { updated ->
					draftChapter = updated
					updateChapterDisplay()
					updateSaveButtonState()
				}
			}
			binding.buttonPin.setOnClickListener {
				viewModel.setPrimaryScrobbler(service)
			}
			binding.buttonSave.setOnClickListener {
				val info = boundInfo ?: return@setOnClickListener
				viewModel.updateScrobbling(
					service = info.scrobbler,
					rating = (draftRatingStars / StarRatingView.MAX_RATING).coerceIn(0f, 1f),
					status = draftStatus,
					chapter = draftChapter,
				)
				Toast.makeText(binding.root.context, R.string.tracker_changes_saved, Toast.LENGTH_SHORT).show()
			}
			binding.buttonMangaupdatesVolume.setOnClickListener {
				val state = viewModel.trackerVolume.value
				if (state.isError || state.volume == null) {
					viewModel.requestTrackerVolume(force = true)
				} else {
					showVolumeEditor(state.volume)
				}
			}
			binding.imageViewCover.setOnClickListener { v ->
				val url = boundInfo?.coverUrl ?: return@setOnClickListener
				router.openImage(url = url, source = null, anchor = v)
			}
			menu = PopupMenu(binding.root.context, binding.buttonMenu).apply {
				inflate(R.menu.opt_scrobbling)
				setForceShowIcon(true)
				this.menu.setOptionalIconsVisibleCompat(true)
				this.menu.adjustPopupMenuIcons(binding.root.resources)
				setOnMenuItemClickListener { item -> onMenuItemClick(item.itemId) }
			}
			binding.buttonMenu.setOnClickListener { menu?.show() }
		}

		fun bind(info: ScrobblingInfo, isPrimary: Boolean, showPinToggle: Boolean) {
			val previous = boundInfo
			val hasPendingEdits = previous != null && hasChanges(previous)
			boundInfo = info

			applyCardSurface(isPrimary)

			val mangaUpdates = info.scrobbler == ScrobblerService.MANGAUPDATES
			binding.textViewService.setText(info.scrobbler.titleResId)
			binding.imageViewLogo.contentDescription = getString(info.scrobbler.titleResId)
			binding.imageViewLogo.setImageResource(info.scrobbler.iconResId)
			binding.imageViewCover.setImageAsync(info.coverUrl)

			binding.textViewPrimaryBadge.isVisible = isPrimary && showPinToggle
			binding.buttonPin.isVisible = showPinToggle
			binding.buttonPin.setIconResource(if (isPrimary) R.drawable.ic_pin else R.drawable.ic_unpin)
			binding.buttonPin.isEnabled = !isPrimary
			binding.buttonPin.alpha = if (isPrimary) 0.9f else 1f

			binding.textViewTitle.text = info.title
			binding.buttonCopyTitle.isVisible = info.title.isNotBlank()
			val altTitles = info.altTitles
				.map { it.trim() }
				.filter { it.isNotEmpty() && !it.equals(info.title, ignoreCase = true) }
				.distinct()
			bindAltTitleChips(altTitles)

			val desc = info.description?.sanitize()
			binding.textViewDescription.isVisible = !desc.isNullOrBlank()
			binding.textViewDescription.text = desc

			binding.chipGroupStatus.findViewById<Chip>(ScrobblingStatus.RE_READING.ordinal + 1)?.isVisible = !mangaUpdates
			binding.buttonMangaupdatesVolume.isVisible = mangaUpdates && viewModel.trackerVolume.value.isRequested
			if (mangaUpdates) {
				viewModel.requestTrackerVolume()
			}

			if (!hasPendingEdits) {
				draftRatingStars = info.rating * StarRatingView.MAX_RATING
				draftStatus = info.status
				draftChapter = info.chapter
				isBinding = true
				binding.ratingBar.rating = draftRatingStars
				binding.textViewRatingValue.text = formatRating(draftRatingStars)
				val statusId = draftStatus?.let { it.ordinal + 1 }
				if (statusId != null) {
					binding.chipGroupStatus.check(statusId)
				} else {
					binding.chipGroupStatus.clearCheck()
				}
				isBinding = false
			}
			updateChapterDisplay()
			updateSaveButtonState()
		}

		fun bindMangaUpdatesVolume(state: TrackerVolumeUiState) {
			binding.buttonMangaupdatesVolume.isVisible = state.isRequested && service == ScrobblerService.MANGAUPDATES
			binding.buttonMangaupdatesVolume.isEnabled = !state.isLoading
			binding.buttonMangaupdatesVolume.text = when {
				state.isError -> getString(R.string.mangaupdates_volume_unavailable)
				state.volume != null -> getString(R.string.mangaupdates_volume, state.volume)
				else -> getString(R.string.mangaupdates_volume_edit)
			}
		}

		fun release() {
			menu = null
		}

		private fun applyCardSurface(isPrimary: Boolean) {
			val context = binding.root.context
			val density = context.resources.displayMetrics.density
			val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
				Configuration.UI_MODE_NIGHT_YES
			val baseColor = context.getThemeColor(materialR.attr.colorSurfaceContainerHigh)
			val accentColor = if (isPrimary) {
				context.getThemeColor(androidx.appcompat.R.attr.colorPrimary)
			} else {
				android.graphics.Color.TRANSPARENT
			}
			val strokePx = if (isPrimary) (1.5f * density).toInt().coerceAtLeast(1) else (1f * density).toInt().coerceAtLeast(1)
			val surfaceConfig = SurfaceStyleConfig.fromPreferences(context)
			binding.cardRoot.background = surfaceConfig.createSurfaceDrawable(
				baseColor = baseColor,
				cornerRadiusPx = 18f * density,
				darkTheme = isDark,
				strokeWidthPx = strokePx,
				accentColor = accentColor,
			)
		}

		private fun buildStatusChips() {
			val context = binding.chipGroupStatus.context
			val inflater = LayoutInflater.from(context)
			val onSurface = context.getThemeColor(materialR.attr.colorOnSurface)
			val onSecondaryContainer = context.getThemeColor(materialR.attr.colorOnSecondaryContainer)
			val chipTextTint = ColorStateList(
				arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
				intArrayOf(onSecondaryContainer, onSurface),
			)
			for (status in ScrobblingStatus.entries) {
				val chip = inflater.inflate(
					R.layout.chip_scrobbling_status,
					binding.chipGroupStatus,
					false,
				) as Chip
				chip.id = status.ordinal + 1
				chip.tag = status
				chip.setText(status.labelResId)
				chip.setChipIconResource(status.iconResId)
				chip.setTextColor(chipTextTint)
				chip.chipIconTint = chipTextTint
				binding.chipGroupStatus.addView(chip)
			}
			binding.chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
				if (isBinding) return@setOnCheckedStateChangeListener
				draftStatus = checkedIds.firstOrNull()?.let { ScrobblingStatus.entries.getOrNull(it - 1) }
				updateSaveButtonState()
			}
		}

		private fun updateChapterDisplay() {
			val context = binding.root.context
			val total = boundInfo?.totalChapters ?: 0
			val onSurface = context.getThemeColor(materialR.attr.colorOnSurface)
			val iconTint = ColorStateList.valueOf(onSurface)
			binding.textViewChapterProgress.text = formatChapterProgress(draftChapter, total)
			val canDecrement = draftChapter > 0
			val canIncrement = total <= 0 || draftChapter < total
			binding.buttonChapterMinus.isEnabled = canDecrement
			binding.buttonChapterMinus.iconTint = iconTint
			binding.buttonChapterMinus.alpha = if (canDecrement) 1f else 0.38f
			binding.buttonChapterPlus.isEnabled = canIncrement
			binding.buttonChapterPlus.iconTint = iconTint
			binding.buttonChapterPlus.alpha = if (canIncrement) 1f else 0.38f
		}

		private fun hasChanges(info: ScrobblingInfo): Boolean {
			val originalStars = info.rating * StarRatingView.MAX_RATING
			return abs(draftRatingStars - originalStars) > 0.05f ||
				draftStatus != info.status ||
				draftChapter != info.chapter
		}

		private fun updateSaveButtonState() {
			val context = binding.root.context
			val info = boundInfo ?: return
			val dirty = hasChanges(info)
			binding.buttonSave.isEnabled = dirty
			if (dirty) {
				binding.buttonSave.backgroundTintList = ColorStateList.valueOf(
					context.getThemeColor(androidx.appcompat.R.attr.colorPrimary),
				)
				binding.buttonSave.setTextColor(
					context.getThemeColor(materialR.attr.colorOnPrimary),
				)
				binding.buttonSave.alpha = 1f
			} else {
				binding.buttonSave.backgroundTintList = ColorStateList.valueOf(
					context.getThemeColor(materialR.attr.colorSecondaryContainer),
				)
				binding.buttonSave.setTextColor(
					context.getThemeColor(materialR.attr.colorOnSecondaryContainer),
				)
				binding.buttonSave.alpha = 0.78f
			}
		}

		private fun bindAltTitleChips(altTitles: List<String>) {
			val group = binding.chipGroupAltTitles
			group.isVisible = altTitles.isNotEmpty()
			if (altTitles == boundAltTitles) return
			boundAltTitles = altTitles
			group.removeAllViews()
			if (altTitles.isEmpty()) return
			val context = group.context
			val inflater = LayoutInflater.from(context)
			val onSurface = context.getThemeColor(materialR.attr.colorOnSurface)
			val textTint = ColorStateList.valueOf(ColorUtils.setAlphaComponent(onSurface, 224))
			val iconTint = ColorStateList.valueOf(ColorUtils.setAlphaComponent(onSurface, 199))
			val chipBg = ColorStateList.valueOf(
				ColorUtils.setAlphaComponent(context.getThemeColor(materialR.attr.colorSurfaceContainerHighest), 180),
			)
			val chipStroke = ColorStateList.valueOf(ColorUtils.setAlphaComponent(onSurface, 40))
			for (altTitle in altTitles) {
				val chip = inflater.inflate(
					R.layout.chip_scrobbling_alt_title,
					group,
					false,
				) as Chip
				chip.text = altTitle
				chip.contentDescription = getString(R.string.tracker_copy_alternative_title)
				chip.setTextColor(textTint)
				chip.chipIconTint = iconTint
				chip.chipBackgroundColor = chipBg
				chip.chipStrokeColor = chipStroke
				chip.setOnClickListener {
					copyTitleToClipboard(altTitle, R.string.tracker_copy_alternative_title)
				}
				group.addView(chip)
			}
		}

		private fun copyTitleToClipboard(title: String, labelResId: Int) {
			val context = binding.root.context
			context.copyToClipboard(getString(labelResId), title)
			Toast.makeText(context, R.string.tracker_title_copied, Toast.LENGTH_SHORT).show()
		}

		private fun onMenuItemClick(itemId: Int): Boolean {
			val info = boundInfo ?: return false
			when (itemId) {
				R.id.action_browser -> {
					if (!router.openExternalBrowser(info.externalUrl, getString(R.string.open_in_browser))) {
						Snackbar.make(
							binding.textViewDescription,
							R.string.operation_not_supported,
							Snackbar.LENGTH_SHORT,
						).show()
					}
				}

				R.id.action_unregister -> {
					viewModel.unregisterScrobbling(info.scrobbler)
				}

				R.id.action_edit -> {
					val manga = viewModel.manga.value ?: return false
					activity?.router?.showScrobblingSelectorSheet(manga, info.scrobbler)
					dismiss()
				}
			}
			return true
		}
	}

	private companion object {
		const val DESCRIPTION_COLLAPSED_LINES = 3
		const val HIGHLIGHT_ALPHA = 115
	}
}
