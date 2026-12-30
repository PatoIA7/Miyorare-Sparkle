package org.koitharu.kotatsu.favourites.groups.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.prefs.VisualEffectLevel
import org.koitharu.kotatsu.core.ui.LocalMiyorareVisualPalette
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.util.StatusBarScrim
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.core.util.ext.mangaExtra
import org.koitharu.kotatsu.details.data.ChapterPersonalMetadata
import org.koitharu.kotatsu.details.data.MangaDetails
import org.koitharu.kotatsu.details.ui.ChapterNotesSummary
import org.koitharu.kotatsu.details.ui.ChapterPersonalNoteViewer
import org.koitharu.kotatsu.details.ui.DescriptionCard
import org.koitharu.kotatsu.details.ui.DetailsExpressiveActions
import org.koitharu.kotatsu.details.ui.ExpressiveBackdrop
import org.koitharu.kotatsu.details.ui.InlineChapterCard
import org.koitharu.kotatsu.details.ui.InlineChapterHeader
import org.koitharu.kotatsu.details.ui.ModernDetailsHero
import org.koitharu.kotatsu.details.ui.NoteCard
import org.koitharu.kotatsu.details.ui.PrimaryDetailsActions
import org.koitharu.kotatsu.details.ui.SCREEN_PADDING
import org.koitharu.kotatsu.details.ui.SectionHeader
import org.koitharu.kotatsu.details.ui.TagsSection
import org.koitharu.kotatsu.details.ui.detailsOverlayBorder
import org.koitharu.kotatsu.details.ui.detailsOverlayContainerColor
import org.koitharu.kotatsu.details.ui.detailsPilotGlassSurface
import org.koitharu.kotatsu.details.ui.isDetailsStyleActive
import org.koitharu.kotatsu.details.ui.luminanceIsLight
import org.koitharu.kotatsu.details.ui.model.ChapterListItem
import org.koitharu.kotatsu.details.ui.model.HistoryInfo
import org.koitharu.kotatsu.details.ui.resolveChapterPersonalKey
import org.koitharu.kotatsu.details.ui.shouldApplyDetailsPilotGlass
import org.koitharu.kotatsu.core.parser.favicon.faviconUri
import org.koitharu.kotatsu.core.ui.model.MangaOverride
import org.koitharu.kotatsu.core.util.ext.mangaSourceExtra
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroup
import org.koitharu.kotatsu.favourites.groups.tracking.LibraryGroupTracking
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.MangaTag
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblingInfo
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblingStatus

private data class GroupSourceSummary(
	val source: MangaSource,
	val count: Int,
)

private data class AggregatedGroupTag(
	val normalizedKey: String,
	val displayTag: MangaTag,
	val tagsBySource: List<MangaTag>,
)

internal data class UnifiedGroupChapterRow(
	val key: String,
	val member: LibraryGroupDetailsMemberUi,
	val chapter: MangaChapter,
	val item: ChapterListItem,
	val sequentialNumber: Int,
	val subtitle: String,
)

private enum class GroupFilterDialogMode {
	FILTER,
	SORT,
}

@Composable
fun LibraryGroupDetailsScreen(
	state: LibraryGroupDetailsState,
	imageLoader: ImageLoader,
	onBack: () -> Unit,
	onRetry: () -> Unit,
	onToggleMember: (Long) -> Unit,
	onRefreshMember: (Long) -> Unit,
	onOpenMember: (LibraryGroupDetailsMemberUi) -> Unit,
	onChapterClick: (LibraryGroupDetailsMemberUi, MangaChapter) -> Unit,
	onChapterDownloadClick: (LibraryGroupDetailsMemberUi, MangaChapter) -> Unit,
	onChapterPersonalClick: (LibraryGroupDetailsMemberUi, MangaChapter, ChapterListItem) -> Unit,
	onSelectMemberCover: (String) -> Unit,
	onPickCustomCover: () -> Unit,
	onResetCover: () -> Unit,
	onEditGroup: () -> Unit,
	onEditNote: () -> Unit,
	onAddMembers: () -> Unit,
	onContinueChapter: (LibraryGroupDetailsMemberUi, MangaChapter) -> Unit,
	onManagePlacement: () -> Unit,
	onOpenTracking: (Int) -> Unit,
	onManageTracking: () -> Unit,
	onSyncTracking: () -> Unit,
	onMarkChaptersRead: (List<Pair<Long, Long>>, Boolean) -> Unit,
	onDownloadAllChapters: (List<Pair<LibraryGroupDetailsMemberUi, MangaChapter>>) -> Unit,
	onSaveUnifiedOrder: (List<Pair<Long, Long>>) -> Unit,
	onExcludeChapter: (Long, Long) -> Unit,
	onRestoreExcludedChapters: () -> Unit,
	onSetChapterSubtitle: (Long, Long, String?) -> Unit,
	onSetMemberSubtitle: (Long, String?) -> Unit,
	onSetMemberChapterSubtitles: (Long, Map<Long, String>) -> Unit,
	onAuthorClick: (String) -> Unit = {},
	onTagClick: (MangaTag) -> Unit,
	onDeleteGroup: () -> Unit,
) {
	when {
		state.isLoading && state.group == null -> LoadingGroupState()
		state.group == null -> GroupErrorState(state.error, onRetry)
		else -> GroupExpressiveContent(
			state = state,
			imageLoader = imageLoader,
			onBack = onBack,
			onToggleMember = onToggleMember,
			onRefreshMember = onRefreshMember,
			onOpenMember = onOpenMember,
			onChapterClick = onChapterClick,
			onChapterDownloadClick = onChapterDownloadClick,
			onChapterPersonalClick = onChapterPersonalClick,
			onSelectMemberCover = onSelectMemberCover,
			onPickCustomCover = onPickCustomCover,
			onResetCover = onResetCover,
			onEditGroup = onEditGroup,
			onEditNote = onEditNote,
			onAddMembers = onAddMembers,
			onContinueChapter = onContinueChapter,
			onManagePlacement = onManagePlacement,
			onOpenTracking = onOpenTracking,
			onManageTracking = onManageTracking,
			onSyncTracking = onSyncTracking,
			onMarkChaptersRead = onMarkChaptersRead,
			onDownloadAllChapters = onDownloadAllChapters,
			onSaveUnifiedOrder = onSaveUnifiedOrder,
			onExcludeChapter = onExcludeChapter,
			onRestoreExcludedChapters = onRestoreExcludedChapters,
			onSetChapterSubtitle = onSetChapterSubtitle,
			onSetMemberSubtitle = onSetMemberSubtitle,
			onSetMemberChapterSubtitles = onSetMemberChapterSubtitles,
			onAuthorClick = onAuthorClick,
			onTagClick = onTagClick,
			onDeleteGroup = onDeleteGroup,
		)
	}
}

@Composable
private fun LoadingGroupState() {
	Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
		CircularProgressIndicator()
	}
}

