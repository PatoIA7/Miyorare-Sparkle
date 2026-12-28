package org.koitharu.kotatsu.discovery.ui

import androidx.annotation.DrawableRes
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
import org.koitharu.kotatsu.core.model.MangaNovelSection
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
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
	onClearFilters: () -> Unit,
	onSortChange: (ListSortOrder) -> Unit,
	onToggleIncognito: () -> Unit,
	onClearHistory: (Instant?) -> Unit,
	onRemoveNotFavorite: () -> Unit,
	onRemoveEntry: (Long) -> Unit,
	onMangaClick: (Manga) -> Unit,
	onResumeClick: (Manga) -> Unit,
	onLoadMore: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val listState = rememberLazyListState()
	var showSortDialog by rememberSaveable { mutableStateOf(false) }
	var showClearDialog by rememberSaveable { mutableStateOf(false) }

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
	val isOnDevice = ListFilterOption.Downloaded in state.appliedFilters
	val isNewChapters = ListFilterOption.Macro.NEW_CHAPTERS in state.appliedFilters
	val hasActiveFilters = state.appliedFilters.isNotEmpty() || state.searchQuery.isNotBlank()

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

		// 2. Horizontal scrollable filter chips & quick actions
		item(key = "filters_and_actions") {
			HistoryFiltersAndActionsRow(
				activeStatus = activeStatus,
				isOnDevice = isOnDevice,
				isNewChapters = isNewChapters,
				isIncognito = state.isIncognito,
				sortOrder = state.sortOrder,
				onCycleStatus = onCycleStatus,
				onToggleOnDevice = { onToggleFilter(ListFilterOption.Downloaded) },
				onToggleNewChapters = { onToggleFilter(ListFilterOption.Macro.NEW_CHAPTERS) },
				onOpenSort = { showSortDialog = true },
				onToggleIncognito = onToggleIncognito,
				onOpenClear = { showClearDialog = true },
			)
		}

		// 3. Incognito Mode notice banner when active
		if (state.isIncognito) {
			item(key = "incognito_banner") {
				HistoryIncognitoBanner()
			}
		}

		// 4. Content states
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
						today = state.today,
						imageLoader = imageLoader,
						onMangaClick = onMangaClick,
						onResumeClick = onResumeClick,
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
private fun HistoryFiltersAndActionsRow(
	activeStatus: MangaState?,
	isOnDevice: Boolean,
	isNewChapters: Boolean,
	isIncognito: Boolean,
	sortOrder: ListSortOrder,
	onCycleStatus: () -> Unit,
	onToggleOnDevice: () -> Unit,
	onToggleNewChapters: () -> Unit,
	onOpenSort: () -> Unit,
	onToggleIncognito: () -> Unit,
	onOpenClear: () -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.horizontalScroll(rememberScrollState()),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		HistoryControlPill(
			label = statusPillLabel(activeStatus),
			iconRes = R.drawable.ic_status,
			isSelected = activeStatus != null,
			onClick = onCycleStatus,
		)
		HistoryControlPill(
			label = "On device",
			iconRes = R.drawable.ic_storage,
			isSelected = isOnDevice,
			onClick = onToggleOnDevice,
		)
		HistoryControlPill(
			label = "New chapters",
			iconRes = R.drawable.ic_updated,
			isSelected = isNewChapters,
			onClick = onToggleNewChapters,
		)
		HistoryControlPill(
			label = sortShortLabel(sortOrder),
			iconRes = R.drawable.ic_sort,
			isSelected = false,
			onClick = onOpenSort,
		)
		HistoryControlPill(
			label = "Incognito",
			iconRes = R.drawable.ic_incognito,
			isSelected = isIncognito,
			onClick = onToggleIncognito,
		)
		HistoryControlPill(
			label = "Clear",
			iconRes = R.drawable.ic_delete_all,
			isSelected = false,
			isDestructive = true,
			onClick = onOpenClear,
		)
	}
}

