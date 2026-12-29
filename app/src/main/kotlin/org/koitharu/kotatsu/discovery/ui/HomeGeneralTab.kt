package org.koitharu.kotatsu.discovery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size as CoilSize
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementProgress
import org.koitharu.kotatsu.readerjourney.domain.ReaderProfileSettings
import org.koitharu.kotatsu.stats.domain.ReadingStats
import org.koitharu.kotatsu.stats.ui.titleRes as achievementTitleRes
import kotlin.math.roundToInt

@Composable
private fun localizedShowcaseRowLabel(raw: String): String = when (raw) {
	"Manga" -> stringResource(R.string.home_hub_format_manga)
	"Novels" -> stringResource(R.string.home_hub_format_novels)
	"Doujins" -> stringResource(R.string.home_hub_format_doujins)
	"Authors" -> stringResource(R.string.authors)
	else -> raw
}

@Composable
private fun localizedEstChapterLabel(raw: String): String {
	return when {
		raw == "Next Chapter" -> stringResource(R.string.home_hub_next_chapter)
		raw.startsWith("Est. Ch. ") -> stringResource(R.string.home_hub_est_ch, raw.removePrefix("Est. Ch. "))
		else -> raw
	}
}

@Composable
private fun localizedRelativeDayLabel(raw: String): String = when {
	raw == "Due" -> stringResource(R.string.home_hub_due)
	raw == "Today" -> stringResource(R.string.today)
	raw == "Tomorrow" -> stringResource(R.string.home_hub_tomorrow)
	raw == "Next week" -> stringResource(R.string.home_hub_next_week)
	raw.startsWith("In ") && raw.endsWith("d") -> {
		val days = raw.removePrefix("In ").removeSuffix("d").toIntOrNull()
		if (days != null) stringResource(R.string.home_hub_in_days, days) else raw
	}
	raw.startsWith("In ") && raw.endsWith("w") -> {
		val weeks = raw.removePrefix("In ").removeSuffix("w").toIntOrNull()
		if (weeks != null) stringResource(R.string.home_hub_in_weeks, weeks) else raw
	}
	else -> raw
}

@Composable
fun HomeGeneralTab(
	snapshot: HomeSummarySnapshot,
	stats: ReadingStats,
	profile: ReaderProfileSettings,
	imageLoader: ImageLoader,
	bottomInset: Dp,
	onOpenShowcase: () -> Unit,
	onOpenAchievements: () -> Unit,
	onOpenStatistics: () -> Unit,
	onOpenCalendar: () -> Unit,
	onMangaClick: (Manga) -> Unit,
	onUpdateAnnualGoal: (Int) -> Unit,
	modifier: Modifier = Modifier,
) {
	var showGoalDialog by rememberSaveable { mutableStateOf(false) }

	LazyColumn(
		modifier = modifier.fillMaxSize(),
		contentPadding = PaddingValues(
			start = 16.dp,
			end = 16.dp,
			top = 10.dp,
			bottom = bottomInset + FLOATING_NAV_BOTTOM_CLEARANCE,
		),
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		// 1) Statistics & Journey Card
		item(key = "stats_journey", contentType = "general_stats_card") {
			StatisticsJourneyCard(
				snapshot = snapshot,
				stats = stats,
				onClick = onOpenStatistics,
			)
		}

		// 2) Favorites Showcase Preview Card
		item(key = "showcase_preview", contentType = "general_showcase_preview") {
			FavoritesShowcasePreviewCard(
				rows = snapshot.showcaseRows,
				imageLoader = imageLoader,
				onOpenShowcase = onOpenShowcase,
			)
		}

		// 3) Upcoming Releases Section
		item(key = "upcoming_releases", contentType = "general_upcoming_releases") {
			UpcomingReleasesCard(
				releases = snapshot.upcomingReleases,
				imageLoader = imageLoader,
				onOpenCalendar = onOpenCalendar,
				onMangaClick = onMangaClick,
			)
		}

		// 4) Annual Goal & Achievements Section
		item(key = "annual_goal_achievements", contentType = "general_goal_achievements") {
			AnnualGoalAndAchievementsCard(
				completedCount = snapshot.annualCompletedCount,
				goalTarget = profile.annualGoal,
				achievements = stats.achievements,
				onEditGoal = { showGoalDialog = true },
				onOpenAchievements = onOpenAchievements,
			)
		}

		// 5) Your Reading DNA Card
		item(key = "reading_dna", contentType = "general_reading_dna") {
			ReadingDnaCard(
				topGenres = snapshot.dnaTopGenres,
				formats = snapshot.dnaFormats,
			)
		}
	}

	if (showGoalDialog) {
		AnnualGoalEditDialog(
			currentTarget = profile.annualGoal,
			onDismiss = { showGoalDialog = false },
			onConfirm = { newTarget ->
				onUpdateAnnualGoal(newTarget)
				showGoalDialog = false
			},
		)
	}
}