@Composable
private fun GroupErrorState(error: String?, onRetry: () -> Unit) {
	Column(
		modifier = Modifier
			.fillMaxSize()
			.padding(24.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		Text(
			text = error?.takeIf { it.isNotBlank() } ?: stringResource(R.string.library_group_unavailable),
			style = MaterialTheme.typography.bodyLarge,
		)
		Spacer(Modifier.height(16.dp))
		Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
	}
}

@Composable
private fun GroupExpressiveContent(
	state: LibraryGroupDetailsState,
	imageLoader: ImageLoader,
	onBack: () -> Unit,
	onToggleMember: (Long) -> Unit,
	onRefreshMember: (Long) -> Unit,
	onOpenMember: (LibraryGroupDetailsMemberUi) -> Unit,
	onChapterClick: (LibraryGroupDetailsMemberUi, MangaChapter) -> Unit,
	onChapterDownloadClick: (LibraryGroupDetailsMemberUi, MangaChapter) -> Unit,
	onChapterPersonalClick: (LibraryGroupDetailsMemberUi, MangaChapter, ChapterListItem) -> Unit,
	onSelectMemberCover: (String) -> Unit,
	onPickCustomCover: () -> Unit,
	onResetCover: () -> Unit,
	onEditGroup: () -> Unit,
	onEditNote: () -> Unit,
	onAddMembers: () -> Unit,
	onContinueChapter: (LibraryGroupDetailsMemberUi, MangaChapter) -> Unit,
	onManagePlacement: () -> Unit,
	onOpenTracking: (Int) -> Unit,
	onManageTracking: () -> Unit,
	onSyncTracking: () -> Unit,
	onMarkChaptersRead: (List<Pair<Long, Long>>, Boolean) -> Unit,
	onDownloadAllChapters: (List<Pair<LibraryGroupDetailsMemberUi, MangaChapter>>) -> Unit,
	onSaveUnifiedOrder: (List<Pair<Long, Long>>) -> Unit,
	onExcludeChapter: (Long, Long) -> Unit,
	onRestoreExcludedChapters: () -> Unit,
	onSetChapterSubtitle: (Long, Long, String?) -> Unit,
	onSetMemberSubtitle: (Long, String?) -> Unit,
	onSetMemberChapterSubtitles: (Long, Map<Long, String>) -> Unit,
	onAuthorClick: (String) -> Unit,
	onTagClick: (MangaTag) -> Unit,
	onDeleteGroup: () -> Unit,
) {
	val group = requireNotNull(state.group)
	val context = LocalContext.current
	val scheme = MaterialTheme.colorScheme
	val palette = LocalMiyorareVisualPalette.current
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val lightMode = scheme.background.luminance() >= 0.5f
	val accentColor = if (palette.isModern && palette.adaptiveCustomBackground) {
		if (lightMode) {
			when (palette.effectLevel) {
				VisualEffectLevel.LIGHT -> palette.primary
				VisualEffectLevel.BALANCED -> lerp(palette.primary, palette.accent, 0.24f)
				VisualEffectLevel.FULL -> lerp(palette.primary, palette.accent, 0.40f)
			}
		} else {
			when (palette.effectLevel) {
				VisualEffectLevel.LIGHT -> palette.primary
				VisualEffectLevel.BALANCED -> lerp(palette.primary, palette.secondary, 0.34f)
				VisualEffectLevel.FULL -> lerp(palette.secondary, palette.accent, 0.24f)
			}
		}
	} else if (palette.isModern) {
		when (palette.effectLevel) {
			VisualEffectLevel.LIGHT -> scheme.primary
			VisualEffectLevel.BALANCED -> lerp(scheme.primary, palette.secondary, 0.28f)
			VisualEffectLevel.FULL -> palette.secondary
		}
	} else {
		scheme.primary
	}
	val screenSurface = if (palette.isModern) scheme.background else scheme.surface
	val isAccentReadable = if (lightMode) accentColor.luminance() <= 0.72f else accentColor.luminance() >= 0.25f
	val editActionColor = if (isAccentReadable) {
		if (lightMode) lerp(accentColor, Color.Black, 0.12f) else lerp(accentColor, Color.White, 0.22f)
	} else {
		scheme.onSurface
	}
	val hazeState = remember { HazeState() }
	val listState = rememberLazyListState()

	var chaptersExpanded by rememberSaveable(group.id) { mutableStateOf(true) }
	var isReorderMode by remember(group.id) { mutableStateOf(false) }
	var sortDescending by rememberSaveable(group.id) { mutableStateOf(false) }
	var filterUnreadOnly by rememberSaveable(group.id) { mutableStateOf(false) }
	var filterBookmarkedOnly by rememberSaveable(group.id) { mutableStateOf(false) }
	var filterDownloadedOnly by rememberSaveable(group.id) { mutableStateOf(false) }
	var activeDialogMode by remember { mutableStateOf<GroupFilterDialogMode?>(null) }
	var showMembersSheet by remember { mutableStateOf(false) }
	var showDistinctSources by remember { mutableStateOf(false) }
	var showCoverPickerDialog by remember(group.id) { mutableStateOf(false) }
	var topMenuExpanded by remember { mutableStateOf(false) }
	var noteChapter by remember(group.id) { mutableStateOf<ChapterListItem?>(null) }
	var editingSubtitleRow by remember(group.id) { mutableStateOf<UnifiedGroupChapterRow?>(null) }
	var pendingTagSourcePicker by remember(group.id) { mutableStateOf<AggregatedGroupTag?>(null) }
	var draggingKey by remember { mutableStateOf<String?>(null) }
	var draggingOffsetY by remember { mutableFloatStateOf(0f) }

	val aggregatedTags = remember(state.members) {
		val grouped = LinkedHashMap<String, MutableMap<String, MangaTag>>()
		state.members.forEach { member ->
			member.manga.tags.forEach { tag ->
				val trimmed = tag.title.trim()
				if (trimmed.isEmpty()) return@forEach
				val key = trimmed.lowercase(Locale.ROOT)
				val bySource = grouped.getOrPut(key) { LinkedHashMap() }
				bySource.putIfAbsent(tag.source.name, tag)
			}
		}
		grouped.map { (key, bySource) ->
			val entries = bySource.values.toList()
			AggregatedGroupTag(
				normalizedKey = key,
				displayTag = entries.first(),
				tagsBySource = entries,
			)
		}
	}
	val aggregatedTagByKey = remember(aggregatedTags) {
		aggregatedTags.associateBy { it.normalizedKey }
	}
	val tagChips = remember(aggregatedTags) {
		aggregatedTags.map { entry ->
			ChipsView.ChipModel(
				title = entry.displayTag.title.trim(),
				data = entry.displayTag,
			)
		}
	}

	val membersById = remember(state.members) { state.members.associateBy { it.member.mangaId } }

	// Build unified timeline strictly in the UI layer; source manga/chapter DB records are never modified.
	val baseUnifiedRows = remember(
		state.members,
		state.timeline,
		state.personalMetadataByMember,
		state.readOverridesByMember,
		state.historyByMember,
		state.bookmarkedKeys,
		state.excludedChapters,
		state.chapterSubtitleOverrides,
		state.memberSubtitleOverrides,
		state.continuePosition,
	) {
		val orderedPairs = ArrayList<Pair<LibraryGroupDetailsMemberUi, MangaChapter>>()
		val seen = HashSet<Pair<Long, Long>>()
		state.timeline.forEach { item ->
			val pair = item.mangaId to item.chapterId
			if (pair in state.excludedChapters) return@forEach
			val member = membersById[item.mangaId] ?: return@forEach
			val chapter = member.chapters.firstOrNull { it.id == item.chapterId } ?: return@forEach
			if (seen.add(pair)) {
				orderedPairs += member to chapter
			}
		}
		state.members.forEach { member ->
			member.chapters.distinctBy { it.id }.forEach { chapter ->
				val pair = member.member.mangaId to chapter.id
				if (pair in state.excludedChapters) return@forEach
				if (seen.add(pair)) {
					orderedPairs += member to chapter
				}
			}
		}

		val availableChapterIds = orderedPairs.mapTo(HashSet()) { (m, c) -> m.member.mangaId to c.id }
		val continueEntry = selectGroupContinueEntry(state.timeline, state.continuePosition, availableChapterIds)
		val continuePair = continueEntry?.let { it.mangaId to it.chapterId }

		orderedPairs.mapIndexed { index, (member, chapter) ->
			val mangaId = member.member.mangaId
			val personalKey = resolveChapterPersonalKey(chapter, member.chapters)
			val personal = state.personalMetadataByMember[mangaId]?.get(personalKey) ?: ChapterPersonalMetadata()
			val override = state.readOverridesByMember[mangaId]?.get(chapter.id)
			val history = state.historyByMember[mangaId]
			val isCurrent = continuePair == (mangaId to chapter.id) || (continuePair == null && index == 0)
			val isReadByHistory = if (history != null) {
				val memberIndex = member.chapters.indexOfFirst { it.id == chapter.id }
				val histIndex = member.chapters.indexOfFirst { it.id == history.chapterId }
				if (histIndex >= 0 && memberIndex >= 0) memberIndex <= histIndex else false
			} else {
				false
			}
			val isRead = override ?: isReadByHistory
			val isBookmarked = (mangaId to chapter.id) in state.bookmarkedKeys
			var flags: Byte = 0
			if (!isRead) flags = (flags.toInt() or ChapterListItem.FLAG_UNREAD.toInt()).toByte()
			if (isCurrent) flags = (flags.toInt() or ChapterListItem.FLAG_CURRENT.toInt()).toByte()
			if (isBookmarked) flags = (flags.toInt() or ChapterListItem.FLAG_BOOKMARKED.toInt()).toByte()
			val item = ChapterListItem(
				chapter = chapter,
				flags = flags,
				personalKey = personalKey,
				personalMetadata = personal,
			)
			val resolvedSubtitle = state.chapterSubtitleOverrides[mangaId to chapter.id]
				?: state.memberSubtitleOverrides[mangaId]
				?: member.member.displayTitle
			UnifiedGroupChapterRow(
				key = "group_ch_${mangaId}_${chapter.id}",
				member = member,
				chapter = chapter,
				item = item,
				sequentialNumber = index + 1,
				subtitle = resolvedSubtitle,
			)
		}
	}

	// Mutable reorder draft active while Reorder Mode is toggled on.
	val reorderDraft = remember(baseUnifiedRows, isReorderMode) {
		mutableStateListOf<UnifiedGroupChapterRow>().apply { addAll(baseUnifiedRows) }
	}

	val workingRows = if (isReorderMode) reorderDraft.toList() else baseUnifiedRows

	// Smart cover: custom cover if set; otherwise automatically use the cover of the manga currently at Chapter 1.
	val firstChapterMember = workingRows.firstOrNull()?.member ?: state.members.firstOrNull()
	val customCover = group.coverUrl?.takeIf { it.isNotBlank() }
	val smartCoverUrl = customCover
		?: firstChapterMember?.manga?.coverUrl?.takeIf { it.isNotBlank() }
		?: firstChapterMember?.member?.displayCoverUrl
	val heroManga = remember(group, firstChapterMember, smartCoverUrl) {
		val template = firstChapterMember?.manga ?: return@remember null
		template.copy(
			title = group.title,
			altTitles = group.alternativeTitle?.takeIf { it.isNotBlank() }?.let { setOf(it) } ?: emptySet(),
			authors = group.author?.takeIf { it.isNotBlank() }?.let { setOf(it) } ?: emptySet(),
			description = group.description,
			coverUrl = smartCoverUrl,
			largeCoverUrl = smartCoverUrl,
		)
	}
	val heroDetails = remember<MangaDetails?>(heroManga, group) {
		heroManga?.let {
			val authorOverride = group.author?.takeIf { a -> a.isNotBlank() }
			val artistOverride = group.artist?.takeIf { a -> a.isNotBlank() }
			MangaDetails(
				manga = it,
				localManga = null,
				override = if (authorOverride != null || artistOverride != null) {
					MangaOverride(
						coverUrl = null,
						title = null,
						contentRating = null,
						author = authorOverride,
						artist = artistOverride,
						description = null,
					)
				} else {
					null
				},
				description = group.description,
				isLoaded = true,
			)
		}
	}
	val heroScrobblings = remember(state.scrobblings, state.tracking, smartCoverUrl, group.id) {
		if (state.scrobblings.isNotEmpty()) {
			state.scrobblings
		} else {
			state.tracking.map { item ->
				ScrobblingInfo(
					scrobbler = item.service,
					mangaId = group.id,
					targetId = item.targetId,
					status = parseScrobblingStatus(item.status),
					chapter = item.progress,
					totalChapters = 0,
					comment = item.comment,
					rating = item.rating,
					title = item.targetTitle,
					coverUrl = smartCoverUrl.orEmpty(),
					description = null,
					externalUrl = item.targetUrl.orEmpty(),
				)
			}
		}
	}

	// Filter & sort applied strictly over the unified sequential list (disabled during drag-reorder mode).
	val isFilterActive = filterUnreadOnly || filterBookmarkedOnly || filterDownloadedOnly
	val visibleRows = remember(
		workingRows,
		isReorderMode,
		sortDescending,
		filterUnreadOnly,
		filterBookmarkedOnly,
		filterDownloadedOnly,
	) {
		val seqList = workingRows.mapIndexed { idx, row -> row.copy(sequentialNumber = idx + 1) }
		if (isReorderMode) {
			seqList
		} else {
			val filtered = seqList.filter { row ->
				(!filterUnreadOnly || row.item.isUnread) &&
					(!filterBookmarkedOnly || row.item.isBookmarked) &&
					(!filterDownloadedOnly || row.item.isDownloaded)
			}
			if (sortDescending) filtered.asReversed() else filtered
		}
	}

	val chapterNotesSummary = remember(baseUnifiedRows) {
		val entries = baseUnifiedRows.mapNotNull { row ->
			val rating = row.item.personalMetadata.rating?.takeIf { it > 0 }
			val note = row.item.personalMetadata.note?.trim()?.takeIf { it.isNotEmpty() }
			if (rating != null || note != null) {
				row.item.copy(
					chapter = row.chapter.copy(
						number = row.sequentialNumber.toFloat(),
					),
				)
			} else null
		}
		val ratings = entries.mapNotNull { it.personalMetadata.rating?.takeIf { r -> r > 0 } }
		val avg = if (ratings.isNotEmpty()) ratings.average().toFloat() else null
		ChapterNotesSummary(entries = entries, averageRating = avg)
	}

	val continueRow = remember(baseUnifiedRows, state.continuePosition) {
		baseUnifiedRows.firstOrNull { it.item.isCurrent } ?: baseUnifiedRows.firstOrNull()
	}
	val hasStartedReading = state.historyByMember.isNotEmpty()
	val historyInfo = remember(baseUnifiedRows, hasStartedReading, continueRow) {
		HistoryInfo(
			totalChapters = baseUnifiedRows.size,
			currentChapter = if (hasStartedReading) (continueRow?.sequentialNumber ?: 1) - 1 else -1,
			history = null,
			isIncognitoMode = false,
			isChapterMissing = false,
			canDownload = false,
			estimatedTime = null,
		)
	}

	val distinctSources = remember(state.members) {
		state.members
			.groupBy { it.manga.source }
			.map { (source, members) -> GroupSourceSummary(source = source, count = members.size) }
	}

	val dummyActions = remember(group.id, state.tracking, onOpenTracking, onAuthorClick) {
		DetailsExpressiveActions(
			onCoverClick = { showCoverPickerDialog = true },
			onTitleClick = {},
			onSourceClick = { showDistinctSources = true },
			onLocalClick = {},
			onFavoriteClick = {},
			onFavoriteLongClick = {},
			onAuthorClick = onAuthorClick,
			onTagClick = { _: MangaTag -> },
			onScrobblingMore = { onOpenTracking(0) },
			onScrobblingCardClick = { index -> onOpenTracking(index) },
			onRelatedMore = {},
			onRelatedClick = {},
			onRelatedMangaClick = {},
			onRelatedKeywordMore = { _, _ -> },
			onRelatedDiscoveryRequested = {},
			onGenreRecommendationsVisibilityChanged = {},
			onReadClick = {},
			onIncognitoClick = {},
			onForgetHistoryClick = {},
			onChaptersClick = {},
			onChapterOptionsClick = {},
			onChapterOptionsSetDefaultClick = {},
			onChapterOptionsResetClick = {},
			onChapterClick = {},
			onChapterDownloadClick = {},
			onTrackerPeopleRequested = {},
			onTrackerPeopleRetry = {},
			onTrackerPeopleRefresh = {},
			onTrackerRecommendationsRequested = {},
			onTrackerRecommendationsRetry = {},
			onTrackerRecommendationsRefresh = {},
			onTrackerRecommendationClick = {},
			onTrackerRecommendationProvider = {},
			onMangaUpdatesProgressRetry = {},
			onChapterPersonalClick = {},
		)
	}

	val statusBarBrush = remember(screenSurface, palette.isModern) {
		if (palette.isModern) {
			Brush.verticalGradient(
				0f to screenSurface.copy(alpha = 0.68f),
				0.72f to screenSurface.copy(alpha = 0.28f),
				1f to Color.Transparent,
			)
		} else {
			val stops = StatusBarScrim.alphas
			Brush.verticalGradient(
				*stops.mapIndexed { i, a ->
					i / stops.lastIndex.toFloat() to screenSurface.copy(alpha = a / 255f)
				}.toTypedArray(),
			)
		}
	}

	val density = LocalDensity.current
	val estimatedRowHeightPx = remember(density) { with(density) { 64.dp.toPx() } }
	val topMenuDark = scheme.background.luminanceIsLight().not()
	val topMenuApplyStyle = surfaceConfig.isDetailsStyleActive()

	CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(if (palette.isModern) Color.Transparent else screenSurface),
		) {
			if (smartCoverUrl != null) {
				ExpressiveBackdrop(
					url = smartCoverUrl,
					manga = heroManga,
					imageLoader = imageLoader,
					surface = screenSurface,
					blurAmount = 22,
					material = null,
					hazeState = hazeState,
				)
			}

			LazyColumn(
				state = listState,
				modifier = Modifier.fillMaxSize(),
				horizontalAlignment = Alignment.CenterHorizontally,
			) {
				item(contentType = "top-spacer") {
					Spacer(Modifier.height(if (palette.isModern) 88.dp else 96.dp))
				}

				if (heroManga != null) {
					item(contentType = "hero") {
						val sourceLabel = when (distinctSources.size) {
							0 -> null
							1 -> distinctSources.first().source.getTitle(context)
							else -> context.resources.getQuantityString(
								R.plurals.library_group_sources,
								distinctSources.size,
								distinctSources.size,
							)
						}
						ModernDetailsHero(
							centered = false,
							manga = heroManga,
							details = heroDetails,
							displayTitle = group.title,
							sourceTitle = sourceLabel,
							useGenericSourceIcon = distinctSources.size > 1,
							scrobblings = heroScrobblings,
							accent = accentColor,
							imageLoader = imageLoader,
							coverUrl = smartCoverUrl,
							hazeState = hazeState,
							actions = dummyActions,
						)
					}

					item(contentType = "primary-actions") {
						Spacer(Modifier.height(8.dp))
						val assignedCategoryNames = remember(group.categoryIds, state.categories) {
							state.categories
								.filter { it.id in group.categoryIds }
								.map { it.title }
						}
						val categoryLabel = when {
							assignedCategoryNames.isNotEmpty() -> assignedCategoryNames.joinToString()
							group.categoryIds.isNotEmpty() -> stringResource(R.string.library_group_in_favourites)
							else -> stringResource(R.string.add_to_favourites)
						}
						PrimaryDetailsActions(
							favouriteLabel = categoryLabel,
							isFavourite = group.categoryIds.isNotEmpty(),
							historyInfo = historyInfo,
							isLoading = state.members.any { it.isLoading } && baseUnifiedRows.isEmpty(),
							accent = accentColor,
							onFavouriteClick = onManagePlacement,
							onFavouriteLongClick = onManagePlacement,
							onReadClick = {
								continueRow?.let { onContinueChapter(it.member, it.chapter) }
							},
							hazeState = hazeState,
						)
					}

					val trimmedNote = state.note?.trim()?.takeIf { it.isNotEmpty() }
					item(key = "group-note:${group.id}", contentType = "note") {
						if (trimmedNote != null || chapterNotesSummary.entries.isNotEmpty()) {
							NoteCard(
								note = trimmedNote,
								chapterNotes = chapterNotesSummary,
								accent = accentColor,
								onEditClick = onEditNote,
								onChapterClick = { item ->
									val target = baseUnifiedRows.firstOrNull {
										it.chapter.id == item.chapter.id && it.chapter.url == item.chapter.url
									}
									if (target != null) {
										onChapterPersonalClick(target.member, target.chapter, target.item)
									}
								},
								onChapterLongClick = { item ->
									val target = baseUnifiedRows.firstOrNull {
										it.chapter.id == item.chapter.id && it.chapter.url == item.chapter.url
									}
									if (target != null) {
										onChapterPersonalClick(target.member, target.chapter, target.item)
									}
								},
								hazeState = hazeState,
							)
						}
					}

					item(contentType = "description") {
						DescriptionCard(
							description = group.description,
							manga = heroManga,
							details = heroDetails,
							accent = accentColor,
							hazeState = hazeState,
						)
					}

					if (tagChips.isNotEmpty()) {
						item(contentType = "genres") {
							TagsSection(
								tags = tagChips,
								accent = accentColor,
								onTagClick = { clickedTag ->
									val entry = aggregatedTagByKey[clickedTag.title.trim().lowercase(Locale.ROOT)]
									val sourceTags = entry?.tagsBySource.orEmpty()
									if (sourceTags.size <= 1) {
										onTagClick(sourceTags.firstOrNull() ?: clickedTag)
									} else {
										pendingTagSourcePicker = entry
									}
								},
								hazeState = hazeState,
							)
						}
					}

					item(contentType = "chapters-header") {
						InlineChapterHeader(
							visibleCount = visibleRows.size,
							totalCount = baseUnifiedRows.size,
							isFilterActive = isFilterActive,
							accent = accentColor,
							onFilter = { activeDialogMode = GroupFilterDialogMode.FILTER },
							onSort = { activeDialogMode = GroupFilterDialogMode.SORT },
							onDisplay = { activeDialogMode = GroupFilterDialogMode.SORT },
							onManage = {
								if (isReorderMode) {
									onSaveUnifiedOrder(reorderDraft.map { it.member.member.mangaId to it.chapter.id })
								}
								isReorderMode = !isReorderMode
							},
							onSetDefault = {
								sortDescending = false
								filterUnreadOnly = false
								filterBookmarkedOnly = false
								filterDownloadedOnly = false
							},
							onReset = {
								sortDescending = false
								filterUnreadOnly = false
								filterBookmarkedOnly = false
								filterDownloadedOnly = false
							},
							expanded = chaptersExpanded,
							onToggleExpanded = { chaptersExpanded = !chaptersExpanded },
							isReorderMode = isReorderMode,
							onToggleReorder = {
								if (isReorderMode) {
									onSaveUnifiedOrder(reorderDraft.map { it.member.member.mangaId to it.chapter.id })
								}
								isReorderMode = !isReorderMode
							},
						)
					}

					if (chaptersExpanded) {
						if (isReorderMode && state.excludedChapters.isNotEmpty()) {
							item(key = "restore-excluded-chapters", contentType = "chapters-restore") {
								Row(
									modifier = Modifier
										.fillMaxWidth()
										.padding(horizontal = SCREEN_PADDING, vertical = 2.dp),
									horizontalArrangement = Arrangement.Start,
								) {
									TextButton(
										onClick = onRestoreExcludedChapters,
										contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
									) {
										Icon(
											painter = painterResource(R.drawable.ic_refresh),
											contentDescription = null,
											tint = editActionColor,
											modifier = Modifier.size(16.dp),
										)
										Spacer(Modifier.width(6.dp))
										Text(
											text = stringResource(
												R.string.library_group_restore_removed_chapters,
												state.excludedChapters.size,
											),
											style = MaterialTheme.typography.labelLarge,
											color = editActionColor,
										)
									}
								}
							}
						}

						itemsIndexed(
							items = visibleRows,
							key = { _, row -> row.key },
							contentType = { _, _ -> "chapter" },
						) { index, row ->
							val isDraggingThis = draggingKey == row.key
							Box(
								modifier = Modifier
									.fillMaxWidth()
									.zIndex(if (isDraggingThis) 10f else 0f)
									.graphicsLayer {
										if (isDraggingThis) {
											translationY = draggingOffsetY
											scaleX = 1.02f
											scaleY = 1.02f
										}
									},
							) {
								InlineChapterCard(
									item = row.item,
									visualEffectLevel = palette.effectLevel,
									accent = accentColor,
									onClick = {
										if (isReorderMode) {
											editingSubtitleRow = row
										} else {
											onChapterClick(row.member, row.chapter)
										}
									},
									onLongClick = {
										if (!isReorderMode) onChapterPersonalClick(row.member, row.chapter, row.item)
									},
									onDownloadClick = { onChapterDownloadClick(row.member, row.chapter) },
									onManageClick = { showMembersSheet = true },
									onPersonalClick = { onChapterPersonalClick(row.member, row.chapter, row.item) },
									onNoteClick = { noteChapter = row.item },
									hazeState = hazeState,
									titleOverride = stringResource(R.string.chapter_number, row.sequentialNumber.toString()),
									subtitleOverride = row.subtitle,
									trailingDragHandle = if (isReorderMode) {
										{
											Row(
												verticalAlignment = Alignment.CenterVertically,
												horizontalArrangement = Arrangement.spacedBy(10.dp),
											) {
												IconButton(
													onClick = { editingSubtitleRow = row },
													modifier = Modifier.size(36.dp),
												) {
													Icon(
														painter = painterResource(R.drawable.ic_edit),
														contentDescription = stringResource(R.string.library_group_edit_subtitle_action),
														tint = scheme.onSurfaceVariant,
														modifier = Modifier.size(18.dp),
													)
												}
												IconButton(
													onClick = { onExcludeChapter(row.member.member.mangaId, row.chapter.id) },
													modifier = Modifier.size(36.dp),
												) {
													Icon(
														painter = painterResource(R.drawable.ic_delete),
														contentDescription = stringResource(R.string.library_group_remove_chapter_action),
														tint = scheme.error,
														modifier = Modifier.size(18.dp),
													)
												}
												Box(
													modifier = Modifier
														.size(40.dp)
														.pointerInput(row.key) {
															detectDragGestures(
																onDragStart = {
																	draggingKey = row.key
																	draggingOffsetY = 0f
																},
																onDragEnd = {
																	draggingKey = null
																	draggingOffsetY = 0f
																},
																onDragCancel = {
																	draggingKey = null
																	draggingOffsetY = 0f
																},
																onDrag = { change, dragAmount ->
																	change.consume()
																	draggingOffsetY += dragAmount.y
																	val currentIdx = reorderDraft.indexOfFirst { it.key == row.key }
																	if (currentIdx >= 0) {
																		val deltaPositions = (draggingOffsetY / estimatedRowHeightPx).toInt()
																		if (deltaPositions != 0) {
																			val targetIdx = (currentIdx + deltaPositions).coerceIn(0, reorderDraft.lastIndex)
																			if (targetIdx != currentIdx) {
																				val item = reorderDraft.removeAt(currentIdx)
																				reorderDraft.add(targetIdx, item)
																				draggingOffsetY -= (targetIdx - currentIdx) * estimatedRowHeightPx
																			}
																		}
																	}
																},
															)
														},
													contentAlignment = Alignment.Center,
												) {
													Icon(
														painter = painterResource(R.drawable.ic_reorder_handle),
														contentDescription = stringResource(R.string.library_group_drag_hint),
														tint = scheme.onSurface.copy(alpha = 0.85f),
														modifier = Modifier.size(22.dp),
													)
												}
											}
										}
									} else null,
								)
							}
						}

						if (visibleRows.isEmpty()) {
							item(contentType = "chapters-empty") {
								Column(
									modifier = Modifier
										.fillMaxWidth()
										.padding(horizontal = SCREEN_PADDING, vertical = 14.dp),
									horizontalAlignment = Alignment.CenterHorizontally,
								) {
									if (state.members.any { it.isLoading }) {
										CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
									} else {
										Text(
											text = stringResource(
												if (isFilterActive) R.string.chapters_empty_filtered
												else R.string.library_group_no_chapters,
											),
											style = MaterialTheme.typography.bodyMedium,
											color = scheme.onSurfaceVariant,
										)
										if (isFilterActive) {
											TextButton(onClick = {
												filterUnreadOnly = false
												filterBookmarkedOnly = false
												filterDownloadedOnly = false
											}) {
												Text(stringResource(R.string.reset_filter))
											}
										}
									}
								}
							}
						}
					}

					// Tracking section below the chapters (matching DetailsExpressiveScreen.kt ScrobblingSection)
					if (state.tracking.isNotEmpty()) {
						item(key = "tracking", contentType = "scrobbling") {
							GroupTrackingSection(
								tracking = state.tracking,
								groupProgress = state.trackingProgress,
								accent = accentColor,
								onManage = onManageTracking,
								onSync = onSyncTracking,
								hazeState = hazeState,
							)
						}
					}
				}

				item(contentType = "bottom-spacer") {
					Spacer(Modifier.height(48.dp))
				}
			}

			// Floating transparent top bar matching DetailsExpressiveActivity
			Box(
				modifier = Modifier
					.align(Alignment.TopCenter)
					.fillMaxWidth()
					.background(statusBarBrush)
					.statusBarsPadding()
					.padding(horizontal = 4.dp, vertical = 4.dp),
			) {
				Row(
					modifier = Modifier.fillMaxWidth(),
					verticalAlignment = Alignment.CenterVertically,
				) {
					IconButton(onClick = onBack) {
						Icon(
							painter = painterResource(R.drawable.ic_arrow_back),
							contentDescription = stringResource(androidx.appcompat.R.string.abc_action_bar_up_description),
							tint = scheme.onSurface,
						)
					}
					Spacer(Modifier.weight(1f))
					IconButton(
						onClick = {
							onDownloadAllChapters(baseUnifiedRows.map { it.member to it.chapter })
						},
					) {
						Icon(
							painter = painterResource(R.drawable.ic_download),
							contentDescription = stringResource(R.string.download),
							tint = scheme.onSurface,
						)
					}
					IconButton(
						onClick = {
							val shareText = buildString {
								append(group.title)
								group.description?.trim()?.takeIf { it.isNotEmpty() }?.let {
									append("\n\n")
									append(it)
								}
							}
							val sendIntent = Intent(Intent.ACTION_SEND).apply {
								type = "text/plain"
								putExtra(Intent.EXTRA_SUBJECT, group.title)
								putExtra(Intent.EXTRA_TEXT, shareText)
							}
							context.startActivity(Intent.createChooser(sendIntent, group.title))
						},
					) {
						Icon(
							painter = painterResource(R.drawable.ic_share),
							contentDescription = stringResource(R.string.share),
							tint = scheme.onSurface,
						)
					}
					Box {
						IconButton(onClick = { topMenuExpanded = true }) {
							Icon(
								painter = painterResource(R.drawable.ic_more_vert),
								contentDescription = stringResource(R.string.library_group_more_actions),
								tint = scheme.onSurface,
							)
						}
						DropdownMenu(
							expanded = topMenuExpanded,
							onDismissRequest = { topMenuExpanded = false },
							tonalElevation = if (topMenuApplyStyle) 0.dp else 3.dp,
							shadowElevation = if (topMenuApplyStyle && surfaceConfig.entireUi.isGlass) 2.dp else 3.dp,
							containerColor = if (topMenuApplyStyle) {
								surfaceConfig.detailsOverlayContainerColor(
									baseColor = scheme.surfaceContainer,
									darkTheme = topMenuDark,
									accent = accentColor,
									hasScrim = false,
								)
							} else {
								scheme.surfaceContainer
							},
							border = if (topMenuApplyStyle) {
								surfaceConfig.detailsOverlayBorder(darkTheme = topMenuDark, accent = accentColor)
							} else null,
						) {
							DropdownMenuItem(
								text = { Text(stringResource(R.string.library_group_tracking)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_sync), null, Modifier.size(20.dp)) },
								onClick = { topMenuExpanded = false; onOpenTracking(0) },
							)
							DropdownMenuItem(
								text = { Text(stringResource(R.string.library_group_placement)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_heart_outline), null, Modifier.size(20.dp)) },
								onClick = { topMenuExpanded = false; onManagePlacement() },
							)
							DropdownMenuItem(
								text = { Text(stringResource(R.string.mark_as_read)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_eye_check), null, Modifier.size(20.dp)) },
								onClick = {
									topMenuExpanded = false
									onMarkChaptersRead(
										baseUnifiedRows.map { it.member.member.mangaId to it.chapter.id },
										true,
									)
								},
							)
							DropdownMenuItem(
								text = { Text(stringResource(R.string.mark_as_unread)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_eye_off), null, Modifier.size(20.dp)) },
								onClick = {
									topMenuExpanded = false
									onMarkChaptersRead(
										baseUnifiedRows.map { it.member.member.mangaId to it.chapter.id },
										false,
									)
								},
							)
							DropdownMenuItem(
								text = { Text(stringResource(R.string.download)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_download), null, Modifier.size(20.dp)) },
								onClick = {
									topMenuExpanded = false
									onDownloadAllChapters(baseUnifiedRows.map { it.member to it.chapter })
								},
							)
							DropdownMenuItem(
								text = { Text(stringResource(R.string.library_group_edit)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_edit), null, Modifier.size(20.dp)) },
								onClick = { topMenuExpanded = false; onEditGroup() },
							)
							DropdownMenuItem(
								text = { Text(stringResource(R.string.details_notes)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_export_notes), null, Modifier.size(20.dp)) },
								onClick = { topMenuExpanded = false; onEditNote() },
							)
							HorizontalDivider()
							DropdownMenuItem(
								text = { Text(stringResource(R.string.library_group_members_section)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_list), null, Modifier.size(20.dp)) },
								onClick = { topMenuExpanded = false; showMembersSheet = true },
							)
							DropdownMenuItem(
								text = { Text(stringResource(R.string.library_group_add_members)) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp)) },
								onClick = { topMenuExpanded = false; onAddMembers() },
							)
							DropdownMenuItem(
								text = { Text(stringResource(R.string.library_group_delete), color = scheme.error) },
								leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(20.dp), tint = scheme.error) },
								onClick = { topMenuExpanded = false; onDeleteGroup() },
							)
						}
					}
				}
			}
		}
	}

	noteChapter?.let { chapter ->
		ChapterPersonalNoteViewer(item = chapter, onDismiss = { noteChapter = null })
	}

	editingSubtitleRow?.let { row ->
		val originalChapterTitle = row.chapter.title?.trim()?.takeIf { it.isNotEmpty() }
		FrostedEditChapterSubtitleDialog(
			initialSubtitle = row.subtitle,
			originalChapterTitle = originalChapterTitle,
			accent = accentColor,
			onSave = { newText, applyToAll, useRealTitle ->
				val mangaId = row.member.member.mangaId
				if (useRealTitle && originalChapterTitle != null) {
					if (applyToAll) {
						val subtitlesByChapterId = row.member.chapters.mapNotNull { ch ->
							val realTitle = ch.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
							ch.id to realTitle
						}.toMap()
						onSetMemberChapterSubtitles(mangaId, subtitlesByChapterId)
					} else {
						onSetChapterSubtitle(mangaId, row.chapter.id, originalChapterTitle)
					}
				} else {
					if (applyToAll) {
						onSetMemberSubtitle(mangaId, newText)
					} else {
						onSetChapterSubtitle(mangaId, row.chapter.id, newText)
					}
				}
				editingSubtitleRow = null
			},
			onDismiss = { editingSubtitleRow = null },
		)
	}

	activeDialogMode?.let { mode ->
		FrostedGroupChapterOptionsDialog(
			mode = mode,
			sortDescending = sortDescending,
			unreadOnly = filterUnreadOnly,
			bookmarkedOnly = filterBookmarkedOnly,
			downloadedOnly = filterDownloadedOnly,
			onSortChange = { sortDescending = it },
			onUnreadChange = { filterUnreadOnly = it },
			onBookmarkedChange = { filterBookmarkedOnly = it },
			onDownloadedChange = { filterDownloadedOnly = it },
			onDismiss = { activeDialogMode = null },
		)
	}

	pendingTagSourcePicker?.let { entry ->
		FrostedTagSourcePickerDialog(
			tagTitle = entry.displayTag.title.trim(),
			sourceTags = entry.tagsBySource,
			accent = accentColor,
			onSelect = { selectedTag ->
				pendingTagSourcePicker = null
				onTagClick(selectedTag)
			},
			onDismiss = { pendingTagSourcePicker = null },
		)
	}

	if (showCoverPickerDialog) {
		FrostedGroupCoverPickerDialog(
			members = state.members,
			activeCoverUrl = smartCoverUrl,
			hasManualOverride = customCover != null,
			accent = accentColor,
			imageLoader = imageLoader,
			onSelectMemberCover = { selectedUrl ->
				showCoverPickerDialog = false
				onSelectMemberCover(selectedUrl)
			},
			onPickCustomImage = {
				showCoverPickerDialog = false
				onPickCustomCover()
			},
			onResetAutomatic = {
				showCoverPickerDialog = false
				onResetCover()
			},
			onDismiss = { showCoverPickerDialog = false },
		)
	}

	if (showMembersSheet) {
		SourceEntriesSheet(
			members = state.members,
			accent = accentColor,
			onDismiss = { showMembersSheet = false },
			onToggleMember = onToggleMember,
			onRefreshMember = onRefreshMember,
			onOpenMember = onOpenMember,
			onChapterClick = onChapterClick,
		)
	}

	if (showDistinctSources) {
		DistinctSourcesSheet(
			sources = distinctSources,
			imageLoader = imageLoader,
			accent = accentColor,
			onDismiss = { showDistinctSources = false },
		)
	}
}

