package org.koitharu.kotatsu.discovery.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import android.content.Context
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.LocalMangaSource
import org.koitharu.kotatsu.core.model.MangaNovelSection
import org.koitharu.kotatsu.core.model.unwrap
import org.koitharu.kotatsu.core.prefs.ListMode
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import org.koitharu.kotatsu.history.ui.HistoryPulseSummary
import org.koitharu.kotatsu.history.ui.NativeHistoryEntry
import org.koitharu.kotatsu.history.ui.NativeHistoryUiState
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.list.domain.ListSortOrder
import org.koitharu.kotatsu.list.domain.ReadingProgress
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private val HISTORY_NAV_BOTTOM_CLEARANCE = 108.dp
private val HISTORY_STAR_AMBER_DARK = Color(0xFFFFC107)
private val HISTORY_STAR_AMBER_LIGHT = Color(0xFF8A5A00)
private val HISTORY_HEART_RED = Color(0xFFFF5C7A)

@Composable
private fun adaptiveHistoryStarColor(): Color {
	val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
	return if (darkTheme) HISTORY_STAR_AMBER_DARK else HISTORY_STAR_AMBER_LIGHT
}

private data class HistoryEntryGroup(
	val key: String,
	val title: String?,
	val items: List<NativeHistoryEntry>,
)

@Composable
private fun Modifier.historySurface(
	shape: Shape = RoundedCornerShape(22.dp),
	baseColor: Color = MaterialTheme.colorScheme.surfaceContainer,
	accent: Color = MaterialTheme.colorScheme.primary,
): Modifier {
	val config = LocalSurfaceStyleConfig.current
	val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
	val resolvedBase = if (darkTheme && MaterialTheme.colorScheme.background == Color.Black) {
		Color(0xFF121216)
	} else {
		baseColor
	}
	return clip(shape).surfaceStyleFinish(
		config = config,
		baseColor = resolvedBase,
		shape = shape,
		darkTheme = darkTheme,
		accent = accent,
		isFloatingNavBar = false,
		hazeState = LocalHazeState.current,
	)
}

@Composable
fun HomeHistoryContent(
	state: NativeHistoryUiState,
	imageLoader: ImageLoader,
	bottomInset: Dp,
	onSectionChange: (MangaNovelSection) -> Unit,
	onToggleFilter: (ListFilterOption) -> Unit,
	onCycleStatus: () -> Unit,
	onToggleDoujins: () -> Unit,
	onClearFilters: () -> Unit,
	onSortChange: (ListSortOrder) -> Unit,
	onListModeChange: (ListMode) -> Unit,
	onClearHistory: (Instant?) -> Unit,
	onRemoveNotFavorite: () -> Unit,
	onRemoveEntry: (Long) -> Unit,
	onToggleFavorite: (Manga) -> Unit,
	onMangaClick: (Manga) -> Unit,
	onResumeClick: (Manga) -> Unit,
	onLoadMore: () -> Unit,
	selectedIds: Set<Long> = emptySet(),
	onToggleSelection: (Long) -> Unit = {},
	onStartSelection: (Long) -> Unit = {},
	sortDialogRequest: Int = 0,
	clearDialogRequest: Int = 0,
	displayDialogRequest: Int = 0,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val listState = rememberLazyListState()
	var showSortDialog by rememberSaveable { mutableStateOf(false) }
	var showClearDialog by rememberSaveable { mutableStateOf(false) }
	var showDisplayDialog by rememberSaveable { mutableStateOf(false) }

	LaunchedEffect(sortDialogRequest) {
		if (sortDialogRequest > 0) showSortDialog = true
	}
	LaunchedEffect(clearDialogRequest) {
		if (clearDialogRequest > 0) showClearDialog = true
	}
	LaunchedEffect(displayDialogRequest) {
		if (displayDialogRequest > 0) showDisplayDialog = true
	}

	val groups = remember(state.entries, state.sortOrder, state.today, context) {
		groupHistoryEntries(context, state.entries, state.sortOrder, state.today)
	}

	val shouldLoadMore by remember(state.hasMore, state.isLoading) {
		derivedStateOf {
			if (!state.hasMore || state.isLoading) return@derivedStateOf false
			val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
			val total = listState.layoutInfo.totalItemsCount
			total > 0 && lastVisible >= total - 3
		}
	}

	LaunchedEffect(shouldLoadMore) {
		if (shouldLoadMore) {
			onLoadMore()
		}
	}

	val activeStatus = remember(state.appliedFilters) {
		state.appliedFilters.filterIsInstance<ListFilterOption.State>().firstOrNull()?.state
	}
	val hasActiveFilters = state.appliedFilters.isNotEmpty() || state.isDoujinsOnly || state.searchQuery.isNotBlank()

	LazyColumn(
		state = listState,
		modifier = modifier.fillMaxSize(),
		contentPadding = PaddingValues(
			start = 16.dp,
			end = 16.dp,
			top = 4.dp,
			bottom = bottomInset + HISTORY_NAV_BOTTOM_CLEARANCE,
		),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// 1. Segmented Pill Toggle: Manga | Novels
		item(key = "section_toggle") {
			HistorySectionToggle(
				selected = state.selectedSection,
				onSelect = onSectionChange,
				modifier = Modifier.fillMaxWidth(),
			)
		}

		// 2. Dynamic Horizontal Filter Chips Row (no Incognito / Clear)
		item(key = "filters_row") {
			HistoryDynamicFilterChipsRow(
				activeStatus = activeStatus,
				isDoujinsOnly = state.isDoujinsOnly,
				availableFilters = state.availableFilters,
				appliedFilters = state.appliedFilters,
				onCycleStatus = onCycleStatus,
				onToggleDoujins = onToggleDoujins,
				onToggleFilter = onToggleFilter,
			)
		}

		// 3. Incognito Mode notice banner when active
		if (state.isIncognito) {
			item(key = "incognito_banner") {
				HistoryIncognitoBanner()
			}
		}

		// 4. Compact History Pulse bar when history entries exist
		if (state.entries.isNotEmpty()) {
			item(key = "history_pulse") {
				HistoryPulseBar(
					pulse = state.pulse,
					onContinueClick = {
						state.pulse.mostRecentEntry?.let { onResumeClick(it.manga) }
					},
				)
			}
		}

		// 5. Content states
		when {
			state.isLoading && state.entries.isEmpty() -> {
				item(key = "loading_state") {
					Box(
						modifier = Modifier
							.fillMaxWidth()
							.padding(vertical = 56.dp),
						contentAlignment = Alignment.Center,
					) {
						CircularProgressIndicator(
							color = cs.primary,
							strokeWidth = 3.dp,
						)
					}
				}
			}

			state.entries.isEmpty() -> {
				item(key = "empty_state") {
					HistoryEmptyState(
						hasFilters = hasActiveFilters,
						searchQuery = state.searchQuery,
						onResetFilters = onClearFilters,
					)
				}
			}

			else -> {
				items(
					items = groups,
					key = { it.key },
				) { group ->
					HistoryDateGroupSection(
						group = group,
						listMode = state.listMode,
						today = state.today,
						imageLoader = imageLoader,
						selectedIds = selectedIds,
						onMangaClick = onMangaClick,
						onResumeClick = onResumeClick,
						onToggleFavorite = onToggleFavorite,
						onToggleSelection = onToggleSelection,
						onStartSelection = onStartSelection,
					)
				}

				if (state.hasMore) {
					item(key = "load_more_spinner") {
						Box(
							modifier = Modifier
								.fillMaxWidth()
								.padding(vertical = 12.dp),
							contentAlignment = Alignment.Center,
						) {
							CircularProgressIndicator(
								modifier = Modifier.size(24.dp),
								color = cs.primary,
								strokeWidth = 2.5.dp,
							)
						}
					}
				}
			}
		}
	}

	if (showSortDialog) {
		HistorySortDialog(
			current = state.sortOrder,
			onDismiss = { showSortDialog = false },
			onSelect = { newOrder ->
				onSortChange(newOrder)
				showSortDialog = false
			},
		)
	}

	if (showDisplayDialog) {
		HistoryDisplayOptionsDialog(
			current = state.listMode,
			onDismiss = { showDisplayDialog = false },
			onSelect = { mode ->
				onListModeChange(mode)
				showDisplayDialog = false
			},
		)
	}

	if (showClearDialog) {
		HistoryClearDialog(
			onDismiss = { showClearDialog = false },
			onConfirm = { option ->
				when (option) {
					0 -> onClearHistory(Instant.now().minus(2, ChronoUnit.HOURS))
					1 -> onClearHistory(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant())
					2 -> onRemoveNotFavorite()
					3 -> onClearHistory(null)
				}
				showClearDialog = false
			},
		)
	}
}