@Composable
private fun StatisticsJourneyCard(
	snapshot: HomeSummarySnapshot,
	stats: ReadingStats,
	onClick: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val totalChapters = remember(stats.journeyCompletedChapters, stats.chapters) {
		formatCount(maxOf(stats.journeyCompletedChapters, stats.chapters.toLong()))
	}
	val totalTime = remember(stats.totalDuration) {
		formatDurationCompact(stats.totalDuration)
	}
	val completedTitles = remember(stats.journeyTitleCount, snapshot.annualCompletedCount) {
		formatCount(maxOf(stats.journeyTitleCount.toInt(), snapshot.annualCompletedCount))
	}
	val weekDuration = remember(snapshot.last7Days) {
		formatDurationCompact(snapshot.last7Days.sumOf { it.durationMs })
	}

	Column(
		modifier = Modifier
			.fillMaxWidth()
			.summaryCardSurface()
			.clickable(onClick = onClick)
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(14.dp),
	) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(
				text = stringResource(R.string.home_hub_stats_journey),
				style = MaterialTheme.typography.titleMedium,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)
			Icon(
				painter = painterResource(R.drawable.ic_chevron_right),
				contentDescription = stringResource(R.string.home_hub_open_statistics_cd),
				tint = cs.onSurfaceVariant,
				modifier = Modifier.size(20.dp),
			)
		}

		// 3 equal-width stat boxes
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			CompactStatBox(
				value = totalChapters,
				label = stringResource(R.string.home_hub_chapters_read),
				modifier = Modifier.weight(1f),
			)
			CompactStatBox(
				value = totalTime,
				label = stringResource(R.string.home_hub_reading_time),
				modifier = Modifier.weight(1f),
			)
			CompactStatBox(
				value = completedTitles,
				label = stringResource(R.string.home_hub_completed),
				modifier = Modifier.weight(1f),
			)
		}

		// Last 7 Days Bar Chart (Mon-Sun)
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(
					text = stringResource(R.string.home_hub_last_7_days),
					style = MaterialTheme.typography.labelLarge,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurface,
				)
				Text(
					text = weekDuration,
					style = MaterialTheme.typography.labelMedium,
					color = cs.onSurfaceVariant,
				)
			}
			WeeklyBarChart(
				bars = snapshot.last7Days,
				highlightPeak = false,
				chartHeight = 82.dp,
			)
		}
	}
}

@Composable
private fun CompactStatBox(
	value: String,
	label: String,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Column(
		modifier = modifier
			.summaryInsetSurface()
			.padding(horizontal = 8.dp, vertical = 12.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(4.dp),
	) {
		Text(
			text = value,
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
		Text(
			text = label,
			style = MaterialTheme.typography.labelSmall,
			color = cs.onSurfaceVariant,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			textAlign = TextAlign.Center,
		)
	}
}

@Composable
private fun FavoritesShowcasePreviewCard(
	rows: List<HomeShowcaseRow>,
	imageLoader: ImageLoader,
	onOpenShowcase: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.summaryCardSurface()
			.padding(vertical = 14.dp),
	) {
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp)
				.padding(bottom = 8.dp),
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(
				text = stringResource(R.string.home_hub_favorites_showcase),
				style = MaterialTheme.typography.titleMedium,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)
			Text(
				text = stringResource(R.string.home_hub_view_all),
				style = MaterialTheme.typography.labelMedium,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurfaceVariant,
				modifier = Modifier
					.clip(RoundedCornerShape(50))
					.clickable(onClick = onOpenShowcase)
					.padding(horizontal = 8.dp, vertical = 4.dp),
			)
		}

		rows.forEachIndexed { index, row ->
			if (index > 0) {
				HorizontalDivider(
					modifier = Modifier.padding(horizontal = 16.dp),
					color = cs.onSurface.copy(alpha = 0.08f),
				)
			}
			ShowcasePreviewRow(
				row = row,
				imageLoader = imageLoader,
				onClick = onOpenShowcase,
			)
		}
	}
}

