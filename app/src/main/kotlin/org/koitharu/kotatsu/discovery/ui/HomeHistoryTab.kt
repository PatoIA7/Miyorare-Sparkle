package org.koitharu.kotatsu.discovery.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
private val HISTORY_STAR_AMBER = Color(0xFFFFC107)
private val HISTORY_HEART_RED = Color(0xFFFF5C7A)
private val HISTORY_SWIPE_DELETE = Color(0xFFB3261E)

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
	sortDialogRequest: Int = 0,
	clearDialogRequest: Int = 0,
	displayDialogRequest: Int = 0,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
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

	val groups = remember(state.entries, state.sortOrder, state.today) {
		groupHistoryEntries(state.entries, state.sortOrder, state.today)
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
						onMangaClick = onMangaClick,
						onResumeClick = onResumeClick,
						onToggleFavorite = onToggleFavorite,
						onRemoveEntry = onRemoveEntry,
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
			MangaNovelSection.MANGA to "Manga",
			MangaNovelSection.NOVEL to "Novels",
		)
		sections.forEach { (section, label) ->
			val isSelected = section == selected
			val pillShape = RoundedCornerShape(50)
			Box(
				modifier = Modifier
					.weight(1f)
					.clip(pillShape)
					.background(
						if (isSelected) cs.primary.copy(alpha = 0.24f) else Color.Transparent,
						shape = pillShape,
					)
					.then(
						if (isSelected) {
							Modifier.border(1.dp, cs.primary.copy(alpha = 0.55f), pillShape)
						} else {
							Modifier
						},
					)
					.clickable { onSelect(section) }
					.padding(vertical = 8.dp),
				contentAlignment = Alignment.Center,
			) {
				Text(
					text = label,
					style = MaterialTheme.typography.labelLarge,
					fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
					color = if (isSelected) cs.onSurface else cs.onSurface.copy(alpha = 0.72f),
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
			label = statusPillLabel(activeStatus),
			iconRes = R.drawable.ic_status,
			isSelected = activeStatus != null,
			onClick = onCycleStatus,
		)

		// Doujins / One-shot quick filter chip
		HistoryControlPill(
			label = "Doujins",
			iconRes = R.drawable.ic_sparkles,
			isSelected = isDoujinsOnly,
			onClick = onToggleDoujins,
		)

		// Dynamic options from HistoryListQuickFilter (On device, New chapters, Completed,
		// Favorites, Not in favorites, 18+, popular tags, popular sources)
		displayFilters.forEach { option ->
			val label = historyFilterOptionLabel(option)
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
	val contentColor = if (isSelected) cs.onPrimary else cs.onSurface.copy(alpha = 0.86f)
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
	val countSummary = buildString {
		append("${pulse.todayCount} today")
		append(" · ")
		append("${pulse.weekCount} this week")
	}
	val totalTimeText = remember(pulse.totalReadingTimeMs) {
		if (pulse.totalReadingTimeMs > 0L) "${formatHistoryDuration(pulse.totalReadingTimeMs)} total" else "Track time as you read"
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
				.background(cs.primary.copy(alpha = 0.18f)),
			contentAlignment = Alignment.Center,
		) {
			Icon(
				painter = painterResource(R.drawable.ic_timelapse),
				contentDescription = null,
				tint = cs.primary,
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
					text = "Continue",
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
				text = "Incognito Mode Active",
				style = MaterialTheme.typography.labelLarge,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
			)
			Text(
				text = "New reading activity will not be saved to history.",
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurface.copy(alpha = 0.78f),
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
	onMangaClick: (Manga) -> Unit,
	onResumeClick: (Manga) -> Unit,
	onToggleFavorite: (Manga) -> Unit,
	onRemoveEntry: (Long) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val cardShape = RoundedCornerShape(22.dp)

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
					text = if (group.items.size == 1) "1 title" else "${group.items.size} titles",
					style = MaterialTheme.typography.labelSmall,
					color = cs.onSurface.copy(alpha = 0.72f),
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
								HistoryGridCard(
									entry = entry,
									showTitle = showTitle,
									imageLoader = imageLoader,
									onClick = { onMangaClick(entry.manga) },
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
						SwipeableHistoryEntryRow(
							entry = entry,
							compact = compact,
							today = today,
							imageLoader = imageLoader,
							onClick = { onMangaClick(entry.manga) },
							onResumeClick = { onResumeClick(entry.manga) },
							onToggleFavorite = { onToggleFavorite(entry.manga) },
							onRemove = { onRemoveEntry(entry.manga.id) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableHistoryEntryRow(
	entry: NativeHistoryEntry,
	compact: Boolean,
	today: LocalDate,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
	onResumeClick: () -> Unit,
	onToggleFavorite: () -> Unit,
	onRemove: () -> Unit,
) {
	val dismissState = rememberSwipeToDismissBoxState(
		confirmValueChange = { value ->
			if (value == SwipeToDismissBoxValue.EndToStart) {
				onRemove()
				true
			} else {
				false
			}
		},
	)

	SwipeToDismissBox(
		state = dismissState,
		enableDismissFromStartToEnd = false,
		enableDismissFromEndToStart = true,
		backgroundContent = {
			val bgColor by animateColorAsState(
				targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
					HISTORY_SWIPE_DELETE.copy(alpha = 0.90f)
				} else {
					HISTORY_SWIPE_DELETE.copy(alpha = 0.25f)
				},
				label = "history_swipe_bg",
			)
			Box(
				modifier = Modifier
					.fillMaxSize()
					.background(bgColor)
					.padding(horizontal = 20.dp),
				contentAlignment = Alignment.CenterEnd,
			) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Icon(
						painter = painterResource(R.drawable.ic_delete),
						contentDescription = "Remove from history",
						tint = Color.White,
						modifier = Modifier.size(18.dp),
					)
					Text(
						text = "Remove",
						style = MaterialTheme.typography.labelMedium,
						fontWeight = FontWeight.SemiBold,
						color = Color.White,
					)
				}
			}
		},
	) {
		HistoryEntryRow(
			entry = entry,
			compact = compact,
			today = today,
			imageLoader = imageLoader,
			onClick = onClick,
			onResumeClick = onResumeClick,
			onToggleFavorite = onToggleFavorite,
		)
	}
}

@Composable
private fun HistoryEntryRow(
	entry: NativeHistoryEntry,
	compact: Boolean,
	today: LocalDate,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
	onResumeClick: () -> Unit,
	onToggleFavorite: () -> Unit,
) {
	val context = LocalContext.current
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
	val timestampText = remember(history.updatedAt, today) {
		formatHistoryTimestamp(history.updatedAt, today)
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
			.clickable(onClick = onClick)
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
				.background(Color.White.copy(alpha = 0.06f)),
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
				color = cs.onSurface.copy(alpha = 0.78f),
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
						color = cs.onSurface.copy(alpha = 0.70f),
						maxLines = 1,
					)

					if (readingTimeText != null) {
						HistoryMetaBadge(
							iconRes = R.drawable.ic_timelapse,
							text = readingTimeText,
							tint = cs.onSurface.copy(alpha = 0.88f),
						)
					}

					if (ratingText != null) {
						HistoryMetaBadge(
							iconRes = R.drawable.ic_star_small,
							text = ratingText,
							tint = HISTORY_STAR_AMBER,
						)
					}
				}
			}
		}

		// Trailing actions: Resume + Quick Favorite toggle
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(4.dp),
		) {
			Box(
				modifier = Modifier
					.size(if (compact) 34.dp else 38.dp)
					.clip(CircleShape)
					.background(cs.primary.copy(alpha = 0.22f))
					.clickable(onClick = onResumeClick),
				contentAlignment = Alignment.Center,
			) {
				Icon(
					painter = painterResource(R.drawable.ic_play),
					contentDescription = "Resume reading",
					tint = cs.onSurface,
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
					contentDescription = if (entry.isFavorite) "Manage favorites" else "Add to favorites",
					tint = if (entry.isFavorite) HISTORY_HEART_RED else cs.onSurface.copy(alpha = 0.65f),
					modifier = Modifier.size(16.dp),
				)
			}
		}
	}
}