@Composable
private fun FrostedGroupCoverPickerDialog(
	members: List<LibraryGroupDetailsMemberUi>,
	activeCoverUrl: String?,
	hasManualOverride: Boolean,
	accent: Color,
	imageLoader: ImageLoader,
	onSelectMemberCover: (String) -> Unit,
	onPickCustomImage: () -> Unit,
	onResetAutomatic: () -> Unit,
	onDismiss: () -> Unit,
) {
	val context = LocalContext.current
	val scheme = MaterialTheme.colorScheme
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val darkTheme = scheme.background.luminanceIsLight().not()
	val applyStyle = surfaceConfig.isDetailsStyleActive()
	val shape = RoundedCornerShape(24.dp)
	val containerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainerHigh,
			darkTheme = darkTheme,
			accent = accent,
			minSolidAlpha = 0.92f,
			hasScrim = true,
		)
	} else {
		scheme.surfaceContainerHigh
	}
	val border = if (applyStyle) {
		surfaceConfig.detailsOverlayBorder(darkTheme = darkTheme, accent = accent)
	} else null

	val memberCoverOptions = remember(members) {
		members.mapNotNull { member ->
			val url = member.manga.coverUrl?.takeIf { it.isNotBlank() }
				?: member.member.displayCoverUrl?.takeIf { it.isNotBlank() }
				?: return@mapNotNull null
			member to url
		}
	}
	var showMemberCovers by remember { mutableStateOf(false) }

	Dialog(
		onDismissRequest = onDismiss,
		properties = DialogProperties(usePlatformDefaultWidth = false),
	) {
		Surface(
			shape = shape,
			color = containerColor,
			border = border,
			modifier = Modifier
				.padding(horizontal = 24.dp)
				.widthIn(min = 280.dp, max = 330.dp)
				.fillMaxWidth(),
		) {
			Column(Modifier.padding(20.dp)) {
				if (!showMemberCovers) {
					Text(
						text = stringResource(R.string.library_group_pick_cover),
						style = MaterialTheme.typography.titleLarge,
						fontWeight = FontWeight.SemiBold,
						color = scheme.onSurface,
					)
					Spacer(Modifier.height(14.dp))
					Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
						if (memberCoverOptions.isNotEmpty()) {
							CoverPickerOptionRow(
								iconRes = R.drawable.ic_book_page,
								label = stringResource(R.string.library_group_cover_option_group_covers),
								accent = accent,
								trailingArrow = true,
								onClick = { showMemberCovers = true },
							)
						}
						CoverPickerOptionRow(
							iconRes = R.drawable.ic_images,
							label = stringResource(R.string.library_group_cover_option_custom_image),
							accent = accent,
							trailingArrow = false,
							onClick = onPickCustomImage,
						)
						if (hasManualOverride) {
							CoverPickerOptionRow(
								iconRes = R.drawable.ic_refresh,
								label = stringResource(R.string.library_group_cover_option_reset_auto),
								accent = accent,
								trailingArrow = false,
								onClick = onResetAutomatic,
							)
						}
					}
					Spacer(Modifier.height(8.dp))
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
						TextButton(onClick = onDismiss) {
							Text(stringResource(android.R.string.cancel))
						}
					}
				} else {
					Row(
						verticalAlignment = Alignment.CenterVertically,
						modifier = Modifier.fillMaxWidth(),
					) {
						IconButton(
							onClick = { showMemberCovers = false },
							modifier = Modifier.size(32.dp),
						) {
							Icon(
								painter = painterResource(R.drawable.ic_arrow_back),
								contentDescription = stringResource(androidx.appcompat.R.string.abc_action_bar_up_description),
								tint = scheme.onSurface,
								modifier = Modifier.size(20.dp),
							)
						}
						Spacer(Modifier.width(8.dp))
						Text(
							text = stringResource(R.string.library_group_cover_option_group_covers),
							style = MaterialTheme.typography.titleMedium,
							fontWeight = FontWeight.SemiBold,
							color = scheme.onSurface,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
					}
					Spacer(Modifier.height(14.dp))
					LazyRow(
						modifier = Modifier.fillMaxWidth(),
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						items(
							items = memberCoverOptions,
							key = { (member, _) -> member.member.mangaId },
						) { (member, url) ->
							val isActive = !activeCoverUrl.isNullOrBlank() && activeCoverUrl == url
							val thumbShape = RoundedCornerShape(12.dp)
							Column(
								modifier = Modifier
									.width(72.dp)
									.clip(thumbShape)
									.clickable { onSelectMemberCover(url) },
								horizontalAlignment = Alignment.CenterHorizontally,
							) {
								Box(
									modifier = Modifier
										.size(width = 72.dp, height = 102.dp)
										.clip(thumbShape)
										.then(
											if (isActive) {
												Modifier.border(2.dp, accent, thumbShape)
											} else {
												Modifier
											},
										),
								) {
									AsyncImage(
										model = ImageRequest.Builder(context)
											.data(url)
											.mangaExtra(member.manga)
											.build(),
										contentDescription = member.manga.title,
										imageLoader = imageLoader,
										contentScale = ContentScale.Crop,
										modifier = Modifier.fillMaxSize(),
									)
									if (isActive) {
										Box(
											modifier = Modifier
												.align(Alignment.TopEnd)
												.padding(5.dp)
												.size(20.dp)
												.clip(CircleShape)
												.background(accent),
											contentAlignment = Alignment.Center,
										) {
											Icon(
												painter = painterResource(R.drawable.ic_check),
												contentDescription = null,
												tint = if (accent.luminance() > 0.5f) Color.Black else Color.White,
												modifier = Modifier.size(13.dp),
											)
										}
									}
								}
								Spacer(Modifier.height(6.dp))
								Text(
									text = member.manga.title,
									style = MaterialTheme.typography.labelSmall,
									color = if (isActive) accent else scheme.onSurfaceVariant,
									fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
									modifier = Modifier.fillMaxWidth(),
								)
							}
						}
					}
					Spacer(Modifier.height(10.dp))
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
						TextButton(onClick = onDismiss) {
							Text(stringResource(android.R.string.cancel))
						}
					}
				}
			}
		}
	}
}