@Composable
private fun ShowcasePreviewRow(
	row: HomeShowcaseRow,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val density = LocalDensity.current
	val avatarSize = 30.dp
	val avatarSizePx = remember(density) { with(density) { avatarSize.roundToPx() } }

	Row(
		modifier = Modifier
			.fillMaxWidth()
			.clickable(onClick = onClick)
			.padding(horizontal = 16.dp, vertical = 10.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.SpaceBetween,
	) {
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = localizedShowcaseRowLabel(row.label),
				style = MaterialTheme.typography.bodyMedium,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
			)
			Text(
				text = stringResource(R.string.home_hub_saved_count, row.totalCount),
				style = MaterialTheme.typography.labelSmall,
				color = cs.onSurfaceVariant,
			)
		}

		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			if (row.coverUrls.isNotEmpty()) {
				val overlap = 10.dp
				val totalWidth = avatarSize + (avatarSize - overlap) * (row.coverUrls.size - 1)
				Box(modifier = Modifier.width(totalWidth).height(avatarSize)) {
					row.coverUrls.forEachIndexed { idx, url ->
						val imageRequest = remember(context, url, avatarSizePx) {
							ImageRequest.Builder(context)
								.data(url)
								.size(CoilSize(avatarSizePx, avatarSizePx))
								.crossfade(true)
								.build()
						}
						AsyncImage(
							model = imageRequest,
							imageLoader = imageLoader,
							contentDescription = null,
							contentScale = ContentScale.Crop,
							modifier = Modifier
								.offset(x = (avatarSize - overlap) * idx)
								.size(avatarSize)
								.clip(CircleShape)
								.background(cs.surfaceContainerHigh)
								.border(1.5.dp, cs.surfaceContainer, CircleShape),
						)
					}
				}
			}

			if (row.extraCount > 0) {
				Box(
					modifier = Modifier
						.clip(RoundedCornerShape(50))
						.background(cs.surfaceContainerHigh)
						.padding(horizontal = 7.dp, vertical = 3.dp),
				) {
					Text(
						text = "+${row.extraCount}",
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.SemiBold,
						color = cs.onSurface,
					)
				}
			}

			Icon(
				painter = painterResource(R.drawable.ic_chevron_right),
				contentDescription = null,
				tint = cs.onSurfaceVariant,
				modifier = Modifier.size(18.dp),
			)
		}
	}
}