@Composable
private fun HistoryControlPill(
	label: String,
	@DrawableRes iconRes: Int,
	isSelected: Boolean,
	isDestructive: Boolean = false,
	onClick: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val shape = RoundedCornerShape(50)
	val contentColor = when {
		isDestructive -> Color(0xFFFF6B6B)
		isSelected -> cs.onSurface
		else -> cs.onSurface.copy(alpha = 0.82f)
	}
	Row(
		modifier = Modifier
			.then(
				if (isSelected) {
					Modifier
						.clip(shape)
						.background(cs.primary.copy(alpha = 0.24f), shape)
						.border(1.dp, cs.primary.copy(alpha = 0.58f), shape)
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
			fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
			color = contentColor,
			maxLines = 1,
		)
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
	today: LocalDate,
	imageLoader: ImageLoader,
	onMangaClick: (Manga) -> Unit,
	onResumeClick: (Manga) -> Unit,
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

		Column(
			modifier = Modifier
				.fillMaxWidth()
				.historySurface(shape = cardShape),
		) {
			group.items.forEachIndexed { index, entry ->
				HistoryEntryRow(
					entry = entry,
					today = today,
					imageLoader = imageLoader,
					onClick = { onMangaClick(entry.manga) },
					onResumeClick = { onResumeClick(entry.manga) },
					onRemoveClick = { onRemoveEntry(entry.manga.id) },
				)
				if (index < group.items.lastIndex) {
					HorizontalDivider(
						modifier = Modifier.padding(start = 82.dp, end = 14.dp),
						thickness = 0.5.dp,
						color = cs.onSurface.copy(alpha = 0.12f),
					)
				}
			}
		}
	}
}

@Composable
private fun HistoryEntryRow(
	entry: NativeHistoryEntry,
	today: LocalDate,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
	onResumeClick: () -> Unit,
	onRemoveClick: () -> Unit,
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

	Row(
		modifier = Modifier
			.fillMaxWidth()
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 11.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// Cover thumbnail
		Box(
			modifier = Modifier
				.width(56.dp)
				.height(80.dp)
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
			verticalArrangement = Arrangement.spacedBy(5.dp),
		) {
			Text(
				text = manga.title,
				style = MaterialTheme.typography.titleSmall,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
			)

			Text(
				text = chapterText,
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurface.copy(alpha = 0.78f),
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)

			LinearProgressIndicator(
				progress = { percent },
				modifier = Modifier
					.fillMaxWidth()
					.height(4.dp)
					.clip(RoundedCornerShape(50)),
				color = cs.primary,
				trackColor = cs.onSurface.copy(alpha = 0.14f),
				strokeCap = StrokeCap.Round,
			)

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

		// Trailing actions: Resume + Remove
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(4.dp),
		) {
			Box(
				modifier = Modifier
					.size(38.dp)
					.clip(CircleShape)
					.background(cs.primary.copy(alpha = 0.22f))
					.border(1.dp, cs.primary.copy(alpha = 0.45f), CircleShape)
					.clickable(onClick = onResumeClick),
				contentAlignment = Alignment.Center,
			) {
				Icon(
					painter = painterResource(R.drawable.ic_play),
					contentDescription = "Resume reading",
					tint = cs.onSurface,
					modifier = Modifier.size(18.dp),
				)
			}

			IconButton(
				onClick = onRemoveClick,
				modifier = Modifier.size(30.dp),
			) {
				Icon(
					painter = painterResource(R.drawable.ic_delete),
					contentDescription = "Remove from history",
					tint = cs.onSurface.copy(alpha = 0.65f),
					modifier = Modifier.size(16.dp),
				)
			}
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
				text = "Sort History",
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
				text = "Clear History",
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

private fun sortShortLabel(order: ListSortOrder): String = when (order.type) {
	ListSortOrder.Type.LAST_READ -> "Last read"
	ListSortOrder.Type.ALPHABETICAL -> "Title"
	ListSortOrder.Type.TOTAL_CHAPTERS -> "Chapters"
	ListSortOrder.Type.UNREAD_COUNT -> "Unread"
	ListSortOrder.Type.LATEST_CHAPTER -> "Latest"
	ListSortOrder.Type.DATE_ADDED -> "Added"
	ListSortOrder.Type.PROGRESS -> "Progress"
	ListSortOrder.Type.NEW_CHAPTERS -> "New ch."
}