@Composable
private fun CoverPickerOptionRow(
	iconRes: Int,
	label: String,
	accent: Color,
	trailingArrow: Boolean,
	onClick: () -> Unit,
) {
	val scheme = MaterialTheme.colorScheme
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(14.dp))
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Icon(
			painter = painterResource(iconRes),
			contentDescription = null,
			tint = accent,
			modifier = Modifier.size(20.dp),
		)
		Spacer(Modifier.width(12.dp))
		Text(
			text = label,
			style = MaterialTheme.typography.bodyLarge,
			color = scheme.onSurface,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.weight(1f),
		)
		if (trailingArrow) {
			Icon(
				painter = painterResource(R.drawable.ic_arrow_forward),
				contentDescription = null,
				tint = scheme.onSurfaceVariant,
				modifier = Modifier.size(18.dp),
			)
		}
	}
}

@Composable
private fun GroupTrackingSection(
	tracking: List<LibraryGroupTracking>,
	groupProgress: Int,
	accent: Color,
	onManage: () -> Unit,
	onSync: () -> Unit,
	hazeState: HazeState,
) {
	val scheme = MaterialTheme.colorScheme
	val applyGlass = shouldApplyDetailsPilotGlass()
	SectionHeader(
		title = stringResource(R.string.tracking),
		action = stringResource(R.string.manage),
		accent = accent,
		onAction = onManage,
	)
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = SCREEN_PADDING),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		val linkedLabel = stringResource(R.string.library_group_tracking_linked)
		tracking.forEach { item ->
			val statusLabel = item.status?.replace('_', ' ')?.lowercase()?.replaceFirstChar { it.uppercase() }
			val chapterLabel = stringResource(R.string.library_group_tracking_chapter, item.progress)
			val ratingLabel = if (item.rating > 0f) {
				"${((item.rating * 10f) * 10).toInt() / 10f}/10"
			} else null
			val detail = listOfNotNull(statusLabel ?: linkedLabel, chapterLabel, ratingLabel).joinToString(" • ")
			val shape = RoundedCornerShape(20.dp)
			val mod = if (applyGlass) {
				Modifier
					.fillMaxWidth()
					.detailsPilotGlassSurface(shape = shape, accent = accent, hazeState = hazeState)
			} else {
				Modifier.fillMaxWidth()
			}
			Surface(
				shape = shape,
				color = if (applyGlass) Color.Transparent else scheme.surfaceContainerHigh,
				modifier = mod,
				onClick = onManage,
			) {
				Row(
					modifier = Modifier
						.padding(16.dp)
						.height(IntrinsicSize.Min),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Icon(
						painter = painterResource(item.service.iconResId),
						contentDescription = null,
						tint = Color.Unspecified,
						modifier = Modifier.size(28.dp),
					)
					Spacer(Modifier.width(14.dp))
					Column(Modifier.weight(1f)) {
						Text(
							text = item.targetTitle,
							style = MaterialTheme.typography.titleSmall,
							fontWeight = FontWeight.SemiBold,
							color = scheme.onSurface,
							maxLines = 2,
							overflow = TextOverflow.Ellipsis,
						)
						Spacer(Modifier.height(2.dp))
						Text(
							text = detail,
							style = MaterialTheme.typography.bodySmall,
							color = scheme.onSurfaceVariant,
						)
						Text(
							text = stringResource(R.string.library_group_tracking_progress, groupProgress),
							style = MaterialTheme.typography.labelSmall,
							color = accent,
						)
					}
				}
			}
		}
		OutlinedButton(onClick = onSync, modifier = Modifier.fillMaxWidth()) {
			Text(stringResource(R.string.library_group_tracking_sync))
		}
	}
	Spacer(Modifier.height(8.dp))
}

