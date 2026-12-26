package org.koitharu.kotatsu.reader.ui.pager

import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import androidx.viewpager2.widget.ViewPager2.PageTransformer
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.os.NetworkState
import org.koitharu.kotatsu.core.prefs.ReaderAnimation
import org.koitharu.kotatsu.core.ui.list.lifecycle.PagerLifecycleDispatcher
import org.koitharu.kotatsu.core.util.ext.HapticEffect
import org.koitharu.kotatsu.core.util.ext.doOnPageChanged
import org.koitharu.kotatsu.core.util.ext.findCurrentViewHolder
import org.koitharu.kotatsu.core.util.ext.hapticFeedback
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.recyclerView
import org.koitharu.kotatsu.core.util.ext.resetTransformations
import org.koitharu.kotatsu.databinding.FragmentReaderPagerBinding
import org.koitharu.kotatsu.reader.domain.PageLoader
import org.koitharu.kotatsu.reader.ui.LibraryGroupReaderNavigationController
import org.koitharu.kotatsu.reader.ui.ReaderActivity
import org.koitharu.kotatsu.reader.ui.ReaderState
import org.koitharu.kotatsu.reader.ui.pager.standard.NoAnimPageTransformer
import org.koitharu.kotatsu.reader.ui.pager.standard.PageAnimTransformer
import org.koitharu.kotatsu.reader.ui.pager.standard.PageHolder
import org.koitharu.kotatsu.reader.ui.pager.standard.PagerEventSupplier
import org.koitharu.kotatsu.reader.ui.pager.standard.PagesAdapter
import javax.inject.Inject
import kotlin.math.absoluteValue
import kotlin.math.sign