@Composable
private fun HistorySectionToggle(
	selected: MangaNovelSection,
	onSelect: (MangaNovelSection) -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val containerShape = RoundedCornerShape(50)
	Row(
		modifier = modifier
			.historySurface(shape = containerShape)
			.padding(4.dp),
		horizontalArrangement = Arrangement.spacedBy(4.dp),
	) {
		val sections = listOf(
			MangaNovelSection.MANGA to stringResource(R.string.home_hub_format_manga),
			MangaNovelSection.NOVEL to stringResource(R.string.home_hub_format_novels),
		)
		sections.forEach { (section, label) ->
			val isSelected = section == selected
			val pillShape = RoundedCornerShape(50)
			Box(
				modifier = Modifier
					.weight(1f)
					.clip(pillShape)
					.background(
						if (isSelected) cs.primaryContainer else Color.Transparent,
						shape = pillShape,
					)
					.clickable { onSelect(section) }
					.padding(vertical = 8.dp),
				contentAlignment = Alignment.Center,
			) {
				Text(
					text = label,
					style = MaterialTheme.typography.labelLarge,
					fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
					color = if (isSelected) cs.onPrimaryContainer else cs.onSurfaceVariant,
					maxLines = 1,
				)
			}
		}
	}
}

@Composable
private fun HistoryDynamicFilterChipsRow(
	activeStatus: MangaState?,
	isDoujinsOnly: Boolean,
	availableFilters: List<ListFilterOption>,
	appliedFilters: Set<ListFilterOption>,
	onCycleStatus: () -> Unit,
	onToggleDoujins: () -> Unit,
	onToggleFilter: (ListFilterOption) -> Unit,
) {
	val context = LocalContext.current
	val displayFilters = remember(availableFilters) {
		availableFilters.filterNot { it is ListFilterOption.State }
	}
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.horizontalScroll(rememberScrollState()),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		// Status cycle chip (Ongoing -> Finished -> Paused)
		HistoryControlPill(
			label = statusPillLabel(context, activeStatus),
			iconRes = R.drawable.ic_status,
			isSelected = activeStatus != null,
			onClick = onCycleStatus,
		)

		// Doujins / One-shot quick filter chip
		HistoryControlPill(
			label = stringResource(R.string.home_hub_format_doujins),
			iconRes = R.drawable.ic_sparkles,
			isSelected = isDoujinsOnly,
			onClick = onToggleDoujins,
		)

		// Dynamic options from HistoryListQuickFilter (On device, New chapters, Completed,
		// Favorites, Not in favorites, 18+, popular tags, popular sources)
		displayFilters.forEach { option ->
			val label = historyFilterOptionLabel(context, option)
			if (label.isNotBlank()) {
				HistoryControlPill(
					label = label,
					iconRes = option.iconResId.takeIf { it != 0 } ?: R.drawable.ic_tag,
					isSelected = option in appliedFilters,
					onClick = { onToggleFilter(option) },
				)
			}
		}
	}
}