@Composable
private fun FrostedGroupChapterOptionsDialog(
	mode: GroupFilterDialogMode,
	sortDescending: Boolean,
	unreadOnly: Boolean,
	bookmarkedOnly: Boolean,
	downloadedOnly: Boolean,
	onSortChange: (Boolean) -> Unit,
	onUnreadChange: (Boolean) -> Unit,
	onBookmarkedChange: (Boolean) -> Unit,
	onDownloadedChange: (Boolean) -> Unit,
	onDismiss: () -> Unit,
) {
	val scheme = MaterialTheme.colorScheme
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val darkTheme = scheme.background.luminanceIsLight().not()
	val applyStyle = surfaceConfig.isDetailsStyleActive()
	val shape = RoundedCornerShape(24.dp)
	val containerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainerHigh,
			darkTheme = darkTheme,
			accent = scheme.primary,
			minSolidAlpha = 0.92f,
			hasScrim = true,
		)
	} else {
		scheme.surfaceContainerHigh
	}
	val border = if (applyStyle) {
		surfaceConfig.detailsOverlayBorder(darkTheme = darkTheme, accent = scheme.primary)
	} else null

	Dialog(onDismissRequest = onDismiss) {
		Surface(
			shape = shape,
			color = containerColor,
			border = border,
			modifier = Modifier.fillMaxWidth(),
		) {
			Column(Modifier.padding(20.dp)) {
				Text(
					text = stringResource(
						if (mode == GroupFilterDialogMode.FILTER) R.string.chapter_options_filter
						else R.string.chapter_options_sort,
					),
					style = MaterialTheme.typography.titleLarge,
					fontWeight = FontWeight.SemiBold,
					color = scheme.onSurface,
				)
				Spacer(Modifier.height(12.dp))
				if (mode == GroupFilterDialogMode.FILTER) {
					FilterCheckRow(stringResource(R.string.unread), unreadOnly, onUnreadChange)
					FilterCheckRow(stringResource(R.string.bookmarks), bookmarkedOnly, onBookmarkedChange)
					FilterCheckRow(stringResource(R.string.downloaded), downloadedOnly, onDownloadedChange)
				} else {
					SortRadioRow(stringResource(R.string.chapter_options_ascending), !sortDescending) { onSortChange(false) }
					SortRadioRow(stringResource(R.string.chapter_options_descending), sortDescending) { onSortChange(true) }
				}
				Spacer(Modifier.height(12.dp))
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
					TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
				}
			}
		}
	}
}