@AndroidEntryPoint
abstract class BasePagerReaderFragment : BaseReaderFragment<FragmentReaderPagerBinding>(),
	View.OnGenericMotionListener {

	@Inject
	lateinit var networkState: NetworkState

	@Inject
	lateinit var pageLoader: PageLoader

	private var pagerLifecycleDispatcher: PagerLifecycleDispatcher? = null
	private var libraryGroupEdgeSwipeListener: LibraryGroupEdgeSwipeListener? = null

	override fun onCreateViewBinding(
		inflater: LayoutInflater,
		container: ViewGroup?,
	) = FragmentReaderPagerBinding.inflate(inflater, container, false)

	override fun onViewBindingCreated(
		binding: FragmentReaderPagerBinding,
		savedInstanceState: Bundle?,
	) {
		super.onViewBindingCreated(binding, savedInstanceState)
		with(binding.pager) {
			onInitPager(this)
			doOnPageChanged(::notifyPageChanged)
			setOnGenericMotionListener(this@BasePagerReaderFragment)
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
				recyclerView?.defaultFocusHighlightEnabled = false
			}
			PagerEventSupplier(this).attach()
			pagerLifecycleDispatcher = PagerLifecycleDispatcher(this).also {
				registerOnPageChangeCallback(it)
			}
			adapter = readerAdapter
			attachLibraryGroupEdgeSwipe(this)
		}

		viewModel.pageAnimation.observe(viewLifecycleOwner) {
			val transformer = when (it) {
				ReaderAnimation.NONE -> NoAnimPageTransformer(binding.pager.orientation)
				ReaderAnimation.DEFAULT -> null
				ReaderAnimation.ADVANCED -> onCreateAdvancedTransformer()
			}
			binding.pager.setPageTransformer(transformer)
			if (transformer == null) {
				binding.pager.recyclerView?.children?.forEach { view ->
					view.resetTransformations()
				}
			}
		}
	}

	override fun onDestroyView() {
		viewBinding?.pager?.recyclerView?.let { recyclerView ->
			libraryGroupEdgeSwipeListener?.let(recyclerView::removeOnItemTouchListener)
		}
		libraryGroupEdgeSwipeListener = null
		pagerLifecycleDispatcher = null
		requireViewBinding().pager.adapter = null
		super.onDestroyView()
	}

	override fun onZoomIn() {
		(viewBinding?.pager?.findCurrentViewHolder() as? PageHolder)?.onZoomIn()
	}

	override fun onZoomOut() {
		(viewBinding?.pager?.findCurrentViewHolder() as? PageHolder)?.onZoomOut()
	}

	override fun onGenericMotion(v: View?, event: MotionEvent): Boolean {
		if (event.source and InputDevice.SOURCE_CLASS_POINTER != 0) {
			if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
				val axisValue = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
				val withCtrl = event.metaState and KeyEvent.META_CTRL_MASK != 0
				if (!withCtrl) {
					onWheelScroll(axisValue)
					return true
				}
			}
		}
		return false
	}

	override suspend fun onPagesChanged(pages: List<ReaderPage>, pendingState: ReaderState?) = coroutineScope {
		val items = launch {
			requireAdapter().setItems(pages)
			yield()
			pagerLifecycleDispatcher?.postInvalidate()
		}
		if (pendingState != null) {
			val position = pages.indexOfFirst {
				it.chapterId == pendingState.chapterId && it.index == pendingState.page
			}
			items.join()
			if (position != -1) {
				requireViewBinding().pager.setCurrentItem(position, false)
				notifyPageChanged(position)
			} else {
				Snackbar.make(requireView(), R.string.not_found_404, Snackbar.LENGTH_SHORT)
					.show()
			}
		} else {
			items.join()
		}
	}

	override fun onCreateAdapter(): BaseReaderAdapter<*> = PagesAdapter(
		lifecycleOwner = viewLifecycleOwner,
		loader = pageLoader,
		readerSettingsProducer = viewModel.readerSettingsProducer,
		networkState = networkState,
		exceptionResolver = exceptionResolver,
	)

	override fun switchPageBy(delta: Int) {
		with(requireViewBinding().pager) {
			val target = currentItem + delta
			val lastIndex = (adapter?.itemCount ?: 0) - 1
			if (lastIndex >= 0 && target !in 0..lastIndex) {
				// Trying to page past the very first / last loaded page — give a "blocked" cue
				// instead of silently doing nothing.
				hapticFeedback(HapticEffect.REJECT)
			}
			setCurrentItem(target, isAnimationEnabled())
		}
	}

	override fun switchPageTo(position: Int, smooth: Boolean) {
		with(requireViewBinding().pager) {
			setCurrentItem(
				position,
				smooth && isAnimationEnabled() && (currentItem - position).absoluteValue < SMOOTH_SCROLL_LIMIT,
			)
		}
	}

	override fun getCurrentState(): ReaderState? = viewBinding?.run {
		val adapter = pager.adapter as? BaseReaderAdapter<*>
		val page = adapter?.getItemOrNull(pager.currentItem) ?: return@run null
		ReaderState(
			chapterId = page.chapterId,
			page = page.index,
			scroll = 0,
		)
	}

	protected open fun onWheelScroll(axisValue: Float) {
		val delta = -axisValue.sign.toInt()
		if (delta != 0) {
			val controller = (activity as? ReaderActivity)?.let(LibraryGroupReaderNavigationController::from)
			if (controller?.switchChapterAtPageBoundary(delta) == true) {
				return
			}
		}
		switchPageBy(delta)
	}

	protected open fun onCreateAdvancedTransformer(): PageTransformer = PageAnimTransformer()

	protected open fun onInitPager(pager: ViewPager2) {
		pager.offscreenPageLimit = 2
	}

	protected open fun notifyPageChanged(page: Int) {
		viewModel.onCurrentPageChanged(page, page)
	}

	/** Maps the physical adapter direction to the logical reading direction. */
	protected open fun mapEdgeSwipeDelta(visualDelta: Int): Int = visualDelta

	private fun attachLibraryGroupEdgeSwipe(pager: ViewPager2) {
		val readerActivity = activity as? ReaderActivity ?: return
		val controller = LibraryGroupReaderNavigationController.from(readerActivity)
		if (!controller.isGroupReader) return
		val recyclerView = pager.recyclerView ?: return
		val orientation = if (pager.orientation == ViewPager2.ORIENTATION_VERTICAL) {
			RecyclerView.VERTICAL
		} else {
			RecyclerView.HORIZONTAL
		}
		libraryGroupEdgeSwipeListener = LibraryGroupEdgeSwipeListener(
			context = requireContext(),
			controller = controller,
			orientation = orientation,
			mapVisualDeltaToLogical = ::mapEdgeSwipeDelta,
			isAtChapterBoundary = ::isAtGroupChapterBoundary,
			shouldInterceptBoundarySwipe = { delta ->
				val chapterId = currentGroupBoundaryState()?.first ?: return@LibraryGroupEdgeSwipeListener false
				!controller.hasPreloadedSameMangaChapter(chapterId, isNext = delta > 0)
			},
		).also(recyclerView::addOnItemTouchListener)
	}

	private fun currentGroupBoundaryState(): Pair<Long, Int>? =
		getCurrentState()?.let { it.chapterId to it.page }
			?: viewModel.uiState.value?.let { it.chapter.id to it.currentPage }

	private fun isAtGroupChapterBoundary(delta: Int): Boolean {
		val (chapterId, currentPage) = currentGroupBoundaryState() ?: return false
		val adapter = readerAdapter ?: return false
		var found = false
		var minIndex = Int.MAX_VALUE
		var maxIndex = Int.MIN_VALUE
		for (i in 0 until adapter.itemCount) {
			val page = adapter.getItemOrNull(i) ?: continue
			if (page.chapterId == chapterId) {
				found = true
				if (page.index < minIndex) minIndex = page.index
				if (page.index > maxIndex) maxIndex = page.index
			}
		}
		if (!found) return false
		return if (delta > 0) currentPage >= maxIndex else currentPage <= minIndex
	}

	companion object {

		const val SMOOTH_SCROLL_LIMIT = 3
	}
}