@Composable
private fun HistoryControlPill(
	label: String,
	@DrawableRes iconRes: Int,
	isSelected: Boolean,
	onClick: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val shape = RoundedCornerShape(50)
	val contentColor = if (isSelected) cs.onPrimary else cs.onSurface
	Row(
		modifier = Modifier
			.then(
				if (isSelected) {
					Modifier
						.clip(shape)
						.background(cs.primary, shape)
				} else {
					Modifier.historySurface(shape = shape)
				},
			)
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 8.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp),
	) {
		Icon(
			painter = painterResource(iconRes),
			contentDescription = null,
			tint = contentColor,
			modifier = Modifier.size(16.dp),
		)
		Text(
			text = label,
			style = MaterialTheme.typography.labelMedium,
			fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
			color = contentColor,
			maxLines = 1,
		)
	}
}

@Composable
private fun HistoryPulseBar(
	pulse: HistoryPulseSummary,
	onContinueClick: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val cardShape = RoundedCornerShape(18.dp)
	val countSummary = "${stringResource(R.string.home_hub_history_today_count, pulse.todayCount)} · ${stringResource(R.string.home_hub_history_week_count, pulse.weekCount)}"
	val totalTimeText = if (pulse.totalReadingTimeMs > 0L) {
		stringResource(R.string.home_hub_history_total_time, formatHistoryDuration(pulse.totalReadingTimeMs))
	} else {
		stringResource(R.string.home_hub_history_track_time)
	}

	Row(
		modifier = Modifier
			.fillMaxWidth()
			.historySurface(shape = cardShape)
			.padding(horizontal = 14.dp, vertical = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		Box(
			modifier = Modifier
				.size(38.dp)
				.clip(CircleShape)
				.background(cs.primaryContainer),
			contentAlignment = Alignment.Center,
		) {
			Icon(
				painter = painterResource(R.drawable.ic_timelapse),
				contentDescription = null,
				tint = cs.onPrimaryContainer,
				modifier = Modifier.size(20.dp),
			)
		}

		Column(
			modifier = Modifier.weight(1f),
			verticalArrangement = Arrangement.spacedBy(2.dp),
		) {
			Text(
				text = countSummary,
				style = MaterialTheme.typography.labelLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Text(
				text = totalTimeText,
				style = MaterialTheme.typography.labelSmall,
				color = cs.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}

		if (pulse.mostRecentEntry != null) {
			Row(
				modifier = Modifier
					.clip(RoundedCornerShape(50))
					.background(cs.primary)
					.clickable(onClick = onContinueClick)
					.padding(horizontal = 14.dp, vertical = 8.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(5.dp),
			) {
				Icon(
					painter = painterResource(R.drawable.ic_play),
					contentDescription = null,
					tint = cs.onPrimary,
					modifier = Modifier.size(14.dp),
				)
				Text(
					text = stringResource(R.string.home_hub_continue),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.Bold,
					color = cs.onPrimary,
					maxLines = 1,
				)
			}
		}
	}
}

@Composable
private fun HistoryIncognitoBanner() {
	val cs = MaterialTheme.colorScheme
	val shape = RoundedCornerShape(16.dp)
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.historySurface(shape = shape, accent = cs.primary)
			.padding(horizontal = 14.dp, vertical = 10.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(10.dp),
	) {
		Icon(
			painter = painterResource(R.drawable.ic_incognito),
			contentDescription = null,
			tint = cs.primary,
			modifier = Modifier.size(20.dp),
		)
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = stringResource(R.string.home_hub_incognito_active_title),
				style = MaterialTheme.typography.labelLarge,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
			)
			Text(
				text = stringResource(R.string.home_hub_incognito_active_summary),
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurfaceVariant,
			)
		}
	}
}

@Composable
private fun HistoryDateGroupSection(
	group: HistoryEntryGroup,
	listMode: ListMode,
	today: LocalDate,
	imageLoader: ImageLoader,
	selectedIds: Set<Long>,
	onMangaClick: (Manga) -> Unit,
	onResumeClick: (Manga) -> Unit,
	onToggleFavorite: (Manga) -> Unit,
	onToggleSelection: (Long) -> Unit,
	onStartSelection: (Long) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val cardShape = RoundedCornerShape(22.dp)
	val isSelectionActive = selectedIds.isNotEmpty()

	Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
		if (!group.title.isNullOrBlank()) {
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 4.dp),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(
					text = group.title,
					style = MaterialTheme.typography.titleSmall,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
				)
				Text(
					text = if (group.items.size == 1) {
						stringResource(R.string.home_hub_title_count_one)
					} else {
						stringResource(R.string.home_hub_title_count_other, group.items.size)
					},
					style = MaterialTheme.typography.labelSmall,
					color = cs.onSurfaceVariant,
				)
			}
		}

		when (listMode) {
			ListMode.GRID, ListMode.COVER_ONLY -> {
				val showTitle = listMode == ListMode.GRID
				val chunked = remember(group.items) { group.items.chunked(3) }
				Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
					chunked.forEach { rowItems ->
						Row(
							modifier = Modifier.fillMaxWidth(),
							horizontalArrangement = Arrangement.spacedBy(10.dp),
						) {
							rowItems.forEach { entry ->
								val isSelected = entry.manga.id in selectedIds
								HistoryGridCard(
									entry = entry,
									showTitle = showTitle,
									isSelected = isSelected,
									isSelectionActive = isSelectionActive,
									imageLoader = imageLoader,
									onClick = {
										if (isSelectionActive) onToggleSelection(entry.manga.id)
										else onMangaClick(entry.manga)
									},
									onLongClick = { onStartSelection(entry.manga.id) },
									onToggleFavorite = { onToggleFavorite(entry.manga) },
									modifier = Modifier.weight(1f),
								)
							}
							repeat(3 - rowItems.size) {
								Spacer(modifier = Modifier.weight(1f))
							}
						}
					}
				}
			}

			ListMode.LIST, ListMode.DETAILED_LIST -> {
				val compact = listMode == ListMode.LIST
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.historySurface(shape = cardShape),
				) {
					group.items.forEachIndexed { index, entry ->
						val isSelected = entry.manga.id in selectedIds
						HistoryEntryRow(
							entry = entry,
							compact = compact,
							isSelected = isSelected,
							isSelectionActive = isSelectionActive,
							today = today,
							imageLoader = imageLoader,
							onClick = {
								if (isSelectionActive) onToggleSelection(entry.manga.id)
								else onMangaClick(entry.manga)
							},
							onLongClick = { onStartSelection(entry.manga.id) },
							onResumeClick = { onResumeClick(entry.manga) },
							onToggleFavorite = { onToggleFavorite(entry.manga) },
						)
						if (index < group.items.lastIndex) {
							HorizontalDivider(
								modifier = Modifier.padding(start = if (compact) 68.dp else 82.dp, end = 14.dp),
								thickness = 0.5.dp,
								color = cs.onSurface.copy(alpha = 0.12f),
							)
						}
					}
				}
			}
		}
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryEntryRow(
	entry: NativeHistoryEntry,
	compact: Boolean,
	isSelected: Boolean,
	isSelectionActive: Boolean,
	today: LocalDate,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	onResumeClick: () -> Unit,
	onToggleFavorite: () -> Unit,
) {
	val context = LocalContext.current
	val haptic = LocalHapticFeedback.current
	val cs = MaterialTheme.colorScheme
	val manga = entry.manga
	val history = entry.history
	val percent = history.percent.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
	val percentInt = (percent * 100f).roundToInt()

	val chapterText = buildString {
		if (!entry.lastChapterLabel.isNullOrBlank()) {
			append(entry.lastChapterLabel)
			append(" · ")
		}
		append("$percentInt%")
	}
	val timestampText = remember(history.updatedAt, today, context) {
		formatHistoryTimestamp(context, history.updatedAt, today)
	}
	val readingTimeText = remember(entry.readingTimeMs) {
		if (entry.readingTimeMs > 0L) formatHistoryDuration(entry.readingTimeMs) else null
	}
	val ratingText = remember(entry.resolvedRating) {
		entry.resolvedRating?.takeIf { it > 0f }?.let {
			String.format(Locale.US, "%.1f", it)
		}
	}

	val darkTheme = cs.background.luminance() < 0.5f
	val rowBg = if (darkTheme && cs.background == Color.Black) Color(0xFF121216) else cs.surfaceContainer

	Row(
		modifier = Modifier
			.fillMaxWidth()
			.background(rowBg)
			.then(
				if (isSelected) Modifier.background(cs.primaryContainer.copy(alpha = 0.32f))
				else Modifier,
			)
			.combinedClickable(
				onClick = onClick,
				onLongClick = {
					haptic.performHapticFeedback(HapticFeedbackType.LongPress)
					onLongClick()
				},
			)
			.padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 11.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// Cover thumbnail
		Box(
			modifier = Modifier
				.width(if (compact) 44.dp else 56.dp)
				.height(if (compact) 62.dp else 80.dp)
				.clip(RoundedCornerShape(10.dp))
				.background(cs.surfaceContainerHigh),
		) {
			AsyncImage(
				model = ImageRequest.Builder(context)
					.data(manga.coverUrl ?: manga.largeCoverUrl)
					.crossfade(true)
					.build(),
				imageLoader = imageLoader,
				contentDescription = manga.title,
				contentScale = ContentScale.Crop,
				modifier = Modifier.fillMaxSize(),
			)
			if (isSelected) {
				Box(
					modifier = Modifier
						.fillMaxSize()
						.background(cs.primary.copy(alpha = 0.22f)),
				)
			}
		}

		// Middle info column
		Column(
			modifier = Modifier.weight(1f),
			verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp),
		) {
			Text(
				text = manga.title,
				style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
				maxLines = if (compact) 1 else 2,
				overflow = TextOverflow.Ellipsis,
			)

			Text(
				text = if (compact) "$chapterText · $timestampText" else chapterText,
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)

			LinearProgressIndicator(
				progress = { percent },
				modifier = Modifier
					.fillMaxWidth()
					.height(if (compact) 3.dp else 4.dp)
					.clip(RoundedCornerShape(50)),
				color = cs.primary,
				trackColor = cs.onSurface.copy(alpha = 0.14f),
				strokeCap = StrokeCap.Round,
			)

			if (!compact) {
				// Timestamp + reading time badge + resolved personal rating badge
				Row(
					modifier = Modifier.fillMaxWidth(),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Text(
						text = timestampText,
						style = MaterialTheme.typography.labelSmall,
						color = cs.onSurfaceVariant,
						maxLines = 1,
					)

					if (readingTimeText != null) {
						HistoryMetaBadge(
							iconRes = R.drawable.ic_timelapse,
							text = readingTimeText,
							tint = cs.onSurface,
						)
					}

					if (ratingText != null) {
						HistoryMetaBadge(
							iconRes = R.drawable.ic_star_small,
							text = ratingText,
							tint = adaptiveHistoryStarColor(),
						)
					}
				}
			}
		}

		// Trailing actions: Selection check indicator when selecting, otherwise Resume + Quick Favorite toggle
		if (isSelectionActive) {
			HistorySelectionBadge(
				isSelected = isSelected,
				onDarkScrim = false,
				modifier = Modifier.padding(end = 4.dp),
			)
		} else {
			Column(
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(4.dp),
			) {
				Box(
					modifier = Modifier
						.size(if (compact) 34.dp else 38.dp)
						.clip(CircleShape)
						.background(cs.primaryContainer)
						.clickable(onClick = onResumeClick),
					contentAlignment = Alignment.Center,
				) {
					Icon(
						painter = painterResource(R.drawable.ic_play),
						contentDescription = stringResource(R.string.home_hub_resume_reading_cd),
						tint = cs.onPrimaryContainer,
						modifier = Modifier.size(if (compact) 16.dp else 18.dp),
					)
				}

				IconButton(
					onClick = onToggleFavorite,
					modifier = Modifier.size(30.dp),
				) {
					Icon(
						painter = painterResource(
							if (entry.isFavorite) R.drawable.ic_heart else R.drawable.ic_heart_outline,
						),
						contentDescription = stringResource(if (entry.isFavorite) R.string.home_hub_manage_favorites_cd else R.string.home_hub_add_to_favorites_cd),
						tint = if (entry.isFavorite) HISTORY_HEART_RED else cs.onSurfaceVariant,
						modifier = Modifier.size(16.dp),
					)
				}
			}
		}
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryGridCard(
	entry: NativeHistoryEntry,
	showTitle: Boolean,
	isSelected: Boolean,
	isSelectionActive: Boolean,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	onToggleFavorite: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val context = LocalContext.current
	val haptic = LocalHapticFeedback.current
	val cs = MaterialTheme.colorScheme
	val manga = entry.manga
	val percent = entry.history.percent.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
	val shape = RoundedCornerShape(14.dp)

	Column(
		modifier = modifier
			.clip(shape)
			.combinedClickable(
				onClick = onClick,
				onLongClick = {
					haptic.performHapticFeedback(HapticFeedbackType.LongPress)
					onLongClick()
				},
			),
		verticalArrangement = Arrangement.spacedBy(5.dp),
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.aspectRatio(2f / 3f)
				.clip(shape)
				.then(
					if (isSelected) Modifier.border(2.dp, cs.primary, shape)
					else Modifier,
				)
				.background(cs.surfaceContainerHigh),
		) {
			AsyncImage(
				model = ImageRequest.Builder(context)
					.data(manga.coverUrl ?: manga.largeCoverUrl)
					.crossfade(true)
					.build(),
				imageLoader = imageLoader,
				contentDescription = manga.title,
				contentScale = ContentScale.Crop,
				modifier = Modifier.fillMaxSize(),
			)

			// Selection tint overlay
			if (isSelected) {
				Box(
					modifier = Modifier
						.fillMaxSize()
						.background(cs.primary.copy(alpha = 0.22f)),
				)
			}

			// Subtle bottom gradient for progress bar
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.height(34.dp)
					.align(Alignment.BottomCenter)
					.background(
						Brush.verticalGradient(
							colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
						),
					),
			)

			if (isSelectionActive) {
				// Selection badge in top-start while multi-selecting
				HistorySelectionBadge(
					isSelected = isSelected,
					onDarkScrim = true,
					modifier = Modifier
						.align(Alignment.TopStart)
						.padding(6.dp),
				)
			} else {
				// Quick favorite icon in top-end
				Box(
					modifier = Modifier
						.align(Alignment.TopEnd)
						.padding(5.dp)
						.size(26.dp)
						.clip(CircleShape)
						.background(Color.Black.copy(alpha = 0.52f))
						.clickable(onClick = onToggleFavorite),
					contentAlignment = Alignment.Center,
				) {
					Icon(
						painter = painterResource(
							if (entry.isFavorite) R.drawable.ic_heart else R.drawable.ic_heart_outline,
						),
						contentDescription = stringResource(if (entry.isFavorite) R.string.home_hub_manage_favorites_cd else R.string.home_hub_add_to_favorites_cd),
						tint = if (entry.isFavorite) HISTORY_HEART_RED else Color.White.copy(alpha = 0.88f),
						modifier = Modifier.size(14.dp),
					)
				}
			}

			// Progress bar overlay at bottom
			LinearProgressIndicator(
				progress = { percent },
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 6.dp, vertical = 6.dp)
					.height(3.dp)
					.align(Alignment.BottomCenter)
					.clip(RoundedCornerShape(50)),
				color = cs.primary,
				trackColor = Color.White.copy(alpha = 0.25f),
				strokeCap = StrokeCap.Round,
			)
		}

		if (showTitle) {
			Text(
				text = manga.title,
				style = MaterialTheme.typography.labelMedium,
				fontWeight = FontWeight.Medium,
				color = cs.onSurface,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
				modifier = Modifier.padding(horizontal = 2.dp),
			)
		}
	}
}