@Composable
private fun FrostedEditChapterSubtitleDialog(
	initialSubtitle: String,
	originalChapterTitle: String?,
	accent: Color,
	onSave: (String?, Boolean, Boolean) -> Unit,
	onDismiss: () -> Unit,
) {
	val scheme = MaterialTheme.colorScheme
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val darkTheme = scheme.background.luminanceIsLight().not()
	val applyStyle = surfaceConfig.isDetailsStyleActive()
	val shape = RoundedCornerShape(24.dp)
	val containerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainerHigh,
			darkTheme = darkTheme,
			accent = accent,
			minSolidAlpha = 0.92f,
			hasScrim = true,
		)
	} else {
		scheme.surfaceContainerHigh
	}
	val border = if (applyStyle) {
		surfaceConfig.detailsOverlayBorder(darkTheme = darkTheme, accent = accent)
	} else null

	var text by remember(initialSubtitle, originalChapterTitle) { mutableStateOf(initialSubtitle) }
	var applyToAll by remember(initialSubtitle, originalChapterTitle) { mutableStateOf(false) }
	var useRealTitle by remember(initialSubtitle, originalChapterTitle) { mutableStateOf(false) }

	val displayedSubtitle = if (useRealTitle && originalChapterTitle != null) {
		originalChapterTitle
	} else {
		text
	}

	Dialog(onDismissRequest = onDismiss) {
		Surface(
			shape = shape,
			color = containerColor,
			border = border,
			modifier = Modifier.fillMaxWidth(),
		) {
			Column(Modifier.padding(20.dp)) {
				Text(
					text = stringResource(R.string.library_group_edit_subtitle_title),
					style = MaterialTheme.typography.titleLarge,
					fontWeight = FontWeight.SemiBold,
					color = scheme.onSurface,
				)
				Spacer(Modifier.height(14.dp))
				OutlinedTextField(
					value = displayedSubtitle,
					onValueChange = { if (!useRealTitle) text = it },
					enabled = !useRealTitle,
					label = { Text(stringResource(R.string.library_group_subtitle_hint)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				Spacer(Modifier.height(12.dp))
				SortRadioRow(
					label = stringResource(R.string.library_group_subtitle_scope_chapter),
					selected = !applyToAll,
				) { applyToAll = false }
				SortRadioRow(
					label = stringResource(R.string.library_group_subtitle_scope_manga),
					selected = applyToAll,
				) { applyToAll = true }
				if (originalChapterTitle != null) {
					FilterCheckRow(
						label = stringResource(R.string.library_group_subtitle_use_real_title),
						checked = useRealTitle,
						onChange = { useRealTitle = it },
					)
				}
				Spacer(Modifier.height(12.dp))
				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.SpaceBetween,
					verticalAlignment = Alignment.CenterVertically,
				) {
					TextButton(onClick = { onSave(null, applyToAll, false) }) {
						Text(
							text = stringResource(R.string.reset),
							color = scheme.onSurface.copy(alpha = 0.78f),
						)
					}
					Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
						TextButton(onClick = onDismiss) {
							Text(
								text = stringResource(android.R.string.cancel),
								color = scheme.onSurface.copy(alpha = 0.78f),
							)
						}
						TextButton(
							onClick = {
								onSave(
									text.trim().takeIf { it.isNotEmpty() },
									applyToAll,
									useRealTitle,
								)
							},
						) {
							Text(
								text = stringResource(R.string.save),
								color = scheme.onSurface,
							)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun FrostedTagSourcePickerDialog(
	tagTitle: String,
	sourceTags: List<MangaTag>,
	accent: Color,
	onSelect: (MangaTag) -> Unit,
	onDismiss: () -> Unit,
) {
	val context = LocalContext.current
	val scheme = MaterialTheme.colorScheme
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val darkTheme = scheme.background.luminanceIsLight().not()
	val applyStyle = surfaceConfig.isDetailsStyleActive()
	val shape = RoundedCornerShape(24.dp)
	val containerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainerHigh,
			darkTheme = darkTheme,
			accent = accent,
			minSolidAlpha = 0.92f,
			hasScrim = true,
		)
	} else {
		scheme.surfaceContainerHigh
	}
	val border = if (applyStyle) {
		surfaceConfig.detailsOverlayBorder(darkTheme = darkTheme, accent = accent)
	} else null

	Dialog(onDismissRequest = onDismiss) {
		Surface(
			shape = shape,
			color = containerColor,
			border = border,
			modifier = Modifier.fillMaxWidth(),
		) {
			Column(Modifier.padding(20.dp)) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier.fillMaxWidth(),
				) {
					Icon(
						painter = painterResource(R.drawable.ic_tag),
						contentDescription = null,
						tint = accent,
						modifier = Modifier.size(20.dp),
					)
					Spacer(Modifier.width(10.dp))
					Text(
						text = tagTitle,
						style = MaterialTheme.typography.titleLarge,
						fontWeight = FontWeight.SemiBold,
						color = scheme.onSurface,
						maxLines = 2,
						overflow = TextOverflow.Ellipsis,
					)
				}
				Spacer(Modifier.height(12.dp))
				LazyColumn(
					modifier = Modifier
						.fillMaxWidth()
						.heightIn(max = 360.dp),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					items(
						items = sourceTags,
						key = { it.source.name },
					) { tag ->
						val sourceTitle = tag.source.getTitle(context)
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(12.dp))
								.clickable { onSelect(tag) }
								.padding(horizontal = 12.dp, vertical = 12.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Text(
								text = stringResource(R.string.search_on_s, sourceTitle),
								style = MaterialTheme.typography.bodyLarge,
								color = scheme.onSurface,
								modifier = Modifier.weight(1f),
								maxLines = 2,
								overflow = TextOverflow.Ellipsis,
							)
							Spacer(Modifier.width(8.dp))
							Icon(
								painter = painterResource(R.drawable.ic_arrow_forward),
								contentDescription = null,
								tint = scheme.onSurfaceVariant,
								modifier = Modifier.size(18.dp),
							)
						}
					}
				}
				Spacer(Modifier.height(8.dp))
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
					TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
				}
			}
		}
	}
}

@Composable
private fun FilterCheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.clickable { onChange(!checked) }
			.padding(vertical = 4.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Checkbox(checked = checked, onCheckedChange = onChange)
		Spacer(Modifier.width(8.dp))
		Text(label, style = MaterialTheme.typography.bodyLarge)
	}
}

