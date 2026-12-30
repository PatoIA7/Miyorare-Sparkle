package org.koitharu.kotatsu.favourites.groups.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.backup.local.domain.CustomCoverCodec
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.history.data.HistoryEntity
import org.koitharu.kotatsu.core.model.FavouriteCategory
import org.koitharu.kotatsu.core.model.withOverride
import org.koitharu.kotatsu.core.nav.AppRouter
import org.koitharu.kotatsu.core.nav.MangaIntent
import org.koitharu.kotatsu.core.parser.MangaDataRepository
import org.koitharu.kotatsu.details.data.ChapterPersonalKey
import org.koitharu.kotatsu.details.data.ChapterPersonalMetadata
import org.koitharu.kotatsu.details.data.ChapterPersonalRepository
import org.koitharu.kotatsu.details.data.ChapterProgressRepository
import org.koitharu.kotatsu.details.data.MangaNotesRepository
import org.koitharu.kotatsu.details.domain.DetailsInteractor
import org.koitharu.kotatsu.details.domain.DetailsLoadUseCase
import org.koitharu.kotatsu.details.ui.resolveChapterPersonalKey
import org.koitharu.kotatsu.download.ui.worker.DownloadTask
import org.koitharu.kotatsu.download.ui.worker.DownloadWorker
import org.koitharu.kotatsu.favourites.data.EXTRA_FAVOURITE_SPACE
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.favourites.domain.FavouritesRepository
import org.koitharu.kotatsu.favourites.groups.data.LibraryGroupChapterOverridesStore
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroupAddResult
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroup
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroupMember
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroupTimelineItem
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroupsRepository
import org.koitharu.kotatsu.favourites.groups.tracking.LibraryGroupTracking
import org.koitharu.kotatsu.favourites.groups.tracking.LibraryGroupTrackingRepository
import org.koitharu.kotatsu.favourites.ui.FavouritesActivity
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.reader.ui.ReaderState
import org.koitharu.kotatsu.scrobbling.common.data.ScrobblingEntity
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblerManga
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblerMangaInfo
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblerService
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblingInfo
import javax.inject.Inject

data class LibraryGroupDetailsMemberUi(
	val member: LibraryGroupMember,
	val manga: Manga,
	val chapters: List<MangaChapter>,
	val isExpanded: Boolean = false,
	val isLoading: Boolean = false,
	val error: String? = null,
)

data class LibraryGroupMemberCandidate(val manga: Manga, val currentGroupName: String?)

data class LibraryGroupDetailsState(
	val group: LibraryGroup? = null,
	val categories: List<FavouriteCategory> = emptyList(),
	val members: List<LibraryGroupDetailsMemberUi> = emptyList(),
	val timeline: List<LibraryGroupTimelineItem> = emptyList(),
	val tracking: List<LibraryGroupTracking> = emptyList(),
	val scrobblings: List<ScrobblingInfo> = emptyList(),
	val trackingProgress: Int = 0,
	val continuePosition: Int = 0,
	val note: String? = null,
	val personalMetadataByMember: Map<Long, Map<ChapterPersonalKey, ChapterPersonalMetadata>> = emptyMap(),
	val readOverridesByMember: Map<Long, Map<Long, Boolean>> = emptyMap(),
	val historyByMember: Map<Long, HistoryEntity> = emptyMap(),
	val bookmarkedKeys: Set<Pair<Long, Long>> = emptySet(),
	val excludedChapters: Set<Pair<Long, Long>> = emptySet(),
	val chapterSubtitleOverrides: Map<Pair<Long, Long>, String> = emptyMap(),
	val memberSubtitleOverrides: Map<Long, String> = emptyMap(),
	val isLoading: Boolean = true,
	val error: String? = null,
)

private data class LibraryGroupReloadData(
	val group: LibraryGroup,
	val categories: List<FavouriteCategory>,
	val members: List<LibraryGroupDetailsMemberUi>,
	val timeline: List<LibraryGroupTimelineItem>,
	val tracking: List<LibraryGroupTracking>,
	val progress: Int,
	val continuePosition: Int,
	val note: String?,
	val personalMetadataByMember: Map<Long, Map<ChapterPersonalKey, ChapterPersonalMetadata>>,
	val readOverridesByMember: Map<Long, Map<Long, Boolean>>,
	val historyByMember: Map<Long, HistoryEntity>,
	val bookmarkedKeys: Set<Pair<Long, Long>>,
	val excludedChapters: Set<Pair<Long, Long>>,
	val chapterSubtitleOverrides: Map<Pair<Long, Long>, String>,
	val memberSubtitleOverrides: Map<Long, String>,
)

