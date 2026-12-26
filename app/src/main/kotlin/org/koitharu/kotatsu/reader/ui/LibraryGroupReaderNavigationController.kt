package org.koitharu.kotatsu.reader.ui

import android.view.View
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.nav.AppRouter
import org.koitharu.kotatsu.core.nav.MangaIntent
import org.koitharu.kotatsu.core.nav.ReaderIntent
import org.koitharu.kotatsu.details.domain.DetailsLoadUseCase
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroupTimelineItem
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroupsRepository
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.reader.ui.pager.ReaderUiState

/** Result of resolving the next/previous chapter relative to an active Library Group timeline. */
internal sealed interface LibraryGroupChapterTarget {
	data object NativeFallback : LibraryGroupChapterTarget
	data object Pending : LibraryGroupChapterTarget
	data object EndOfTimeline : LibraryGroupChapterTarget
	data class SameManga(val chapterId: Long) : LibraryGroupChapterTarget
	data class CrossManga(val item: LibraryGroupTimelineItem) : LibraryGroupChapterTarget
}

/** Group-aware chapter/member navigation for readers launched from Advanced Library Groups. */
internal class LibraryGroupReaderNavigationController private constructor(
	private val activity: ReaderActivity,
) {

	private val groupId = activity.intent
		.getLongExtra(ReaderIntent.EXTRA_LIBRARY_GROUP_ID, 0L)
		.takeIf { it != 0L }

	private val favouriteSpace = FavouriteSpace.fromArgument(
		activity.intent.getIntExtra(ReaderIntent.EXTRA_LIBRARY_GROUP_SPACE, FavouriteSpace.NORMAL.dbValue),
	)

	private val entryPoint by lazy {
		EntryPointAccessors.fromApplication<LibraryGroupReaderNavigationEntryPoint>(
			activity.applicationContext,
		)
	}

	private val viewModel by lazy {
		ViewModelProvider(activity)[ReaderViewModel::class.java]
	}

	private var snapshot = NavigationSnapshot()
	private var isTimelineLoaded = false
	private var isSwitchingMember = false
	private var preloadedTarget: Pair<LibraryGroupTimelineItem, ResolvedTarget>? = null
	private var preloadJob: Job? = null
	private var preloadJobItem: LibraryGroupTimelineItem? = null

	val isGroupReader: Boolean
		get() = groupId != null

	init {
		if (groupId != null) observeNavigation()
	}

	fun resolveAdjacentChapterTarget(currentChapterId: Long, isNext: Boolean): LibraryGroupChapterTarget {
		if (groupId == null) return LibraryGroupChapterTarget.NativeFallback
		if (!isTimelineLoaded) return LibraryGroupChapterTarget.Pending
		val current = snapshot
		val currentMangaId = current.currentMangaId
		val timelineIndex = groupTimelineChapterIndex(
			current.timeline, currentMangaId, currentChapterId,
		)
		if (timelineIndex < 0) return LibraryGroupChapterTarget.Pending
		val targetItem = current.timeline.getOrNull(timelineIndex + if (isNext) 1 else -1)
			?: return LibraryGroupChapterTarget.EndOfTimeline
		if (targetItem.mangaId == currentMangaId) {
			val chapters = viewModel.getMangaOrNull()?.chapters.orEmpty()
			val currentBranch = chapters.firstOrNull { it.id == currentChapterId }?.branch
			val targetChapter = chapters.firstOrNull { it.id == targetItem.chapterId }
			if (targetChapter != null && targetChapter.branch == currentBranch) {
				return LibraryGroupChapterTarget.SameManga(targetChapter.id)
			}
		}
		return LibraryGroupChapterTarget.CrossManga(targetItem)
	}

	fun hasPreloadedSameMangaChapter(currentChapterId: Long, isNext: Boolean): Boolean {
		val target = resolveAdjacentChapterTarget(currentChapterId, isNext)
		return when (target) {
			is LibraryGroupChapterTarget.SameManga -> viewModel.hasLoadedChapter(target.chapterId)
			else -> false
		}
	}

	fun preloadAdjacentChapter(isNext: Boolean) {
		if (groupId == null || !isTimelineLoaded) return
		val current = snapshot
		val uiState = current.uiState ?: viewModel.uiState.value ?: return
		val target = resolveAdjacentChapterTarget(uiState.chapter.id, isNext)
		val targetItem = (target as? LibraryGroupChapterTarget.CrossManga)?.item ?: return
		if (preloadedTarget?.first == targetItem || (preloadJob?.isActive == true && preloadJobItem == targetItem)) return
		preloadJob?.cancel()
		preloadJobItem = targetItem
		preloadJob = activity.lifecycleScope.launch {
			try {
				val resolved = withContext(Dispatchers.Default) { resolveTimelineTarget(targetItem) }
				preloadedTarget = targetItem to resolved
			} catch (cancelled: CancellationException) {
				throw cancelled
			} catch (_: Throwable) {
				// Best-effort preload; the actual transition will retry and report errors if needed.
			} finally {
				if (preloadJobItem == targetItem) preloadJobItem = null
			}
		}
	}

	fun switchChapterBy(delta: Int): Boolean {
		if (groupId == null || delta == 0) return false
		val current = snapshot
		val uiState = current.uiState ?: viewModel.uiState.value ?: return true
		val step = if (delta > 0) 1 else -1

		val timelineIndex = groupTimelineChapterIndex(
			current.timeline, current.currentMangaId, uiState.chapter.id,
		)
		if (timelineIndex >= 0) {
			val targetItem = current.timeline.getOrNull(timelineIndex + step) ?: return true
			if (targetItem.mangaId == current.currentMangaId) {
				val targetChapter = viewModel.getMangaOrNull()?.chapters
					?.firstOrNull { it.id == targetItem.chapterId }
				if (targetChapter != null && targetChapter.branch == uiState.chapter.branch) {
					viewModel.switchChapter(targetChapter.id, page = 0, scroll = 0)
					return true
				}
			}
			val cached = preloadedTarget?.takeIf { it.first == targetItem }?.second
			if (cached != null) {
				beginTargetSwitch { cached }
			} else {
				beginTargetSwitch { resolveTimelineTarget(targetItem) }
			}
			return true
		}

		// Inside a Library Group, never fall back to the underlying source manga's chapter list.
		return true
	}

	fun canSwitchChapterBy(delta: Int): Boolean {
		if (groupId == null || delta == 0) return false
		val current = snapshot
		val uiState = current.uiState ?: viewModel.uiState.value ?: return false
		val timelineIndex = groupTimelineChapterIndex(
			current.timeline, current.currentMangaId, uiState.chapter.id,
		)
		if (timelineIndex >= 0) {
			return current.timeline.getOrNull(timelineIndex + if (delta > 0) 1 else -1) != null
		}
		return false
	}

	fun switchChapterAtPageBoundary(delta: Int): Boolean {
		if (groupId == null || delta == 0) return false
		val uiState = snapshot.uiState ?: viewModel.uiState.value ?: return false
		val atBoundary = if (delta > 0) {
			uiState.currentPage >= (uiState.totalPages - 1).coerceAtLeast(0)
		} else {
			uiState.currentPage <= 0
		}
		if (!atBoundary || !canSwitchChapterBy(delta)) return false
		if (activity.hasRemainingWebtoonContent(delta, uiState.chapter.id, uiState.currentPage)) return false
		return switchChapterBy(delta)
	}

	private fun beginTargetSwitch(resolver: suspend () -> ResolvedTarget) {
		if (isSwitchingMember) return
		isSwitchingMember = true
		updateChapterButtons()
		activity.lifecycleScope.launch {
			try {
				val target = withContext(Dispatchers.Default) { resolver() }
				openTarget(target)
			} catch (cancelled: CancellationException) {
				isSwitchingMember = false
				updateChapterButtons()
				throw cancelled
			} catch (_: Throwable) {
				isSwitchingMember = false
				updateChapterButtons()
				Toast.makeText(activity, R.string.library_group_navigation_error, Toast.LENGTH_SHORT).show()
			}
		}
	}

	private fun observeNavigation() {
		val targetGroupId = groupId ?: return
		activity.lifecycleScope.launch {
			activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
				launch(Dispatchers.IO) {
					runCatching {
						entryPoint.libraryGroupsRepository.syncTimelineWithMembers(targetGroupId, favouriteSpace)
					}
				}
				combine(
					entryPoint.libraryGroupsRepository.observeGroups(favouriteSpace),
					entryPoint.libraryGroupsRepository.observeTimeline(targetGroupId, favouriteSpace),
					viewModel.uiState,
					viewModel.manga,
				) { groups, timeline, uiState, manga ->
					val currentMangaId = manga?.id ?: viewModel.getMangaOrNull()?.id
					val group = groups.firstOrNull { it.id == targetGroupId }
					NavigationSnapshot(
						uiState = uiState,
						currentMangaId = currentMangaId?.takeIf { id -> group?.memberIds?.contains(id) == true },
						timeline = timeline,
					)
				}.collect { state ->
					val wasLoaded = isTimelineLoaded
					val hadTimelineMatch = snapshot.uiState?.let { ui ->
						groupTimelineChapterIndex(snapshot.timeline, snapshot.currentMangaId, ui.chapter.id) >= 0
					} == true
					val hasTimelineMatch = state.uiState?.let { ui ->
						groupTimelineChapterIndex(state.timeline, state.currentMangaId, ui.chapter.id) >= 0
					} == true
					isTimelineLoaded = true
					snapshot = state
					updateChapterButtons()
					if (!wasLoaded || (!hadTimelineMatch && hasTimelineMatch)) {
						viewModel.refreshAdjacentChapterPreload()
					}
				}
			}
		}
	}

	private fun updateChapterButtons() {
		val nextAvailable = !isSwitchingMember && canSwitchChapterBy(1)
		val previousAvailable = !isSwitchingMember && canSwitchChapterBy(-1)
		activity.findViewById<View>(R.id.button_next)?.let { button ->
			button.post { button.isEnabled = nextAvailable }
		}
		activity.findViewById<View>(R.id.button_prev)?.let { button ->
			button.post { button.isEnabled = previousAvailable }
		}
	}

	private suspend fun resolveTimelineTarget(item: LibraryGroupTimelineItem): ResolvedTarget {
		val details = loadDetails(item.mangaId)
		val chapter = details.allChapters.firstOrNull { it.id == item.chapterId }
			?: error("Timeline chapter is no longer available")
		return ResolvedTarget(details.toManga(), chapter)
	}

	private suspend fun loadDetails(mangaId: Long) = entryPoint.detailsLoadUseCase(
		MangaIntent(SavedStateHandle(mapOf(AppRouter.KEY_ID to mangaId))),
		force = false,
		favouriteSpace = favouriteSpace,
	).first { it.isLoaded }

	private fun openTarget(target: ResolvedTarget) {
		val targetGroupId = groupId ?: return
		viewModel.saveCurrentState()
		val builder = ReaderIntent.Builder(activity)
			.manga(target.manga)
			.branch(target.chapter.branch)
			.state(ReaderState(target.chapter.id, page = 0, scroll = 0))
			.libraryGroup(targetGroupId, favouriteSpace.dbValue)
		viewModel.isIncognitoMode.value?.let { builder.incognito(it) }
		if (viewModel.isPeekMode.value) builder.peek()
		activity.startActivity(builder.build().intent)
		activity.finish()
	}

	private data class NavigationSnapshot(
		val uiState: ReaderUiState? = null,
		val currentMangaId: Long? = null,
		val timeline: List<LibraryGroupTimelineItem> = emptyList(),
	)

	private data class ResolvedTarget(
		val manga: Manga,
		val chapter: MangaChapter,
	)

	companion object {
		fun from(activity: ReaderActivity): LibraryGroupReaderNavigationController {
			val decor = activity.window.decorView
			val existing = decor.getTag(R.id.tag_library_group_navigation_controller)
			if (existing is LibraryGroupReaderNavigationController) return existing
			return LibraryGroupReaderNavigationController(activity).also { controller ->
				decor.setTag(R.id.tag_library_group_navigation_controller, controller)
			}
		}
	}
}

/** Only an explicitly scheduled chapter can activate cross-manga reading navigation. */
internal fun groupTimelineChapterIndex(
	timeline: List<LibraryGroupTimelineItem>,
	mangaId: Long?,
	chapterId: Long,
): Int = timeline.indexOfFirst { it.mangaId == mangaId && it.chapterId == chapterId }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LibraryGroupReaderNavigationEntryPoint {
	val libraryGroupsRepository: LibraryGroupsRepository
	val detailsLoadUseCase: DetailsLoadUseCase
}