@Composable
private fun HistorySelectionBadge(
	isSelected: Boolean,
	onDarkScrim: Boolean,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Box(
		modifier = modifier
			.size(24.dp)
			.clip(CircleShape)
			.then(
				if (isSelected) {
					Modifier.background(cs.primary, CircleShape)
				} else {
					Modifier
						.background(
							if (onDarkScrim) Color.Black.copy(alpha = 0.48f) else Color.Transparent,
							CircleShape,
						)
						.border(
							width = 1.8.dp,
							color = if (onDarkScrim) Color.White.copy(alpha = 0.85f) else cs.onSurfaceVariant.copy(alpha = 0.72f),
							shape = CircleShape,
						)
				},
			),
		contentAlignment = Alignment.Center,
	) {
		if (isSelected) {
			Icon(
				painter = painterResource(R.drawable.ic_check),
				contentDescription = null,
				tint = cs.onPrimary,
				modifier = Modifier.size(15.dp),
			)
		}
	}
}

@Composable
private fun HistoryMetaBadge(
	@DrawableRes iconRes: Int,
	text: String,
	tint: Color,
) {
	val cs = MaterialTheme.colorScheme
	Row(
		modifier = Modifier
			.clip(RoundedCornerShape(50))
			.background(cs.surfaceContainerHigh)
			.padding(horizontal = 6.dp, vertical = 2.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(3.dp),
	) {
		Icon(
			painter = painterResource(iconRes),
			contentDescription = null,
			tint = tint,
			modifier = Modifier.size(11.dp),
		)
		Text(
			text = text,
			style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
			fontWeight = FontWeight.SemiBold,
			color = tint,
			maxLines = 1,
		)
	}
}

@Composable
private fun HistoryEmptyState(
	hasFilters: Boolean,
	searchQuery: String,
	onResetFilters: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.historySurface(shape = RoundedCornerShape(22.dp))
			.padding(horizontal = 24.dp, vertical = 40.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		Icon(
			painter = painterResource(R.drawable.ic_empty_history),
			contentDescription = null,
			tint = cs.onSurfaceVariant,
			modifier = Modifier.size(48.dp),
		)
		Text(
			text = if (hasFilters) stringResource(R.string.home_hub_history_empty_filtered) else stringResource(R.string.home_hub_history_empty),
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			textAlign = TextAlign.Center,
		)
		Text(
			text = when {
				searchQuery.isNotBlank() -> stringResource(R.string.home_hub_history_empty_search, searchQuery)
				hasFilters -> stringResource(R.string.home_hub_history_empty_filtered_summary)
				else -> stringResource(R.string.home_hub_history_empty_summary)
			},
			style = MaterialTheme.typography.bodySmall,
			color = cs.onSurfaceVariant,
			textAlign = TextAlign.Center,
		)
		if (hasFilters && searchQuery.isBlank()) {
			Spacer(modifier = Modifier.height(4.dp))
			TextButton(onClick = onResetFilters) {
				Text(
					text = stringResource(R.string.home_hub_reset_filters),
					color = cs.onSurface,
					fontWeight = FontWeight.SemiBold,
				)
			}
		}
	}
}

@Composable
private fun HistorySortDialog(
	current: ListSortOrder,
	onDismiss: () -> Unit,
	onSelect: (ListSortOrder) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	var selectedType by remember(current) { mutableStateOf(current.type) }
	var isAscending by remember(current) { mutableStateOf(current.isAscending) }

	Dialog(onDismissRequest = onDismiss) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.historySurface(shape = RoundedCornerShape(24.dp))
				.padding(20.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(
				text = stringResource(R.string.sort_order),
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)

			Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
				ListSortOrder.HISTORY.forEach { type ->
					val checked = type == selectedType
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.clickable { selectedType = type }
							.padding(horizontal = 4.dp, vertical = 4.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						RadioButton(
							selected = checked,
							onClick = { selectedType = type },
							colors = RadioButtonDefaults.colors(
								selectedColor = cs.primary,
								unselectedColor = cs.onSurfaceVariant,
							),
						)
						Text(
							text = sortTypeLabel(context, type),
							style = MaterialTheme.typography.bodyMedium,
							color = cs.onSurface,
						)
					}
				}
			}

			// Direction pills
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				listOf(
					false to stringResource(R.string.home_hub_sort_descending),
					true to stringResource(R.string.home_hub_sort_ascending),
				).forEach { (asc, label) ->
					val selected = isAscending == asc
					val pillShape = RoundedCornerShape(50)
					Box(
						modifier = Modifier
							.weight(1f)
							.clip(pillShape)
							.background(
								if (selected) cs.primaryContainer else cs.surfaceContainerHigh,
								pillShape,
							)
							.clickable { isAscending = asc }
							.padding(vertical = 8.dp),
						contentAlignment = Alignment.Center,
					) {
						Text(
							text = label,
							style = MaterialTheme.typography.labelMedium,
							fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
							color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
						)
					}
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
			) {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.home_hub_cancel), color = cs.onSurfaceVariant)
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = { onSelect(selectedType.toSortOrder(isAscending)) },
					modifier = Modifier.heightIn(min = 42.dp),
				) {
					Text(stringResource(R.string.apply), color = cs.onPrimary)
				}
			}
		}
	}
}