@HiltViewModel
class LibraryGroupDetailsViewModel @Inject constructor(
	savedStateHandle: SavedStateHandle,
	private val groupsRepository: LibraryGroupsRepository,
	private val favouritesRepository: FavouritesRepository,
	private val mangaDataRepository: MangaDataRepository,
	private val detailsInteractor: DetailsInteractor,
	private val detailsLoadUseCase: DetailsLoadUseCase,
	private val customCoverCodec: CustomCoverCodec,
	private val database: MangaDatabase,
	private val trackingRepository: LibraryGroupTrackingRepository,
	private val chapterProgressRepository: ChapterProgressRepository,
	private val mangaNotesRepository: MangaNotesRepository,
	private val chapterPersonalRepository: ChapterPersonalRepository,
	private val chapterOverridesStore: LibraryGroupChapterOverridesStore,
	private val settings: AppSettings,
	private val downloadScheduler: DownloadWorker.Scheduler,
) : ViewModel() {

	val groupId: Long = savedStateHandle[FavouritesActivity.EXTRA_LIBRARY_GROUP_ID] ?: 0L
	val favouriteSpace: FavouriteSpace = FavouriteSpace.fromArgument(
		savedStateHandle.get<Int>(EXTRA_FAVOURITE_SPACE) ?: FavouriteSpace.NORMAL.dbValue,
	)
	private val memberJobs = HashMap<Long, Job>()
	private var representativeMangaId: Long = 0L
	private var scrobblingObserverJob: Job? = null
	private val _state = MutableStateFlow(LibraryGroupDetailsState())
	val state: StateFlow<LibraryGroupDetailsState> = _state.asStateFlow()

	init {
		reload()
		mangaDataRepository.observeOverridesTrigger(emitInitialState = false)
			.onEach { refreshOverrides() }
			.launchIn(viewModelScope)
		trackingRepository.observe(groupId)
			.onEach { tracking ->
				_state.update { current -> current.copy(tracking = tracking) }
			}
			.launchIn(viewModelScope)
	}

	/** Refresh only saved progress when returning from Reader; do not reload all member chapters. */
	fun refreshReadingProgress() {
		val snapshot = _state.value
		if (snapshot.group == null) return
		viewModelScope.launch(Dispatchers.Default) {
			try {
				val tracking = calculateTrackingProgress(snapshot.timeline)
				val reading = calculateContinuePosition(snapshot.timeline)
				val historyByMember = loadHistories(snapshot.members.map { it.member.mangaId })
				val readOverridesByMember = snapshot.members.associate { member ->
					member.member.mangaId to settings.getChapterReadOverrides(member.member.mangaId)
				}
				val personalByMember = loadPersonalMetadata(snapshot.members.map { it.member.mangaId })
				val bookmarkedKeys = loadBookmarkedKeys(snapshot.members.map { it.member.mangaId })
				_state.update { current ->
					if (current.group?.id != snapshot.group.id || current.timeline != snapshot.timeline) current
					else current.copy(
						trackingProgress = tracking,
						continuePosition = reading,
						historyByMember = historyByMember,
						readOverridesByMember = readOverridesByMember,
						personalMetadataByMember = personalByMember,
						bookmarkedKeys = bookmarkedKeys,
					)
				}
			} catch (cancelled: CancellationException) {
				throw cancelled
			} catch (_: Exception) {
				// Retain last known progress; the normal reload path still owns error UI.
			}
		}
	}

	fun reload() {
		viewModelScope.launch(Dispatchers.Default) {
			_state.update { it.copy(isLoading = true, error = null) }
			runCatching {
				require(groupId != 0L) { "Missing library group id" }
				groupsRepository.repairInvalidGroups(favouriteSpace)
				val group = requireNotNull(groupsRepository.getGroup(groupId, favouriteSpace)) {
					"Library group is no longer available"
				}
				val members = group.members.mapNotNull { member ->
					val sourceManga = mangaDataRepository.findMangaById(member.mangaId, withChapters = true)
						?: return@mapNotNull null
					val manga = sourceManga.withOverride(mangaDataRepository.getOverride(member.mangaId))
					LibraryGroupDetailsMemberUi(
						member = member,
						manga = manga,
						chapters = manga.chapters.orEmpty(),
					)
				}
				require(members.size >= 2) { "Library group no longer has enough members" }
				val timeline = groupsRepository.syncTimelineWithMembers(groupId, favouriteSpace)
				val categories = favouritesRepository.observeCategories(favouriteSpace).first()
				val memberIds = members.map { it.member.mangaId }
				val chapterOverrides = chapterOverridesStore.get(groupId, favouriteSpace.dbValue)
				LibraryGroupReloadData(
					group = group,
					categories = categories,
					members = members,
					timeline = timeline,
					tracking = trackingRepository.get(groupId),
					progress = calculateTrackingProgress(timeline),
					continuePosition = calculateContinuePosition(timeline),
					note = mangaNotesRepository.get(groupCoverStorageId(groupId)),
					personalMetadataByMember = loadPersonalMetadata(memberIds),
					readOverridesByMember = memberIds.associateWith { settings.getChapterReadOverrides(it) },
					historyByMember = loadHistories(memberIds),
					bookmarkedKeys = loadBookmarkedKeys(memberIds),
					excludedChapters = chapterOverrides.excludedChapters,
					chapterSubtitleOverrides = chapterOverrides.chapterSubtitles,
					memberSubtitleOverrides = chapterOverrides.memberSubtitles,
				)
			}.onSuccess { data ->
				val firstId = data.members.first().member.mangaId
				val existingScrobblings = if (representativeMangaId == firstId) _state.value.scrobblings else emptyList()
				_state.value = LibraryGroupDetailsState(
					group = data.group,
					categories = data.categories,
					members = data.members.map { it.copy(isExpanded = it.member.mangaId == firstId) },
					timeline = data.timeline,
					tracking = data.tracking,
					scrobblings = existingScrobblings,
					trackingProgress = data.progress,
					continuePosition = data.continuePosition,
					note = data.note,
					personalMetadataByMember = data.personalMetadataByMember,
					readOverridesByMember = data.readOverridesByMember,
					historyByMember = data.historyByMember,
					bookmarkedKeys = data.bookmarkedKeys,
					excludedChapters = data.excludedChapters,
					chapterSubtitleOverrides = data.chapterSubtitleOverrides,
					memberSubtitleOverrides = data.memberSubtitleOverrides,
					isLoading = false,
				)
				ensureScrobblingObserver(firstId)
				// Automatically fetch chapters for any members that have none cached yet so the unified timeline is populated.
				data.members.filter { it.chapters.isEmpty() }.forEach { member ->
					loadMember(member.member.mangaId, force = false)
				}
			}.onFailure { error ->
				_state.value = LibraryGroupDetailsState(
					isLoading = false,
					error = error.message,
				)
			}
		}
	}

	/** Keep group membership/order changes in the existing transactional repository. */
	suspend fun reorderMembers(orderedIds: List<Long>) = withContext(Dispatchers.Default) {
		groupsRepository.reorder(groupId, orderedIds, favouriteSpace)
		reload()
	}

	/** True when removing the last valid pair dissolves the Group (never the source manga). */
	suspend fun removeGroupMember(mangaId: Long): Boolean = withContext(Dispatchers.Default) {
		groupsRepository.removeMember(groupId, mangaId, favouriteSpace)
		val dissolved = groupsRepository.getGroup(groupId, favouriteSpace) == null
		if (!dissolved) reload()
		dissolved
	}

	/** Source of truth: the active library space, never the current UI list filter. */
	suspend fun loadAddCandidates(): List<LibraryGroupMemberCandidate> = withContext(Dispatchers.Default) {
		val group = requireNotNull(groupsRepository.getGroup(groupId, favouriteSpace))
		val groups = groupsRepository.observeGroups(favouriteSpace).first()
		buildLibraryGroupCandidates(favouritesRepository.getAllManga(favouriteSpace), group, groups)
	}

	suspend fun findMoveConflicts(mangaIds: Collection<Long>): List<LibraryGroup> =
		withContext(Dispatchers.Default) {
			val wanted = mangaIds.toSet()
			groupsRepository.observeGroups(favouriteSpace).first().filter { other ->
				other.id != groupId && other.memberIds.any { it in wanted }
			}
		}

	suspend fun addMembers(mangaIds: Collection<Long>, moveExisting: Boolean): LibraryGroupAddResult =
		withContext(Dispatchers.Default) {
			val result = groupsRepository.addMembers(groupId, mangaIds, moveExisting, favouriteSpace)
			reload()
			result
		}

	/** Reuse the chapter's existing space-scoped personal reading position. */
	suspend fun getReaderResumeState(member: LibraryGroupDetailsMemberUi, chapter: MangaChapter): ReaderState =
		withContext(Dispatchers.Default) {
			val saved = chapterProgressRepository.get(
				member.manga.id, favouriteSpace, resolveChapterPersonalKey(chapter, member.chapters), chapter.id,
			)
			ReaderState(chapterId = chapter.id, page = saved?.page ?: 0, scroll = saved?.scroll ?: 0)
		}

	fun toggleMember(mangaId: Long) {
		val target = _state.value.members.firstOrNull { it.member.mangaId == mangaId } ?: return
		val expand = !target.isExpanded
		_state.update { current ->
			current.copy(
				members = current.members.map { member ->
					if (member.member.mangaId == mangaId) member.copy(isExpanded = expand) else member
				},
			)
		}
		if (expand && target.chapters.isEmpty() && !target.isLoading) {
			loadMember(mangaId, force = false)
		}
	}

	fun refreshMember(mangaId: Long) {
		loadMember(mangaId, force = true)
	}

	suspend fun getPlacementCategories(): List<FavouriteCategory> = withContext(Dispatchers.Default) {
		// Saving replaces all placements, including active categories hidden from the shelf.
		favouritesRepository.observeCategories(favouriteSpace).first()
	}

	suspend fun setCategoryPlacement(categoryIds: Collection<Long>) = withContext(Dispatchers.Default) {
		groupsRepository.replaceCategories(groupId, categoryIds, favouriteSpace)
		val normalized = LinkedHashSet(categoryIds.filter { it > 0L })
		val categories = favouritesRepository.observeCategories(favouriteSpace).first()
		_state.update { current ->
			current.copy(
				group = current.group?.copy(categoryIds = normalized),
				categories = categories,
			)
		}
	}

	suspend fun updateMetadata(
		title: String,
		alternativeTitle: String?,
		author: String?,
		artist: String?,
		description: String?,
		coverUrl: String?,
		metadataSource: Int? = _state.value.group?.metadataSource,
		metadataTargetId: Long? = _state.value.group?.metadataTargetId,
	) = withContext(Dispatchers.Default) {
		groupsRepository.updateMetadata(
			groupId = groupId,
			title = title,
			coverUrl = coverUrl,
			alternativeTitle = alternativeTitle,
			author = author,
			artist = artist,
			description = description,
			metadataSource = metadataSource,
			metadataTargetId = metadataTargetId,
			space = favouriteSpace,
		)
		val refreshed = requireNotNull(groupsRepository.getGroup(groupId, favouriteSpace))
		_state.update { it.copy(group = refreshed) }
	}

	suspend fun setLocalCover(uri: String) = withContext(Dispatchers.Default) {
		val group = requireNotNull(_state.value.group) { "Library group is no longer available" }
		val encoded = requireNotNull(customCoverCodec.read(uri)) { "Unable to read the selected image" }
		val storedUrl = requireNotNull(
			customCoverCodec.materialize(
				mangaId = groupCoverStorageId(group.id),
				coverData = encoded.data,
				coverFileExtension = encoded.extension,
				previousUrl = group.coverUrl,
			),
		) { "Unable to store the selected image" }
		groupsRepository.updateGroup(group.id, group.title, storedUrl, favouriteSpace)
		_state.update { current ->
			current.copy(group = current.group?.copy(coverUrl = storedUrl))
		}
	}

	private fun ensureScrobblingObserver(mangaId: Long) {
		if (representativeMangaId == mangaId && scrobblingObserverJob?.isActive == true) return
		scrobblingObserverJob?.cancel()
		representativeMangaId = mangaId
		scrobblingObserverJob = detailsInteractor.observeScrobblingInfo(mangaId)
			.onEach { scrobblings ->
				_state.update { current -> current.copy(scrobblings = scrobblings) }
			}
			.launchIn(viewModelScope)
	}

	/**
	 * Ensures the representative manga has rows in `scrobblings` so the shared
	 * [org.koitharu.kotatsu.details.ui.scrobbling.ScrobblingInfoSheet] can display and edit them.
	 * Seeds from legacy `library_group_tracking` only if the representative manga has no tracker links yet.
	 */
	suspend fun prepareRepresentativeTracking(representativeMangaId: Long): Boolean = withContext(Dispatchers.IO) {
		ensureScrobblingObserver(representativeMangaId)
		val existing = database.getScrobblingDao().findAll(representativeMangaId)
		if (existing.isNotEmpty()) return@withContext true
		val groupTracking = trackingRepository.get(groupId)
		if (groupTracking.isEmpty()) return@withContext false
		for (item in groupTracking) {
			database.getScrobblingDao().upsert(
				ScrobblingEntity(
					scrobbler = item.service.id,
					id = item.rateId.toInt(),
					mangaId = representativeMangaId,
					targetId = item.targetId,
					status = item.status,
					chapter = item.progress,
					comment = item.comment,
					rating = item.rating,
				),
			)
		}
		true
	}

	fun availableTrackingServices(): List<ScrobblerService> = trackingRepository.availableServices()

	suspend fun searchTracking(service: ScrobblerService, query: String): List<ScrobblerManga> =
		withContext(Dispatchers.Default) { trackingRepository.search(service, query) }

	suspend fun getTrackingMetadata(service: ScrobblerService, targetId: Long): ScrobblerMangaInfo =
		withContext(Dispatchers.Default) { trackingRepository.getMetadata(service, targetId) }

	suspend fun linkTracking(service: ScrobblerService, target: ScrobblerManga) = withContext(Dispatchers.Default) {
		val linked = trackingRepository.link(
			groupId = groupId,
			space = favouriteSpace,
			service = service,
			target = target,
			groupProgress = _state.value.trackingProgress,
		)
		_state.update { current ->
			current.copy(tracking = (current.tracking.filterNot { it.service == service } + linked).sortedBy { it.service.id })
		}
	}

	suspend fun refreshTracking(service: ScrobblerService) = withContext(Dispatchers.Default) {
		val refreshed = trackingRepository.refresh(groupId, favouriteSpace, service)
		_state.update { current ->
			current.copy(tracking = current.tracking.map { if (it.service == service) refreshed else it })
		}
	}

	suspend fun unlinkTracking(service: ScrobblerService) = withContext(Dispatchers.Default) {
		trackingRepository.unlink(groupId, favouriteSpace, service)
		_state.update { current -> current.copy(tracking = current.tracking.filterNot { it.service == service }) }
	}

	suspend fun syncTrackingProgress() = withContext(Dispatchers.Default) {
		val progress = calculateTrackingProgress(_state.value.timeline)
		val synced = trackingRepository.syncProgress(groupId, favouriteSpace, progress)
		_state.update { it.copy(tracking = synced, trackingProgress = progress) }
	}

	suspend fun deleteGroup() = withContext(Dispatchers.Default) {
		groupsRepository.deleteGroup(groupId, favouriteSpace)
	}

	suspend fun prepareTimelineEditor(): List<LibraryGroupTimelineEditorItem> = withContext(Dispatchers.Default) {
		val group = requireNotNull(_state.value.group) { "Library group is no longer available" }
		val memberSnapshot = _state.value.members.associateBy { it.member.mangaId }
		val available = ArrayList<LibraryGroupTimelineEditorItem>()
		group.members.forEachIndexed { memberPosition, groupMember ->
			val original = requireNotNull(memberSnapshot[groupMember.mangaId]) {
				"A group member is no longer available"
			}
			val loaded = if (original.chapters.isNotEmpty()) original else loadMemberForTimeline(original)
			loaded.chapters.distinctBy { it.id }.forEachIndexed { chapterIndex, chapter ->
				available += LibraryGroupTimelineEditorItem(
					mangaId = groupMember.mangaId,
					mangaTitle = loaded.manga.title,
					memberPosition = memberPosition,
					chapter = chapter,
					chapterIndex = chapterIndex,
				)
			}
		}

		val saved = groupsRepository.getTimeline(groupId, favouriteSpace)
		if (saved.isEmpty()) return@withContext available
		val availableByKey = available.associateBy { it.key }
		requireGroupTimelineCoverage(
			saved, availableByKey.keys.mapTo(HashSet()) { it.mangaId to it.chapterId },
		)
		val scheduled = saved.mapNotNull { item ->
			availableByKey[LibraryGroupTimelineKey(item.mangaId, item.chapterId)]
		}
		val scheduledKeys = scheduled.mapTo(HashSet()) { it.key }
		scheduled + available.filterNot { it.key in scheduledKeys }
	}

	suspend fun saveTimeline(items: List<LibraryGroupTimelineEditorItem>) = withContext(Dispatchers.Default) {
		val latestSaved = groupsRepository.getTimeline(groupId, favouriteSpace)
		requireGroupTimelineCoverage(
			latestSaved, items.mapTo(HashSet()) { it.mangaId to it.chapter.id },
		)
		val orderedItems = items.mapIndexed { index, item ->
			LibraryGroupTimelineItem(
				mangaId = item.mangaId,
				chapterId = item.chapter.id,
				position = index,
			)
		}
		groupsRepository.replaceTimeline(
			groupId = groupId,
			orderedItems = orderedItems,
			space = favouriteSpace,
		)
		val progress = calculateTrackingProgress(orderedItems)
		val reading = calculateContinuePosition(orderedItems)
		_state.update { it.copy(timeline = orderedItems, trackingProgress = progress, continuePosition = reading) }
	}

	private suspend fun calculateContinuePosition(timeline: List<LibraryGroupTimelineItem>): Int {
		if (timeline.isEmpty()) return 0
		val histories = ArrayList<HistoryEntity>()
		for (mangaId in timeline.mapTo(LinkedHashSet()) { it.mangaId }) {
			database.getHistoryDao().find(mangaId)?.let(histories::add)
		}
		return groupContinuePositionFromHistories(timeline, histories, favouriteSpace)
	}

	private suspend fun calculateTrackingProgress(timeline: List<LibraryGroupTimelineItem>): Int {
		if (timeline.isEmpty()) return 0
		var best = 0
		for (mangaId in timeline.mapTo(LinkedHashSet()) { it.mangaId }) {
			val history = database.getHistoryDao().find(mangaId) ?: continue
			if (!isGroupHistoryEligible(history, favouriteSpace)) continue
			val index = timeline.indexOfLast { item ->
				item.mangaId == mangaId && item.chapterId == history.chapterId
			}
			if (index >= 0) best = maxOf(best, index + 1)
		}
		return best
	}

	private suspend fun loadMemberForTimeline(member: LibraryGroupDetailsMemberUi): LibraryGroupDetailsMemberUi {
		val intent = MangaIntent(
			SavedStateHandle(mapOf(AppRouter.KEY_ID to member.member.mangaId)),
		)
		val details = detailsLoadUseCase(intent, force = false).first { it.isLoaded }
		val updated = member.copy(
			manga = details.toManga(),
			chapters = details.allChapters,
			isLoading = false,
			error = null,
		)
		updateMember(member.member.mangaId) { current ->
			updated.copy(isExpanded = current.isExpanded)
		}
		return updated
	}

	private fun loadMember(mangaId: Long, force: Boolean) {
		memberJobs[mangaId]?.cancel()
		memberJobs[mangaId] = viewModelScope.launch(Dispatchers.Default) {
			updateMember(mangaId) { it.copy(isLoading = true, error = null) }
			try {
				val intent = MangaIntent(
					SavedStateHandle(mapOf(AppRouter.KEY_ID to mangaId)),
				)
				detailsLoadUseCase(intent, force).collect { details ->
					updateMember(mangaId) { member ->
						member.copy(
							manga = details.toManga(),
							chapters = details.allChapters,
							error = null,
						)
					}
				}
				updateMember(mangaId) { it.copy(isLoading = false) }
				val synced = runCatching {
					groupsRepository.syncTimelineWithMembers(groupId, favouriteSpace)
				}.getOrNull()
				if (synced != null && synced != _state.value.timeline) {
					val progress = calculateTrackingProgress(synced)
					val reading = calculateContinuePosition(synced)
					_state.update { it.copy(timeline = synced, trackingProgress = progress, continuePosition = reading) }
				}
			} catch (cancelled: CancellationException) {
				throw cancelled
			} catch (error: Throwable) {
				updateMember(mangaId) {
					it.copy(isLoading = false, error = error.message)
				}
			}
		}
	}

	private suspend fun refreshOverrides() {
		val snapshot = _state.value.members
		if (snapshot.isEmpty()) return
		val overrides = snapshot.associate { member ->
			member.member.mangaId to mangaDataRepository.getOverride(member.member.mangaId)
		}
		_state.update { current ->
			current.copy(
				members = current.members.map { member ->
					member.copy(manga = member.manga.withOverride(overrides[member.member.mangaId]))
				},
			)
		}
	}

	private fun updateMember(
		mangaId: Long,
		transform: (LibraryGroupDetailsMemberUi) -> LibraryGroupDetailsMemberUi,
	) {
		_state.update { current ->
			current.copy(
				members = current.members.map { member ->
					if (member.member.mangaId == mangaId) transform(member) else member
				},
			)
		}
	}

	fun saveGroupNote(note: String?) {
		val normalized = note?.trim()?.takeIf { it.isNotEmpty() }
		mangaNotesRepository.set(groupCoverStorageId(groupId), normalized)
		_state.update { it.copy(note = normalized) }
	}

	suspend fun saveChapterPersonal(
		member: LibraryGroupDetailsMemberUi,
		chapter: MangaChapter,
		rating: Int?,
		note: String?,
	) = withContext(Dispatchers.Default) {
		val key = resolveChapterPersonalKey(chapter, member.chapters)
		chapterPersonalRepository.set(member.manga, key, rating, note)
		val updatedMemberMap = chapterPersonalRepository.observe(member.member.mangaId).first()
		_state.update { current ->
			current.copy(
				personalMetadataByMember = current.personalMetadataByMember + (member.member.mangaId to updatedMemberMap),
			)
		}
	}

	fun setChaptersReadState(targets: Collection<Pair<Long, Long>>, isRead: Boolean) {
		if (targets.isEmpty()) return
		val byManga = targets.groupBy({ it.first }, { it.second })
		val updatedOverrides = _state.value.readOverridesByMember.toMutableMap()
		byManga.forEach { (mangaId, chapterIds) ->
			val existing = settings.getChapterReadOverrides(mangaId)
			val next = existing + chapterIds.associateWith { isRead }
			settings.setChapterReadOverrides(mangaId, next)
			updatedOverrides[mangaId] = next
		}
		_state.update { it.copy(readOverridesByMember = updatedOverrides) }
	}

	suspend fun downloadChapters(targets: Collection<Pair<LibraryGroupDetailsMemberUi, MangaChapter>>) =
		withContext(Dispatchers.Default) {
			val grouped = targets
				.filter { (_, chapter) -> chapter.source != org.koitharu.kotatsu.core.model.LocalMangaSource }
				.groupBy({ it.first }, { it.second.id })
			if (grouped.isEmpty()) return@withContext
			val tasks = grouped.map { (member, chapterIds) ->
				member.manga to DownloadTask(
					mangaId = member.manga.id,
					isPaused = false,
					isSilent = false,
					chaptersIds = chapterIds.distinct().toLongArray(),
					destination = null,
					format = null,
					allowMeteredNetwork = settings.allowDownloadOnMeteredNetwork != org.koitharu.kotatsu.core.prefs.TriStateOption.DISABLED,
					favouriteSpace = favouriteSpace,
				)
			}
			downloadScheduler.schedule(tasks)
		}

	suspend fun saveUnifiedOrder(orderedEntries: List<Pair<Long, Long>>) = withContext(Dispatchers.Default) {
		val orderedItems = orderedEntries.distinct().mapIndexed { index, (mangaId, chapterId) ->
			LibraryGroupTimelineItem(
				mangaId = mangaId,
				chapterId = chapterId,
				position = index,
			)
		}
		groupsRepository.replaceTimeline(
			groupId = groupId,
			orderedItems = orderedItems,
			space = favouriteSpace,
		)
		val progress = calculateTrackingProgress(orderedItems)
		val reading = calculateContinuePosition(orderedItems)
		_state.update { it.copy(timeline = orderedItems, trackingProgress = progress, continuePosition = reading) }
	}

	fun excludeChapter(mangaId: Long, chapterId: Long) {
		val updated = chapterOverridesStore.excludeChapter(groupId, favouriteSpace.dbValue, mangaId, chapterId)
		_state.update { it.copy(excludedChapters = updated) }
	}

	fun restoreExcludedChapters() {
		chapterOverridesStore.restoreExcludedChapters(groupId, favouriteSpace.dbValue)
		_state.update { it.copy(excludedChapters = emptySet()) }
	}

	fun setChapterSubtitle(mangaId: Long, chapterId: Long, subtitle: String?) {
		val updated = chapterOverridesStore.setChapterSubtitle(
			groupId = groupId,
			space = favouriteSpace.dbValue,
			mangaId = mangaId,
			chapterId = chapterId,
			subtitle = subtitle,
		)
		_state.update { it.copy(chapterSubtitleOverrides = updated) }
	}

	fun setMemberSubtitle(mangaId: Long, subtitle: String?) {
		val (updatedMembers, updatedChapters) = chapterOverridesStore.setMemberSubtitle(
			groupId = groupId,
			space = favouriteSpace.dbValue,
			mangaId = mangaId,
			subtitle = subtitle,
		)
		_state.update {
			it.copy(
				memberSubtitleOverrides = updatedMembers,
				chapterSubtitleOverrides = updatedChapters,
			)
		}
	}

	fun setMemberChapterSubtitles(mangaId: Long, subtitlesByChapterId: Map<Long, String>) {
		val (updatedMembers, updatedChapters) = chapterOverridesStore.setMemberChapterSubtitles(
			groupId = groupId,
			space = favouriteSpace.dbValue,
			mangaId = mangaId,
			subtitlesByChapterId = subtitlesByChapterId,
		)
		_state.update {
			it.copy(
				memberSubtitleOverrides = updatedMembers,
				chapterSubtitleOverrides = updatedChapters,
			)
		}
	}

	suspend fun setCoverUrl(coverUrl: String) = withContext(Dispatchers.Default) {
		val group = requireNotNull(_state.value.group) { "Library group is no longer available" }
		val normalized = coverUrl.trim().takeIf { it.isNotEmpty() }
			?: error("Cover URL cannot be empty")
		groupsRepository.updateGroup(group.id, group.title, normalized, favouriteSpace)
		_state.update { current ->
			current.copy(group = current.group?.copy(coverUrl = normalized))
		}
	}

	suspend fun clearCustomCover() = withContext(Dispatchers.Default) {
		val group = requireNotNull(_state.value.group) { "Library group is no longer available" }
		groupsRepository.updateGroup(group.id, group.title, null, favouriteSpace)
		_state.update { current ->
			current.copy(group = current.group?.copy(coverUrl = null))
		}
	}

	private suspend fun loadPersonalMetadata(
		memberIds: List<Long>,
	): Map<Long, Map<ChapterPersonalKey, ChapterPersonalMetadata>> {
		val result = HashMap<Long, Map<ChapterPersonalKey, ChapterPersonalMetadata>>(memberIds.size)
		for (mangaId in memberIds) {
			result[mangaId] = chapterPersonalRepository.observe(mangaId).first()
		}
		return result
	}

	private suspend fun loadHistories(memberIds: List<Long>): Map<Long, HistoryEntity> {
		val result = HashMap<Long, HistoryEntity>(memberIds.size)
		val dao = database.getHistoryDao()
		for (mangaId in memberIds) {
			dao.find(mangaId)?.takeIf { isGroupHistoryEligible(it, favouriteSpace) }?.let {
				result[mangaId] = it
			}
		}
		return result
	}

	private suspend fun loadBookmarkedKeys(memberIds: List<Long>): Set<Pair<Long, Long>> {
		val result = HashSet<Pair<Long, Long>>()
		val dao = database.getBookmarksDao()
		for (mangaId in memberIds) {
			dao.findAll(mangaId).forEach { entity ->
				result += mangaId to entity.chapterId
			}
		}
		return result
	}

	private fun groupCoverStorageId(id: Long): Long = Long.MIN_VALUE + id

	override fun onCleared() {
		memberJobs.values.forEach { it.cancel() }
		memberJobs.clear()
		super.onCleared()
	}
}