@Composable
private fun SortRadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.clickable(onClick = onClick)
			.padding(vertical = 6.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		RadioButton(selected = selected, onClick = onClick)
		Spacer(Modifier.width(8.dp))
		Text(label, style = MaterialTheme.typography.bodyLarge)
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceEntriesSheet(
	members: List<LibraryGroupDetailsMemberUi>,
	accent: Color,
	onDismiss: () -> Unit,
	onToggleMember: (Long) -> Unit,
	onRefreshMember: (Long) -> Unit,
	onOpenMember: (LibraryGroupDetailsMemberUi) -> Unit,
	onChapterClick: (LibraryGroupDetailsMemberUi, MangaChapter) -> Unit,
) {
	val context = LocalContext.current
	val scheme = MaterialTheme.colorScheme
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val darkTheme = scheme.background.luminanceIsLight().not()
	val applyStyle = surfaceConfig.isDetailsStyleActive()
	val sheetContainerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainerLow,
			darkTheme = darkTheme,
			accent = accent,
			minSolidAlpha = 0.94f,
			hasScrim = true,
		)
	} else {
		scheme.surfaceContainerLow
	}
	val cardContainerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainer,
			darkTheme = darkTheme,
			accent = accent,
			minSolidAlpha = 0.88f,
			hasScrim = false,
		)
	} else {
		scheme.surfaceContainer
	}
	val cardBorder = if (applyStyle) {
		surfaceConfig.detailsOverlayBorder(darkTheme = darkTheme, accent = accent)
	} else null

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		containerColor = sheetContainerColor,
		contentColor = scheme.onSurface,
	) {
		Column(
			Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp),
		) {
			Text(
				text = stringResource(R.string.library_group_source_entries),
				style = MaterialTheme.typography.headlineSmall,
				fontWeight = FontWeight.SemiBold,
				color = scheme.onSurface,
			)
			Spacer(Modifier.height(4.dp))
			Text(
				text = stringResource(R.string.library_group_source_entries_summary),
				style = MaterialTheme.typography.bodyMedium,
				color = scheme.onSurface.copy(alpha = 0.78f),
			)
			Spacer(Modifier.height(12.dp))
			LazyColumn(
				modifier = Modifier
					.fillMaxWidth()
					.heightIn(max = 560.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
				contentPadding = PaddingValues(bottom = 24.dp),
			) {
				members.forEach { member ->
					val mangaId = member.member.mangaId
					item(key = "source_$mangaId") {
						val cover = member.manga.coverUrl?.takeIf { it.isNotBlank() } ?: member.member.displayCoverUrl
						Surface(
							shape = RoundedCornerShape(18.dp),
							color = cardContainerColor,
							border = cardBorder,
							modifier = Modifier
								.fillMaxWidth()
								.clickable { onToggleMember(mangaId) },
						) {
							Row(
								modifier = Modifier.padding(12.dp),
								verticalAlignment = Alignment.CenterVertically,
							) {
								AsyncImage(
									model = ImageRequest.Builder(context).data(cover).mangaExtra(member.manga).build(),
									contentDescription = member.manga.title,
									modifier = Modifier
										.size(width = 52.dp, height = 72.dp)
										.clip(RoundedCornerShape(8.dp)),
									contentScale = ContentScale.Crop,
								)
								Spacer(Modifier.width(12.dp))
								Column(Modifier.weight(1f)) {
									Text(
										member.manga.title,
										style = MaterialTheme.typography.titleMedium,
										fontWeight = FontWeight.SemiBold,
										color = scheme.onSurface,
										maxLines = 2,
										overflow = TextOverflow.Ellipsis,
									)
									Text(
										member.manga.source.getTitle(context),
										style = MaterialTheme.typography.bodySmall,
										color = scheme.onSurface.copy(alpha = 0.78f),
										maxLines = 1,
									)
								}
								IconButton(onClick = { onOpenMember(member) }) {
									Icon(
										painter = painterResource(R.drawable.ic_arrow_forward),
										contentDescription = stringResource(R.string.library_group_open_details),
										tint = scheme.onSurface.copy(alpha = 0.85f),
									)
								}
								IconButton(onClick = { onRefreshMember(mangaId) }, enabled = !member.isLoading) {
									if (member.isLoading) {
										CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = accent)
									} else {
										Icon(
											painter = painterResource(R.drawable.ic_refresh),
											contentDescription = stringResource(R.string.library_group_refresh_chapters),
											tint = scheme.onSurface.copy(alpha = 0.85f),
										)
									}
								}
							}
						}
					}
				}
			}
		}
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DistinctSourcesSheet(
	sources: List<GroupSourceSummary>,
	imageLoader: ImageLoader,
	accent: Color,
	onDismiss: () -> Unit,
) {
	val context = LocalContext.current
	val scheme = MaterialTheme.colorScheme
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val darkTheme = scheme.background.luminanceIsLight().not()
	val applyStyle = surfaceConfig.isDetailsStyleActive()
	val sheetContainerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainerLow,
			darkTheme = darkTheme,
			accent = accent,
			minSolidAlpha = 0.94f,
			hasScrim = true,
		)
	} else {
		scheme.surfaceContainerLow
	}
	val cardContainerColor = if (applyStyle) {
		surfaceConfig.detailsOverlayContainerColor(
			baseColor = scheme.surfaceContainer,
			darkTheme = darkTheme,
			accent = accent,
			minSolidAlpha = 0.88f,
			hasScrim = false,
		)
	} else {
		scheme.surfaceContainer
	}
	val cardBorder = if (applyStyle) {
		surfaceConfig.detailsOverlayBorder(darkTheme = darkTheme, accent = accent)
	} else null

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		containerColor = sheetContainerColor,
		contentColor = scheme.onSurface,
	) {
		Column(
			Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp),
		) {
			Text(
				text = stringResource(R.string.library_group_sources_title),
				style = MaterialTheme.typography.headlineSmall,
				fontWeight = FontWeight.SemiBold,
				color = scheme.onSurface,
			)
			Spacer(Modifier.height(4.dp))
			Text(
				text = stringResource(R.string.library_group_sources_summary),
				style = MaterialTheme.typography.bodyMedium,
				color = scheme.onSurface.copy(alpha = 0.78f),
			)
			Spacer(Modifier.height(12.dp))
			LazyColumn(
				modifier = Modifier
					.fillMaxWidth()
					.heightIn(max = 480.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
				contentPadding = PaddingValues(bottom = 24.dp),
			) {
				items(
					items = sources,
					key = { it.source.name },
				) { entry ->
					val faviconRequest = remember<ImageRequest>(entry.source) {
						ImageRequest.Builder(context)
							.data(entry.source.faviconUri())
							.mangaSourceExtra(entry.source)
							.crossfade(true)
							.build()
					}
					Surface(
						shape = RoundedCornerShape(18.dp),
						color = cardContainerColor,
						border = cardBorder,
						modifier = Modifier.fillMaxWidth(),
					) {
						Row(
							modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							AsyncImage(
								model = faviconRequest,
								imageLoader = imageLoader,
								contentDescription = null,
								error = painterResource(R.drawable.ic_manga_source),
								fallback = painterResource(R.drawable.ic_manga_source),
								modifier = Modifier
									.size(28.dp)
									.clip(RoundedCornerShape(6.dp)),
							)
							Spacer(Modifier.width(14.dp))
							Column(Modifier.weight(1f)) {
								Text(
									text = entry.source.getTitle(context),
									style = MaterialTheme.typography.titleMedium,
									fontWeight = FontWeight.SemiBold,
									color = scheme.onSurface,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
								Text(
									text = context.resources.getQuantityString(
										R.plurals.library_group_members,
										entry.count,
										entry.count,
									),
									style = MaterialTheme.typography.bodySmall,
									color = scheme.onSurface.copy(alpha = 0.78f),
									maxLines = 1,
								)
							}
						}
					}
				}
			}
		}
	}
}

private fun parseScrobblingStatus(raw: String?): ScrobblingStatus? {
	val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return null
	return ScrobblingStatus.entries.firstOrNull { it.name == normalized }
}