@Composable
private fun HistoryDisplayOptionsDialog(
	current: ListMode,
	onDismiss: () -> Unit,
	onSelect: (ListMode) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val options = listOf(
		Triple(ListMode.DETAILED_LIST, stringResource(R.string.detailed_list), stringResource(R.string.home_hub_display_detailed_desc)),
		Triple(ListMode.LIST, stringResource(R.string.home_hub_display_compact), stringResource(R.string.home_hub_display_compact_desc)),
		Triple(ListMode.GRID, stringResource(R.string.grid), stringResource(R.string.home_hub_display_grid_desc)),
		Triple(ListMode.COVER_ONLY, stringResource(R.string.cover_only), stringResource(R.string.home_hub_display_cover_desc)),
	)

	Dialog(onDismissRequest = onDismiss) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.historySurface(shape = RoundedCornerShape(24.dp))
				.padding(20.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(
				text = stringResource(R.string.home_hub_display_options),
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)

			Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
				options.forEach { (mode, title, subtitle) ->
					val checked = mode == current
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.clickable { onSelect(mode) }
							.padding(horizontal = 4.dp, vertical = 6.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						RadioButton(
							selected = checked,
							onClick = { onSelect(mode) },
							colors = RadioButtonDefaults.colors(
								selectedColor = cs.primary,
								unselectedColor = cs.onSurfaceVariant,
							),
						)
						Column(modifier = Modifier.weight(1f)) {
							Text(
								text = title,
								style = MaterialTheme.typography.bodyMedium,
								fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
								color = cs.onSurface,
							)
							Text(
								text = subtitle,
								style = MaterialTheme.typography.bodySmall,
								color = cs.onSurfaceVariant,
							)
						}
					}
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
			) {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.close), color = cs.onSurfaceVariant)
				}
			}
		}
	}
}