@Composable
private fun HistoryGridCard(
	entry: NativeHistoryEntry,
	showTitle: Boolean,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
	onToggleFavorite: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val context = LocalContext.current
	val cs = MaterialTheme.colorScheme
	val manga = entry.manga
	val percent = entry.history.percent.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
	val shape = RoundedCornerShape(14.dp)

	Column(
		modifier = modifier
			.clip(shape)
			.clickable(onClick = onClick),
		verticalArrangement = Arrangement.spacedBy(5.dp),
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.aspectRatio(2f / 3f)
				.clip(shape)
				.background(Color.White.copy(alpha = 0.06f)),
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
					contentDescription = if (entry.isFavorite) "Manage favorites" else "Add to favorites",
					tint = if (entry.isFavorite) HISTORY_HEART_RED else Color.White.copy(alpha = 0.88f),
					modifier = Modifier.size(14.dp),
				)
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
private fun HistoryMetaBadge(
	@DrawableRes iconRes: Int,
	text: String,
	tint: Color,
) {
	Row(
		modifier = Modifier
			.clip(RoundedCornerShape(50))
			.background(Color.White.copy(alpha = 0.08f))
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
			tint = cs.onSurface.copy(alpha = 0.5f),
			modifier = Modifier.size(48.dp),
		)
		Text(
			text = if (hasFilters) "No matching history" else "No reading history yet",
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			textAlign = TextAlign.Center,
		)
		Text(
			text = when {
				searchQuery.isNotBlank() -> "No entries match \"$searchQuery\"."
				hasFilters -> "Try clearing or changing your active filters."
				else -> "Titles you read will appear here grouped by date."
			},
			style = MaterialTheme.typography.bodySmall,
			color = cs.onSurface.copy(alpha = 0.78f),
			textAlign = TextAlign.Center,
		)
		if (hasFilters && searchQuery.isBlank()) {
			Spacer(modifier = Modifier.height(4.dp))
			TextButton(onClick = onResetFilters) {
				Text(
					text = "Reset filters",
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
				text = "Sorting order",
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
								unselectedColor = cs.onSurface.copy(alpha = 0.6f),
							),
						)
						Text(
							text = sortTypeLabel(type),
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
				listOf(false to "Descending", true to "Ascending").forEach { (asc, label) ->
					val selected = isAscending == asc
					val pillShape = RoundedCornerShape(50)
					Box(
						modifier = Modifier
							.weight(1f)
							.clip(pillShape)
							.background(
								if (selected) cs.primary.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
								pillShape,
							)
							.then(
								if (selected) Modifier.border(1.dp, cs.primary.copy(alpha = 0.6f), pillShape)
								else Modifier,
							)
							.clickable { isAscending = asc }
							.padding(vertical = 8.dp),
						contentAlignment = Alignment.Center,
					) {
						Text(
							text = label,
							style = MaterialTheme.typography.labelMedium,
							fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
							color = if (selected) cs.onSurface else cs.onSurface.copy(alpha = 0.78f),
						)
					}
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
			) {
				TextButton(onClick = onDismiss) {
					Text("Cancel", color = cs.onSurface.copy(alpha = 0.78f))
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = { onSelect(selectedType.toSortOrder(isAscending)) },
					modifier = Modifier.heightIn(min = 42.dp),
				) {
					Text("Apply")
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
		Triple(ListMode.DETAILED_LIST, "Detailed list", "Cover, progress, reading time, rating"),
		Triple(ListMode.LIST, "Compact list", "Slim rows with title and progress"),
		Triple(ListMode.GRID, "Grid", "3-column cover grid with titles"),
		Triple(ListMode.COVER_ONLY, "Cover only", "Clean 3-column poster grid"),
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
				text = "Display options",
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
								unselectedColor = cs.onSurface.copy(alpha = 0.6f),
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
					Text("Close", color = cs.onSurface.copy(alpha = 0.78f))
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
		"Last 2 hours",
		"Today",
		"Not in favorites",
		"Clear all history",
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
				text = "Clear history",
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
								selectedColor = Color(0xFFFF6B6B),
								unselectedColor = cs.onSurface.copy(alpha = 0.6f),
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
					Text("Cancel", color = cs.onSurface.copy(alpha = 0.78f))
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = { onConfirm(selectedIndex) },
					colors = ButtonDefaults.buttonColors(
						containerColor = Color(0xFFD93F3F),
						contentColor = Color.White,
					),
					modifier = Modifier.heightIn(min = 42.dp),
				) {
					Text("Clear")
				}
			}
		}
	}
}

private fun groupHistoryEntries(
	entries: List<NativeHistoryEntry>,
	sortOrder: ListSortOrder,
	today: LocalDate,
): List<HistoryEntryGroup> {
	if (entries.isEmpty()) return emptyList()
	return when (sortOrder.type) {
		ListSortOrder.Type.LAST_READ -> {
			val zone = ZoneId.systemDefault()
			val dateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
			val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
			val grouped = LinkedHashMap<String, MutableList<NativeHistoryEntry>>()
			for (entry in entries) {
				val date = entry.history.updatedAt.atZone(zone).toLocalDate()
				val daysAgo = ChronoUnit.DAYS.between(date, today)
				val label = when {
					daysAgo < 0L -> "Upcoming"
					daysAgo == 0L -> "Today"
					daysAgo == 1L -> "Yesterday"
					daysAgo == 2L -> "Day before yesterday"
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
					ReadingProgress.isCompleted(percent) -> "Completed"
					percent in 0f..0.01f -> "Planned"
					percent in 0f..1f -> "Reading"
					else -> "Unknown"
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

private fun historyFilterOptionLabel(option: ListFilterOption): String = when (option) {
	ListFilterOption.Downloaded -> "On device"
	ListFilterOption.Macro.NEW_CHAPTERS -> "New chapters"
	ListFilterOption.Macro.COMPLETED -> "Completed"
	ListFilterOption.Macro.FAVORITE -> "Favorites"
	ListFilterOption.Macro.NSFW -> "18+"
	ListFilterOption.Macro.FEED_UNREAD -> "Unread"
	is ListFilterOption.Inverted -> when (option.option) {
		ListFilterOption.Macro.FAVORITE -> "Not in favorites"
		ListFilterOption.Macro.NSFW -> "SFW"
		ListFilterOption.Downloaded -> "Not downloaded"
		else -> option.titleText?.toString().orEmpty()
	}
	is ListFilterOption.State -> statusPillLabel(option.state)
	is ListFilterOption.Tag -> option.tag.title
	is ListFilterOption.Source -> {
		val customTitle = option.titleText?.toString()?.trim()
		when {
			!customTitle.isNullOrEmpty() -> customTitle
			option.mangaSource.unwrap() == LocalMangaSource -> "Local storage"
			else -> option.mangaSource.name
		}
	}
	is ListFilterOption.Favorite -> option.category.title
	is ListFilterOption.Branch -> option.titleText ?: "Default"
	is ListFilterOption.ReadingProgress -> when (option) {
		ListFilterOption.ReadingProgress.UNREAD -> "Unread"
		ListFilterOption.ReadingProgress.IN_PROGRESS -> "Reading"
		ListFilterOption.ReadingProgress.COMPLETED -> "Completed"
	}
	is ListFilterOption.SqlCondition -> historyFilterOptionLabel(option.delegate)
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

private fun formatHistoryTimestamp(instant: Instant, today: LocalDate): String {
	val zone = ZoneId.systemDefault()
	val zoned = instant.atZone(zone)
	val now = Instant.now()
	val minutesAgo = ChronoUnit.MINUTES.between(instant, now)
	val hoursAgo = ChronoUnit.HOURS.between(instant, now)
	val date = zoned.toLocalDate()
	return when {
		minutesAgo in 0L..0L -> "Just now"
		minutesAgo in 1L..59L -> "${minutesAgo}m ago"
		hoursAgo in 1L..11L && date == today -> "${hoursAgo}h ago"
		date == today -> zoned.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
		date == today.minusDays(1) -> "Yesterday · ${zoned.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))}"
		date.year == today.year -> zoned.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
		else -> zoned.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
	}
}

private fun statusPillLabel(state: MangaState?): String = when (state) {
	MangaState.ONGOING -> "Status: Ongoing"
	MangaState.FINISHED -> "Status: Finished"
	MangaState.PAUSED -> "Status: Paused"
	MangaState.ABANDONED -> "Status: Abandoned"
	MangaState.UPCOMING -> "Status: Upcoming"
	MangaState.RESTRICTED -> "Status: Restricted"
	null -> "Status"
}

private fun sortTypeLabel(type: ListSortOrder.Type): String = when (type) {
	ListSortOrder.Type.ALPHABETICAL -> "Title"
	ListSortOrder.Type.TOTAL_CHAPTERS -> "Total chapters"
	ListSortOrder.Type.LAST_READ -> "Last read"
	ListSortOrder.Type.UNREAD_COUNT -> "Unread count"
	ListSortOrder.Type.LATEST_CHAPTER -> "Latest chapter"
	ListSortOrder.Type.DATE_ADDED -> "Date added"
	ListSortOrder.Type.PROGRESS -> "Progress"
	ListSortOrder.Type.NEW_CHAPTERS -> "New chapters"
}
