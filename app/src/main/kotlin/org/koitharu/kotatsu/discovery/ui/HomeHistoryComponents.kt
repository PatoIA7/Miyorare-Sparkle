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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.MangaNovelSection
import org.koitharu.kotatsu.history.ui.HistoryPulseSummary
import org.koitharu.kotatsu.history.ui.NativeHistoryEntry
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.parsers.model.MangaState
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

private val HISTORY_HEART_RED = Color(0xFFFF5C7A)

@Composable
internal fun HistorySectionToggle(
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
internal fun HistoryDynamicFilterChipsRow(
	activeStatus: MangaState?,
	isDoujinsOnly: Boolean,
	availableFilters: List<ListFilterOption>,
	appliedFilters: Set<ListFilterOption>,
	onCycleStatus: () -> Unit,
	onToggleDoujins: () -> Unit,
	onToggleFilter: (ListFilterOption) -> Unit,
	modifier: Modifier = Modifier,
) {
	val context = LocalContext.current
	val displayFilters = remember(availableFilters) {
		availableFilters.filterNot { it is ListFilterOption.State }
	}
	Row(
		modifier = modifier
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
internal fun HistoryPulseBar(
	pulse: HistoryPulseSummary,
	onContinueClick: () -> Unit,
	modifier: Modifier = Modifier,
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
		modifier = modifier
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
internal fun HistoryIncognitoBanner(
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val shape = RoundedCornerShape(16.dp)
	Row(
		modifier = modifier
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
internal fun HistoryGroupHeader(
	title: String,
	count: Int,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Row(
		modifier = modifier
			.fillMaxWidth()
			.padding(horizontal = 4.dp),
		horizontalArrangement = Arrangement.SpaceBetween,
		verticalAlignment = Alignment.CenterVertically,
	) {
		Text(
			text = title,
			style = MaterialTheme.typography.titleSmall,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
		)
		Text(
			text = if (count == 1) {
				stringResource(R.string.home_hub_title_count_one)
			} else {
				stringResource(R.string.home_hub_title_count_other, count)
			},
			style = MaterialTheme.typography.labelSmall,
			color = cs.onSurfaceVariant,
		)
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HistoryEntryRow(
	entry: NativeHistoryEntry,
	compact: Boolean,
	isFirstInGroup: Boolean,
	isLastInGroup: Boolean,
	isSelected: Boolean,
	isSelectionActive: Boolean,
	today: LocalDate,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	onResumeClick: () -> Unit,
	onToggleFavorite: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val context = LocalContext.current
	val density = LocalDensity.current
	val haptic = LocalHapticFeedback.current
	val cs = MaterialTheme.colorScheme
	val manga = entry.manga
	val history = entry.history
	val percent = history.percent.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
	val percentInt = (percent * 100f).roundToInt()

	val chapterText = remember(entry.lastChapterLabel, percentInt) {
		buildString {
			if (!entry.lastChapterLabel.isNullOrBlank()) {
				append(entry.lastChapterLabel)
				append(" · ")
			}
			append("$percentInt%")
		}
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

	val thumbWidthDp = if (compact) 44.dp else 56.dp
	val thumbHeightDp = if (compact) 62.dp else 80.dp
	val thumbWidthPx = with(density) { thumbWidthDp.roundToPx() }
	val thumbHeightPx = with(density) { thumbHeightDp.roundToPx() }
	val coverUrl = manga.coverUrl ?: manga.largeCoverUrl
	val coverRequest = remember(context, coverUrl, thumbWidthPx, thumbHeightPx) {
		ImageRequest.Builder(context)
			.data(coverUrl)
			.size(Size(thumbWidthPx, thumbHeightPx))
			.crossfade(true)
			.build()
	}

	val itemShape = remember(isFirstInGroup, isLastInGroup) {
		RoundedCornerShape(
			topStart = if (isFirstInGroup) 22.dp else 0.dp,
			topEnd = if (isFirstInGroup) 22.dp else 0.dp,
			bottomStart = if (isLastInGroup) 22.dp else 0.dp,
			bottomEnd = if (isLastInGroup) 22.dp else 0.dp,
		)
	}

	val darkTheme = cs.background.luminance() < 0.5f
	val rowBg = if (darkTheme && cs.background == Color.Black) Color(0xFF121216) else cs.surfaceContainer

	Column(
		modifier = modifier
			.fillMaxWidth()
			.historySurface(shape = itemShape),
	) {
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
					.width(thumbWidthDp)
					.height(thumbHeightDp)
					.clip(RoundedCornerShape(10.dp))
					.background(cs.surfaceContainerHigh),
			) {
				AsyncImage(
					model = coverRequest,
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

		if (!isLastInGroup) {
			HorizontalDivider(
				modifier = Modifier
					.background(rowBg)
					.padding(start = if (compact) 68.dp else 82.dp, end = 14.dp),
				thickness = 0.5.dp,
				color = cs.onSurface.copy(alpha = 0.12f),
			)
		}
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HistoryGridCard(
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
	val density = LocalDensity.current
	val haptic = LocalHapticFeedback.current
	val cs = MaterialTheme.colorScheme
	val manga = entry.manga
	val percent = entry.history.percent.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
	val shape = RoundedCornerShape(14.dp)

	val thumbWidthPx = with(density) { 140.dp.roundToPx() }
	val thumbHeightPx = with(density) { 210.dp.roundToPx() }
	val coverUrl = manga.coverUrl ?: manga.largeCoverUrl
	val coverRequest = remember(context, coverUrl, thumbWidthPx, thumbHeightPx) {
		ImageRequest.Builder(context)
			.data(coverUrl)
			.size(Size(thumbWidthPx, thumbHeightPx))
			.crossfade(true)
			.build()
	}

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
				model = coverRequest,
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
internal fun HistoryEmptyState(
	hasFilters: Boolean,
	searchQuery: String,
	onResetFilters: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Column(
		modifier = modifier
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