@Composable
private fun HistoryClearDialog(
	onDismiss: () -> Unit,
	onConfirm: (Int) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val options = listOf(
		stringResource(R.string.home_hub_clear_last_2_hours),
		stringResource(R.string.today),
		stringResource(R.string.home_hub_clear_not_favorites),
		stringResource(R.string.home_hub_clear_all_history),
	)
	var selectedIndex by rememberSaveable { mutableIntStateOf(1) }

	Dialog(onDismissRequest = onDismiss) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.historySurface(shape = RoundedCornerShape(24.dp))
				.padding(20.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(
				text = stringResource(R.string.clear_history),
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)

			Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
				options.forEachIndexed { index, label ->
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.clickable { selectedIndex = index }
							.padding(horizontal = 4.dp, vertical = 4.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						RadioButton(
							selected = selectedIndex == index,
							onClick = { selectedIndex = index },
							colors = RadioButtonDefaults.colors(
								selectedColor = cs.error,
								unselectedColor = cs.onSurfaceVariant,
							),
						)
						Text(
							text = label,
							style = MaterialTheme.typography.bodyMedium,
							color = cs.onSurface,
						)
					}
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
			) {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.home_hub_cancel), color = cs.onSurfaceVariant)
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = { onConfirm(selectedIndex) },
					colors = ButtonDefaults.buttonColors(
						containerColor = cs.error,
						contentColor = cs.onError,
					),
					modifier = Modifier.heightIn(min = 42.dp),
				) {
					Text(stringResource(R.string.clear), color = cs.onError)
				}
			}
		}
	}
}

