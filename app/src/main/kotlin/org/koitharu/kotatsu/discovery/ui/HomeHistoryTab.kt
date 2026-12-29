package org.koitharu.kotatsu.discovery.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import org.koitharu.kotatsu.core.model.MangaNovelSection
import org.koitharu.kotatsu.core.prefs.ListMode
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import org.koitharu.kotatsu.history.ui.NativeHistoryEntry
import org.koitharu.kotatsu.history.ui.NativeHistoryUiState
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.list.domain.ListSortOrder
import org.koitharu.kotatsu.parsers.model.Manga
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private val HISTORY_NAV_BOTTOM_CLEARANCE = 108.dp
private val HISTORY_STAR_AMBER_DARK = Color(0xFFFFC107)
private val HISTORY_STAR_AMBER_LIGHT = Color(0xFF8A5A00)

@Composable
internal fun adaptiveHistoryStarColor(): Color {
	val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
	return if (darkTheme) HISTORY_STAR_AMBER_DARK else HISTORY_STAR_AMBER_LIGHT
}

internal data class HistoryEntryGroup(
	val key: String,
	val title: String?,
	val items: List<NativeHistoryEntry>,
	val gridRows: List<List<NativeHistoryEntry>>,
)

@Composable
internal fun Modifier.historySurface(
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
	val hasActiveFilters = remember(state.appliedFilters, state.isDoujinsOnly, state.searchQuery) {
		state.appliedFilters.isNotEmpty() || state.isDoujinsOnly || state.searchQuery.isNotBlank()
	}
	val isSelectionActive = selectedIds.isNotEmpty()

	LazyColumn(
		state = listState,
		modifier = modifier.fillMaxSize(),
		contentPadding = PaddingValues(
			start = 16.dp,
			end = 16.dp,
			top = 4.dp,
			bottom = bottomInset + HISTORY_NAV_BOTTOM_CLEARANCE,
		),
	) {
		// 1. Segmented Pill Toggle: Manga | Novels
		item(key = "section_toggle", contentType = "history_section_toggle") {
			HistorySectionToggle(
				selected = state.selectedSection,
				onSelect = onSectionChange,
				modifier = Modifier
					.fillMaxWidth()
					.padding(bottom = 12.dp),
			)
		}

		// 2. Dynamic Horizontal Filter Chips Row (no Incognito / Clear)
		item(key = "filters_row", contentType = "history_filters_row") {
			HistoryDynamicFilterChipsRow(
				activeStatus = activeStatus,
				isDoujinsOnly = state.isDoujinsOnly,
				availableFilters = state.availableFilters,
				appliedFilters = state.appliedFilters,
				onCycleStatus = onCycleStatus,
				onToggleDoujins = onToggleDoujins,
				onToggleFilter = onToggleFilter,
				modifier = Modifier.padding(bottom = 12.dp),
			)
		}

		// 3. Incognito Mode notice banner when active
		if (state.isIncognito) {
			item(key = "incognito_banner", contentType = "history_incognito_banner") {
				HistoryIncognitoBanner(
					modifier = Modifier.padding(bottom = 12.dp),
				)
			}
		}

		// 4. Compact History Pulse bar when history entries exist
		if (state.entries.isNotEmpty()) {
			item(key = "history_pulse", contentType = "history_pulse") {
				HistoryPulseBar(
					pulse = state.pulse,
					onContinueClick = {
						state.pulse.mostRecentEntry?.let { onResumeClick(it.manga) }
					},
					modifier = Modifier.padding(bottom = 12.dp),
				)
			}
		}

		// 5. Content states (flattened per row/card for optimal LazyColumn recycling)
		when {
			state.isLoading && state.entries.isEmpty() -> {
				item(key = "loading_state", contentType = "history_loading") {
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
				item(key = "empty_state", contentType = "history_empty") {
					HistoryEmptyState(
						hasFilters = hasActiveFilters,
						searchQuery = state.searchQuery,
						onResetFilters = onClearFilters,
					)
				}
			}

			else -> {
				groups.forEachIndexed { groupIndex, group ->
					val groupTopPadding = if (groupIndex == 0) 0.dp else 12.dp
					if (!group.title.isNullOrBlank()) {
						item(
							key = "${group.key}:header",
							contentType = "history_group_header",
						) {
							HistoryGroupHeader(
								title = group.title,
								count = group.items.size,
								modifier = Modifier.padding(top = groupTopPadding, bottom = 6.dp),
							)
						}
					}

					when (state.listMode) {
						ListMode.GRID, ListMode.COVER_ONLY -> {
							val showTitle = state.listMode == ListMode.GRID
							itemsIndexed(
								items = group.gridRows,
								key = { _, rowItems -> "${group.key}:row:${rowItems.first().manga.id}" },
								contentType = { _, _ ->
									if (showTitle) "history_grid_row" else "history_cover_row"
								},
							) { rowIndex, rowItems ->
								val rowTopPadding = when {
									rowIndex > 0 -> 10.dp
									group.title.isNullOrBlank() -> groupTopPadding
									else -> 0.dp
								}
								Row(
									modifier = Modifier
										.fillMaxWidth()
										.padding(top = rowTopPadding),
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

						ListMode.LIST, ListMode.DETAILED_LIST -> {
							val compact = state.listMode == ListMode.LIST
							itemsIndexed(
								items = group.items,
								key = { _, entry -> "${group.key}:${entry.manga.id}" },
								contentType = { _, _ ->
									if (compact) "history_row_compact" else "history_row_detailed"
								},
							) { index, entry ->
								val isSelected = entry.manga.id in selectedIds
								val isFirstInGroup = index == 0
								val isLastInGroup = index == group.items.lastIndex
								val rowTopPadding = if (isFirstInGroup && group.title.isNullOrBlank()) {
									groupTopPadding
								} else {
									0.dp
								}
								HistoryEntryRow(
									entry = entry,
									compact = compact,
									isFirstInGroup = isFirstInGroup,
									isLastInGroup = isLastInGroup,
									isSelected = isSelected,
									isSelectionActive = isSelectionActive,
									today = state.today,
									imageLoader = imageLoader,
									onClick = {
										if (isSelectionActive) onToggleSelection(entry.manga.id)
										else onMangaClick(entry.manga)
									},
									onLongClick = { onStartSelection(entry.manga.id) },
									onResumeClick = { onResumeClick(entry.manga) },
									onToggleFavorite = { onToggleFavorite(entry.manga) },
									modifier = Modifier.padding(top = rowTopPadding),
								)
							}
						}
					}
				}

				if (state.hasMore) {
					item(key = "load_more_spinner", contentType = "history_load_more") {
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