@Composable
private fun UpcomingReleasesCard(
	releases: List<HomeUpcomingRelease>,
	imageLoader: ImageLoader,
	onOpenCalendar: () -> Unit,
	onMangaClick: (Manga) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val density = LocalDensity.current
	val coverWidthPx = remember(density) { with(density) { 44.dp.roundToPx() } }
	val coverHeightPx = remember(density) { with(density) { 60.dp.roundToPx() } }

	Column(
		modifier = Modifier
			.fillMaxWidth()
			.summaryCardSurface()
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
		) {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Icon(
					painter = painterResource(R.drawable.ic_history_calendar),
					contentDescription = null,
					tint = cs.onSurface,
					modifier = Modifier.size(18.dp),
				)
				Text(
					text = stringResource(R.string.home_hub_upcoming_releases),
					style = MaterialTheme.typography.titleMedium,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
				)
			}
			Row(
				modifier = Modifier
					.clip(RoundedCornerShape(50))
					.clickable(onClick = onOpenCalendar)
					.padding(horizontal = 8.dp, vertical = 4.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(2.dp),
			) {
				Text(
					text = stringResource(R.string.home_hub_calendar),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurfaceVariant,
				)
				Icon(
					painter = painterResource(R.drawable.ic_chevron_right),
					contentDescription = null,
					tint = cs.onSurfaceVariant,
					modifier = Modifier.size(16.dp),
				)
			}
		}

		if (releases.isEmpty()) {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.summaryInsetSurface()
					.padding(horizontal = 16.dp, vertical = 18.dp),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				Text(
					text = stringResource(R.string.home_hub_no_predicted_releases),
					style = MaterialTheme.typography.bodyMedium,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurface,
				)
				Text(
					text = stringResource(R.string.home_hub_no_predicted_releases_summary),
					style = MaterialTheme.typography.bodySmall,
					color = cs.onSurfaceVariant,
					textAlign = TextAlign.Center,
				)
			}
		} else {
			Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
				releases.forEach { release ->
					val coverRequest = remember(context, release.manga.coverUrl, coverWidthPx, coverHeightPx) {
						ImageRequest.Builder(context)
							.data(release.manga.coverUrl)
							.size(CoilSize(coverWidthPx, coverHeightPx))
							.crossfade(true)
							.build()
					}
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.summaryInsetSurface(shape = RoundedCornerShape(14.dp))
							.clickable { onMangaClick(release.manga) }
							.padding(10.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(12.dp),
					) {
						AsyncImage(
							model = coverRequest,
							imageLoader = imageLoader,
							contentDescription = release.manga.title,
							contentScale = ContentScale.Crop,
							modifier = Modifier
								.size(width = 44.dp, height = 60.dp)
								.clip(RoundedCornerShape(8.dp))
								.background(cs.surfaceContainerHigh),
						)
						Column(
							modifier = Modifier.weight(1f),
							verticalArrangement = Arrangement.spacedBy(3.dp),
						) {
							Text(
								text = release.manga.title,
								style = MaterialTheme.typography.bodyMedium,
								fontWeight = FontWeight.SemiBold,
								color = cs.onSurface,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
							Text(
								text = localizedEstChapterLabel(release.estimatedChapterLabel),
								style = MaterialTheme.typography.labelMedium,
								color = cs.onSurfaceVariant,
								maxLines = 1,
							)
							Text(
								text = release.sourceLabel,
								style = MaterialTheme.typography.labelSmall,
								color = cs.onSurfaceVariant,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
						}
						Box(
							modifier = Modifier
								.clip(RoundedCornerShape(50))
								.background(cs.primaryContainer)
								.padding(horizontal = 10.dp, vertical = 5.dp),
						) {
							Text(
								text = localizedRelativeDayLabel(release.relativeDayLabel),
								style = MaterialTheme.typography.labelSmall,
								fontWeight = FontWeight.SemiBold,
								color = cs.onPrimaryContainer,
								maxLines = 1,
							)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun AnnualGoalAndAchievementsCard(
	completedCount: Int,
	goalTarget: Int,
	achievements: List<ReaderAchievementProgress>,
	onEditGoal: () -> Unit,
	onOpenAchievements: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val safeTarget = goalTarget.coerceAtLeast(1)
	val fraction = remember(completedCount, safeTarget) {
		(completedCount.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
	}
	val percent = remember(fraction) { (fraction * 100f).roundToInt() }
	val remaining = remember(completedCount, safeTarget) { (safeTarget - completedCount).coerceAtLeast(0) }

	val unlockedSorted = remember(achievements) {
		achievements.filter { it.isUnlocked }.sortedByDescending { it.unlockedAt ?: 0L }
	}
	val recentThree = remember(unlockedSorted) { unlockedSorted.take(3) }
	val extraUnlocked = remember(unlockedSorted, recentThree) {
		(unlockedSorted.size - recentThree.size).coerceAtLeast(0)
	}

	Column(
		modifier = Modifier.fillMaxWidth(),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// Editable Annual Reading Goal Card
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.summaryCardSurface()
				.clickable(onClick = onEditGoal)
				.padding(16.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.CenterVertically,
			) {
				Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
					Text(
						text = stringResource(R.string.home_hub_annual_reading_goal),
						style = MaterialTheme.typography.titleMedium,
						fontWeight = FontWeight.Bold,
						color = cs.onSurface,
					)
					Text(
						text = stringResource(R.string.home_hub_annual_goal_subtitle),
						style = MaterialTheme.typography.labelSmall,
						color = cs.onSurfaceVariant,
					)
				}
				Box(
					modifier = Modifier
						.size(34.dp)
						.clip(CircleShape)
						.background(cs.surfaceContainerHigh),
					contentAlignment = Alignment.Center,
				) {
					Icon(
						painter = painterResource(R.drawable.ic_edit),
						contentDescription = stringResource(R.string.home_hub_edit_goal_cd),
						tint = cs.onSurface,
						modifier = Modifier.size(16.dp),
					)
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.Bottom,
			) {
				Text(
					text = stringResource(R.string.home_hub_annual_goal_progress, completedCount, safeTarget),
					style = MaterialTheme.typography.titleLarge,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
				)
				Text(
					text = "$percent%",
					style = MaterialTheme.typography.titleMedium,
					fontWeight = FontWeight.Bold,
					color = cs.primary,
				)
			}

			LinearProgressIndicator(
				progress = { fraction },
				modifier = Modifier
					.fillMaxWidth()
					.height(8.dp)
					.clip(RoundedCornerShape(50)),
				color = cs.primary,
				trackColor = cs.onSurface.copy(alpha = 0.14f),
				strokeCap = StrokeCap.Round,
			)

			Text(
				text = if (remaining == 0) {
					stringResource(R.string.home_hub_annual_goal_reached)
				} else {
					stringResource(R.string.home_hub_annual_goal_remaining, remaining)
				},
				style = MaterialTheme.typography.labelMedium,
				color = cs.onSurfaceVariant,
			)
		}

		// Recent Achievements Row
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.summaryCardSurface()
				.padding(16.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(
					text = stringResource(R.string.home_hub_recent_achievements),
					style = MaterialTheme.typography.titleMedium,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
				)
				Text(
					text = stringResource(R.string.home_hub_see_all),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurfaceVariant,
					modifier = Modifier
						.clip(RoundedCornerShape(50))
						.clickable(onClick = onOpenAchievements)
						.padding(horizontal = 8.dp, vertical = 4.dp),
				)
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(10.dp),
			) {
				if (recentThree.isEmpty()) {
					Text(
						text = stringResource(R.string.home_hub_recent_achievements_empty),
						style = MaterialTheme.typography.bodySmall,
						color = cs.onSurfaceVariant,
						modifier = Modifier.weight(1f),
					)
				} else {
					recentThree.forEach { badge ->
						Column(
							modifier = Modifier
								.weight(1f)
								.summaryInsetSurface(shape = RoundedCornerShape(14.dp))
								.clickable(onClick = onOpenAchievements)
								.padding(vertical = 10.dp, horizontal = 6.dp),
							horizontalAlignment = Alignment.CenterHorizontally,
							verticalArrangement = Arrangement.spacedBy(6.dp),
						) {
							Box(
								modifier = Modifier
									.size(36.dp)
									.clip(CircleShape)
									.background(cs.primaryContainer),
								contentAlignment = Alignment.Center,
							) {
								Icon(
									painter = painterResource(badge.id.iconRes()),
									contentDescription = null,
									tint = cs.onPrimaryContainer,
									modifier = Modifier.size(18.dp),
								)
							}
							Text(
								text = stringResource(badge.id.achievementTitleRes),
								style = MaterialTheme.typography.labelSmall,
								fontWeight = FontWeight.SemiBold,
								color = cs.onSurface,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
								textAlign = TextAlign.Center,
							)
						}
					}
				}

				Box(
					modifier = Modifier
						.heightIn(min = 74.dp)
						.clip(RoundedCornerShape(14.dp))
						.background(cs.surfaceContainerHigh)
						.clickable(onClick = onOpenAchievements)
						.padding(horizontal = 14.dp),
					contentAlignment = Alignment.Center,
				) {
					Text(
						text = if (extraUnlocked > 0) "+$extraUnlocked" else stringResource(R.string.home_hub_all),
						style = MaterialTheme.typography.labelLarge,
						fontWeight = FontWeight.Bold,
						color = cs.onSurface,
					)
				}
			}
		}
	}
}

@Composable
private fun AnnualGoalEditDialog(
	currentTarget: Int,
	onDismiss: () -> Unit,
	onConfirm: (Int) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	var input by remember { mutableStateOf(currentTarget.toString()) }
	val parsed = input.trim().toIntOrNull()
	val isValid = parsed != null && parsed in 1..999

	Dialog(onDismissRequest = onDismiss) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.summaryCardSurface(shape = RoundedCornerShape(24.dp))
				.padding(20.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Text(
				text = stringResource(R.string.home_hub_set_annual_goal),
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)
			Text(
				text = stringResource(R.string.home_hub_set_annual_goal_summary),
				style = MaterialTheme.typography.bodyMedium,
				color = cs.onSurfaceVariant,
			)
			OutlinedTextField(
				value = input,
				onValueChange = { raw ->
					if (raw.length <= 3 && raw.all { it.isDigit() }) {
						input = raw
					}
				},
				label = { Text(stringResource(R.string.home_hub_target_series), color = cs.onSurfaceVariant) },
				singleLine = true,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
				colors = OutlinedTextFieldDefaults.colors(
					focusedTextColor = cs.onSurface,
					unfocusedTextColor = cs.onSurface,
					focusedBorderColor = cs.primary,
					unfocusedBorderColor = cs.onSurface.copy(alpha = 0.35f),
					cursorColor = cs.primary,
				),
				modifier = Modifier.fillMaxWidth(),
			)
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
				verticalAlignment = Alignment.CenterVertically,
			) {
				TextButton(onClick = onDismiss) {
					Text(stringResource(R.string.home_hub_cancel), color = cs.onSurfaceVariant)
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = { parsed?.let(onConfirm) },
					enabled = isValid,
					colors = ButtonDefaults.buttonColors(
						containerColor = cs.primary,
						contentColor = cs.onPrimary,
					),
				) {
					Text(stringResource(R.string.save), color = cs.onPrimary)
				}
			}
		}
	}
}

@Composable
private fun ReadingDnaCard(
	topGenres: List<HomeGenreBucket>,
	formats: List<HomeFormatBucket>,
) {
	val cs = MaterialTheme.colorScheme
	val visibleGenres = remember(topGenres) { topGenres.take(3) }
	val totalPct = remember(formats) { formats.sumOf { it.percentage } }
	val positiveFormats = remember(formats) { formats.filter { it.percentage > 0 } }

	Column(
		modifier = Modifier
			.fillMaxWidth()
			.summaryCardSurface()
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(14.dp),
	) {
		Text(
			text = stringResource(R.string.home_hub_your_reading_dna),
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
		)

		// Top 3 genre pills with %
		if (visibleGenres.isEmpty()) {
			Text(
				text = stringResource(R.string.home_hub_reading_dna_empty),
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurfaceVariant,
			)
		} else {
			LazyRow(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(
					items = visibleGenres,
					key = { it.label },
					contentType = { "dna_genre_pill" },
				) { genre ->
					Row(
						modifier = Modifier
							.clip(RoundedCornerShape(50))
							.background(cs.secondaryContainer)
							.padding(horizontal = 12.dp, vertical = 6.dp),
						horizontalArrangement = Arrangement.spacedBy(6.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						Text(
							text = genre.label,
							style = MaterialTheme.typography.labelMedium,
							fontWeight = FontWeight.SemiBold,
							color = cs.onSecondaryContainer,
						)
						Text(
							text = "${genre.percentage}%",
							style = MaterialTheme.typography.labelSmall,
							fontWeight = FontWeight.Bold,
							color = cs.onSecondaryContainer.copy(alpha = 0.85f),
						)
					}
				}
			}
		}

		// Segmented horizontal format bar
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.height(10.dp)
				.clip(RoundedCornerShape(50))
				.background(cs.onSurface.copy(alpha = 0.10f)),
		) {
			if (totalPct > 0) {
				positiveFormats.forEach { bucket ->
					Box(
						modifier = Modifier
							.weight(bucket.percentage.toFloat().coerceAtLeast(1f))
							.fillMaxHeight()
							.background(formatColor(bucket.format, cs.primary, cs.tertiary)),
					)
				}
			}
		}

		// Legend
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
		) {
			formats.forEach { bucket ->
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Box(
						modifier = Modifier
							.size(9.dp)
							.clip(CircleShape)
							.background(formatColor(bucket.format, cs.primary, cs.tertiary)),
					)
					Text(
						text = "${stringResource(bucket.format.labelRes)} ${bucket.percentage}%",
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.Medium,
						color = cs.onSurface,
					)
				}
			}
		}
	}
}