private fun groupHistoryEntries(
	context: Context,
	entries: List<NativeHistoryEntry>,
	sortOrder: ListSortOrder,
	today: LocalDate,
): List<HistoryEntryGroup> {
	if (entries.isEmpty()) return emptyList()
	val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
	return when (sortOrder.type) {
		ListSortOrder.Type.LAST_READ -> {
			val zone = ZoneId.systemDefault()
			val dateFormatter = DateTimeFormatter.ofPattern("MMM d", locale)
			val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
			val grouped = LinkedHashMap<String, MutableList<NativeHistoryEntry>>()
			for (entry in entries) {
				val date = entry.history.updatedAt.atZone(zone).toLocalDate()
				val daysAgo = ChronoUnit.DAYS.between(date, today)
				val label = when {
					daysAgo < 0L -> context.getString(R.string.home_hub_group_upcoming)
					daysAgo == 0L -> context.getString(R.string.today)
					daysAgo == 1L -> context.getString(R.string.yesterday)
					daysAgo == 2L -> context.getString(R.string.home_hub_group_day_before_yesterday)
					daysAgo in 3L..30L -> date.format(dateFormatter)
					else -> date.format(monthFormatter)
				}
				grouped.getOrPut(label) { ArrayList() }.add(entry)
			}
			grouped.map { (title, items) ->
				HistoryEntryGroup(key = "date:$title", title = title, items = items)
			}
		}

		ListSortOrder.Type.PROGRESS -> {
			val grouped = LinkedHashMap<String, MutableList<NativeHistoryEntry>>()
			for (entry in entries) {
				val percent = entry.history.percent
				val label = when {
					ReadingProgress.isCompleted(percent) -> context.getString(R.string.home_hub_completed)
					percent in 0f..0.01f -> context.getString(R.string.home_hub_group_planned)
					percent in 0f..1f -> context.getString(R.string.home_hub_group_reading)
					else -> context.getString(R.string.home_hub_group_unknown)
				}
				grouped.getOrPut(label) { ArrayList() }.add(entry)
			}
			grouped.map { (title, items) ->
				HistoryEntryGroup(key = "progress:$title", title = title, items = items)
			}
		}

		else -> listOf(
			HistoryEntryGroup(key = "flat", title = null, items = entries),
		)
	}
}

private fun historyFilterOptionLabel(context: Context, option: ListFilterOption): String = when (option) {
	ListFilterOption.Downloaded -> context.getString(R.string.on_device)
	ListFilterOption.Macro.NEW_CHAPTERS -> context.getString(R.string.new_chapters)
	ListFilterOption.Macro.COMPLETED -> context.getString(R.string.home_hub_completed)
	ListFilterOption.Macro.FAVORITE -> context.getString(R.string.favourites)
	ListFilterOption.Macro.NSFW -> context.getString(R.string.home_hub_filter_18_plus)
	ListFilterOption.Macro.FEED_UNREAD -> context.getString(R.string.unread)
	is ListFilterOption.Inverted -> when (option.option) {
		ListFilterOption.Macro.FAVORITE -> context.getString(R.string.home_hub_clear_not_favorites)
		ListFilterOption.Macro.NSFW -> context.getString(R.string.home_hub_filter_sfw)
		ListFilterOption.Downloaded -> context.getString(R.string.home_hub_filter_not_downloaded)
		else -> option.titleText?.toString().orEmpty()
	}
	is ListFilterOption.State -> statusPillLabel(context, option.state)
	is ListFilterOption.Tag -> option.tag.title
	is ListFilterOption.Source -> {
		val customTitle = option.titleText?.toString()?.trim()
		when {
			!customTitle.isNullOrEmpty() -> customTitle
			option.mangaSource.unwrap() == LocalMangaSource -> context.getString(R.string.local_storage)
			else -> option.mangaSource.name
		}
	}
	is ListFilterOption.Favorite -> option.category.title
	is ListFilterOption.Branch -> option.titleText ?: context.getString(R.string.home_hub_filter_default)
	is ListFilterOption.ReadingProgress -> when (option) {
		ListFilterOption.ReadingProgress.UNREAD -> context.getString(R.string.unread)
		ListFilterOption.ReadingProgress.IN_PROGRESS -> context.getString(R.string.home_hub_group_reading)
		ListFilterOption.ReadingProgress.COMPLETED -> context.getString(R.string.home_hub_completed)
	}
	is ListFilterOption.SqlCondition -> historyFilterOptionLabel(context, option.delegate)
}

private fun formatHistoryDuration(durationMs: Long): String {
	if (durationMs <= 0L) return "0m"
	val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(durationMs)
	val hours = totalMinutes / 60
	val minutes = totalMinutes % 60
	return when {
		hours <= 0L -> "${minutes.coerceAtLeast(1)}m"
		minutes == 0L -> "${hours}h"
		else -> "${hours}h ${minutes}m"
	}
}

private fun formatHistoryTimestamp(context: Context, instant: Instant, today: LocalDate): String {
	val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
	val zone = ZoneId.systemDefault()
	val zoned = instant.atZone(zone)
	val now = Instant.now()
	val minutesAgo = ChronoUnit.MINUTES.between(instant, now)
	val hoursAgo = ChronoUnit.HOURS.between(instant, now)
	val date = zoned.toLocalDate()
	return when {
		minutesAgo in 0L..0L -> context.getString(R.string.just_now)
		minutesAgo in 1L..59L -> context.getString(R.string.home_hub_time_minutes_ago, minutesAgo)
		hoursAgo in 1L..11L && date == today -> context.getString(R.string.home_hub_time_hours_ago, hoursAgo)
		date == today -> zoned.format(DateTimeFormatter.ofPattern("HH:mm", locale))
		date == today.minusDays(1) -> context.getString(
			R.string.home_hub_time_yesterday_at,
			zoned.format(DateTimeFormatter.ofPattern("HH:mm", locale)),
		)
		date.year == today.year -> zoned.format(DateTimeFormatter.ofPattern("MMM d", locale))
		else -> zoned.format(DateTimeFormatter.ofPattern("MMM d, yyyy", locale))
	}
}

private fun statusPillLabel(context: Context, state: MangaState?): String = when (state) {
	MangaState.ONGOING -> context.getString(R.string.home_hub_status_ongoing)
	MangaState.FINISHED -> context.getString(R.string.home_hub_status_finished)
	MangaState.PAUSED -> context.getString(R.string.home_hub_status_paused)
	MangaState.ABANDONED -> context.getString(R.string.home_hub_status_abandoned)
	MangaState.UPCOMING -> context.getString(R.string.home_hub_status_upcoming)
	MangaState.RESTRICTED -> context.getString(R.string.home_hub_status_restricted)
	null -> context.getString(R.string.status)
}

private fun sortTypeLabel(context: Context, type: ListSortOrder.Type): String = when (type) {
	ListSortOrder.Type.ALPHABETICAL -> context.getString(R.string.home_hub_sort_title)
	ListSortOrder.Type.TOTAL_CHAPTERS -> context.getString(R.string.total_chapters)
	ListSortOrder.Type.LAST_READ -> context.getString(R.string.last_read)
	ListSortOrder.Type.UNREAD_COUNT -> context.getString(R.string.home_hub_sort_unread_count)
	ListSortOrder.Type.LATEST_CHAPTER -> context.getString(R.string.latest_chapter)
	ListSortOrder.Type.DATE_ADDED -> context.getString(R.string.home_hub_sort_date_added)
	ListSortOrder.Type.PROGRESS -> context.getString(R.string.progress)
	ListSortOrder.Type.NEW_CHAPTERS -> context.getString(R.string.new_chapters)
}
