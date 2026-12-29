package org.koitharu.kotatsu.discovery.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size as CoilSize
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementId
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementMetric
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementProgress
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementRarity
import org.koitharu.kotatsu.readerjourney.domain.ReaderJourneyRules
import org.koitharu.kotatsu.readerjourney.domain.ReaderProfileSettings
import org.koitharu.kotatsu.stats.domain.ReadingStats
import org.koitharu.kotatsu.stats.ui.titleRes as achievementTitleRes
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private val FLOATING_NAV_BOTTOM_CLEARANCE = 108.dp

private fun formatDurationCompact(durationMs: Long): String {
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

private fun formatHoursDecimal(durationMs: Long): String {
	if (durationMs <= 0L) return "0.0h"
	val hours = durationMs.toDouble() / TimeUnit.HOURS.toMillis(1)
	return if (hours < 1.0) {
		"${TimeUnit.MILLISECONDS.toMinutes(durationMs).coerceAtLeast(1)}m"
	} else {
		String.format(Locale.US, "%.1fh", hours)
	}
}

private fun formatCount(value: Long): String = NumberFormat.getIntegerInstance(Locale.US).format(value)
private fun formatCount(value: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(value)

@Composable
private fun Modifier.summaryCardSurface(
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
private fun Modifier.summaryInsetSurface(
	shape: Shape = RoundedCornerShape(16.dp),
): Modifier {
	val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
	return clip(shape).background(containerColor, shape)
}

private fun formatColor(format: HomeReadingFormat, primary: Color, tertiary: Color): Color = when (format) {
	HomeReadingFormat.MANGA -> primary
	HomeReadingFormat.NOVELS -> Color(0xFF4DD0E1)
	HomeReadingFormat.DOUJINS -> tertiary
}

private val ReaderAchievementId.descRes: Int
	@StringRes get() = when (this) {
		ReaderAchievementId.FIRST_CHAPTER -> R.string.reader_journey_achievement_first_chapter_desc
		ReaderAchievementId.CHAPTERS_100 -> R.string.reader_journey_achievement_chapters_100_desc
		ReaderAchievementId.CHAPTERS_1000 -> R.string.reader_journey_achievement_chapters_1000_desc
		ReaderAchievementId.FIRST_NOVEL -> R.string.reader_journey_achievement_first_novel_desc
		ReaderAchievementId.TITLES_10 -> R.string.reader_journey_achievement_titles_10_desc
		ReaderAchievementId.TITLES_50 -> R.string.reader_journey_achievement_titles_50_desc
		ReaderAchievementId.STREAK_7 -> R.string.reader_journey_achievement_streak_7_desc
		ReaderAchievementId.STREAK_30 -> R.string.reader_journey_achievement_streak_30_desc
		ReaderAchievementId.STREAK_100 -> R.string.reader_journey_achievement_streak_100_desc
	}

private val ReaderAchievementId.xpReward: Int
	get() = when (rarity) {
		ReaderAchievementRarity.COMMON -> 50
		ReaderAchievementRarity.UNCOMMON -> 100
		ReaderAchievementRarity.RARE -> 250
		ReaderAchievementRarity.EPIC -> 500
		ReaderAchievementRarity.LEGENDARY -> 1_000
	}

@DrawableRes
private fun ReaderAchievementId.iconRes(): Int = when (metric) {
	ReaderAchievementMetric.CHAPTERS -> R.drawable.ic_book_page
	ReaderAchievementMetric.NOVEL_CHAPTERS -> R.drawable.ic_novel_book
	ReaderAchievementMetric.TITLES -> R.drawable.ic_star_rate
	ReaderAchievementMetric.LONGEST_STREAK -> R.drawable.ic_local_fire
}

@StringRes
private fun ReaderAchievementMetric.unitLabelRes(): Int = when (this) {
	ReaderAchievementMetric.CHAPTERS -> R.string.home_hub_unit_chapters
	ReaderAchievementMetric.NOVEL_CHAPTERS -> R.string.home_hub_unit_novel_chapters
	ReaderAchievementMetric.TITLES -> R.string.home_hub_unit_titles
	ReaderAchievementMetric.LONGEST_STREAK -> R.string.home_hub_unit_days
}

@Composable
private fun localizedDayLabel(dayOfWeekIndex: Int, fallback: String): String = when (dayOfWeekIndex) {
	0 -> stringResource(R.string.home_hub_day_mon)
	1 -> stringResource(R.string.home_hub_day_tue)
	2 -> stringResource(R.string.home_hub_day_wed)
	3 -> stringResource(R.string.home_hub_day_thu)
	4 -> stringResource(R.string.home_hub_day_fri)
	5 -> stringResource(R.string.home_hub_day_sat)
	6 -> stringResource(R.string.home_hub_day_sun)
	else -> fallback
}

private fun formatHour12Label(hour24: Int): String = when {
	hour24 == 0 -> "12 AM"
	hour24 < 12 -> "$hour24 AM"
	hour24 == 12 -> "12 PM"
	else -> "${hour24 - 12} PM"
}

@Composable
private fun localizedRhythmSummary(activity: HomeHourlyActivity): String {
	val peak = activity.peakHour ?: return stringResource(R.string.home_hub_rhythm_empty)
	val hourLabel = formatHour12Label(peak)
	return when (peak) {
		in 5..11 -> stringResource(R.string.home_hub_rhythm_morning, hourLabel)
		in 12..16 -> stringResource(R.string.home_hub_rhythm_afternoon, hourLabel)
		in 17..21 -> stringResource(R.string.home_hub_rhythm_evening, hourLabel)
		else -> stringResource(R.string.home_hub_rhythm_night, hourLabel)
	}
}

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

// =================================================================================================
// 1. GENERAL SUB-TAB
// =================================================================================================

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

	Column(
		modifier = modifier
			.fillMaxSize()
			.verticalScroll(rememberScrollState())
			.padding(horizontal = 16.dp, vertical = 10.dp)
			.padding(bottom = bottomInset + FLOATING_NAV_BOTTOM_CLEARANCE),
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		// 1) Statistics & Journey Card
		StatisticsJourneyCard(
			snapshot = snapshot,
			stats = stats,
			onClick = onOpenStatistics,
		)

		// 2) Favorites Showcase Preview Card
		FavoritesShowcasePreviewCard(
			rows = snapshot.showcaseRows,
			imageLoader = imageLoader,
			onOpenShowcase = onOpenShowcase,
		)

		// 3) Upcoming Releases Section
		UpcomingReleasesCard(
			releases = snapshot.upcomingReleases,
			imageLoader = imageLoader,
			onOpenCalendar = onOpenCalendar,
			onMangaClick = onMangaClick,
		)

		// 4) Annual Goal & Achievements Section
		AnnualGoalAndAchievementsCard(
			completedCount = snapshot.annualCompletedCount,
			goalTarget = profile.annualGoal,
			achievements = stats.achievements,
			onEditGoal = { showGoalDialog = true },
			onOpenAchievements = onOpenAchievements,
		)

		// 5) Your Reading DNA Card
		ReadingDnaCard(
			topGenres = snapshot.dnaTopGenres,
			formats = snapshot.dnaFormats,
		)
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
	val totalChapters = maxOf(stats.journeyCompletedChapters, stats.chapters.toLong())
	val totalTime = formatDurationCompact(stats.totalDuration)
	val completedTitles = maxOf(stats.journeyTitleCount.toInt(), snapshot.annualCompletedCount)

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
				value = formatCount(totalChapters),
				label = stringResource(R.string.home_hub_chapters_read),
				modifier = Modifier.weight(1f),
			)
			CompactStatBox(
				value = totalTime,
				label = stringResource(R.string.home_hub_reading_time),
				modifier = Modifier.weight(1f),
			)
			CompactStatBox(
				value = formatCount(completedTitles),
				label = stringResource(R.string.home_hub_completed),
				modifier = Modifier.weight(1f),
			)
		}

		// Last 7 Days Bar Chart (Mon–Sun)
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
				val weekDuration = remember(snapshot.last7Days) {
					snapshot.last7Days.sumOf { it.durationMs }
				}
				Text(
					text = formatDurationCompact(weekDuration),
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
private fun WeeklyBarChart(
	bars: List<HomeWeeklyBar>,
	highlightPeak: Boolean,
	chartHeight: Dp,
) {
	val cs = MaterialTheme.colorScheme
	val maxVal = remember(bars) { bars.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L }
	val hasData = remember(bars) { bars.any { it.durationMs > 0L } }

	Row(
		modifier = Modifier
			.fillMaxWidth()
			.height(chartHeight + 24.dp),
		horizontalArrangement = Arrangement.SpaceBetween,
		verticalAlignment = Alignment.Bottom,
	) {
		bars.forEach { bar ->
			val fraction = if (hasData && bar.durationMs > 0L) {
				(bar.durationMs.toFloat() / maxVal.toFloat()).coerceIn(0.10f, 1f)
			} else {
				0.06f
			}
			val barColor = when {
				highlightPeak && bar.isPeak && hasData -> cs.primary
				!highlightPeak && bar.isToday && hasData -> cs.primary
				bar.durationMs > 0L -> cs.primary.copy(alpha = 0.55f)
				else -> cs.onSurface.copy(alpha = 0.14f)
			}
			Column(
				modifier = Modifier.weight(1f),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.Bottom,
			) {
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.height(chartHeight),
					contentAlignment = Alignment.BottomCenter,
				) {
					Box(
						modifier = Modifier
							.width(18.dp)
							.fillMaxHeight(fraction)
							.clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
							.background(barColor),
					)
				}
				Spacer(modifier = Modifier.height(6.dp))
				Text(
					text = localizedDayLabel(bar.dayOfWeekIndex, bar.dayLabel),
					style = MaterialTheme.typography.labelSmall,
					fontWeight = if ((highlightPeak && bar.isPeak && hasData) || bar.isToday) FontWeight.Bold else FontWeight.Medium,
					color = if ((highlightPeak && bar.isPeak && hasData) || bar.isToday) {
						cs.onSurface
					} else {
						cs.onSurfaceVariant
					},
					maxLines = 1,
				)
			}
		}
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
				val avatarSize = 30.dp
				val avatarSizePx = with(LocalDensity.current) { avatarSize.roundToPx() }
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
			val density = LocalDensity.current
			val coverWidthPx = with(density) { 44.dp.roundToPx() }
			val coverHeightPx = with(density) { 60.dp.roundToPx() }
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
	val fraction = (completedCount.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
	val percent = (fraction * 100f).roundToInt()
	val remaining = (safeTarget - completedCount).coerceAtLeast(0)

	val unlockedSorted = remember(achievements) {
		achievements.filter { it.isUnlocked }.sortedByDescending { it.unlockedAt ?: 0L }
	}
	val recentThree = unlockedSorted.take(3)
	val extraUnlocked = (unlockedSorted.size - recentThree.size).coerceAtLeast(0)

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
		if (topGenres.isEmpty()) {
			Text(
				text = stringResource(R.string.home_hub_reading_dna_empty),
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurfaceVariant,
			)
		} else {
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.horizontalScroll(rememberScrollState()),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				topGenres.take(3).forEach { genre ->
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
		val totalPct = remember(formats) { formats.sumOf { it.percentage } }
		val positiveFormats = remember(formats) { formats.filter { it.percentage > 0 } }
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

// =================================================================================================
// 2. STATISTICS SUB-TAB (JOURNEY 2.0)
// =================================================================================================

@Composable
fun HomeStatisticsTab(
	snapshot: HomeSummarySnapshot,
	selectedTimeframe: HomeSummaryTimeframe,
	onTimeframeSelect: (HomeSummaryTimeframe) -> Unit,
	bottomInset: Dp,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Column(
		modifier = modifier
			.fillMaxSize()
			.verticalScroll(rememberScrollState())
			.padding(vertical = 10.dp)
			.padding(bottom = bottomInset + FLOATING_NAV_BOTTOM_CLEARANCE),
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		// Timeframe filter chips
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.horizontalScroll(rememberScrollState())
				.padding(horizontal = 16.dp),
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			HomeSummaryTimeframe.entries.forEach { tf ->
				val selected = tf == selectedTimeframe
				FilterChip(
					selected = selected,
					onClick = { onTimeframeSelect(tf) },
					label = {
						Text(
							text = stringResource(tf.labelRes),
							color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
							fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
							maxLines = 1,
						)
					},
					colors = FilterChipDefaults.filterChipColors(
						containerColor = cs.surfaceContainerHigh,
						selectedContainerColor = cs.primaryContainer,
						labelColor = cs.onSurfaceVariant,
						selectedLabelColor = cs.onPrimaryContainer,
					),
					border = FilterChipDefaults.filterChipBorder(
						enabled = true,
						selected = selected,
						borderColor = cs.onSurface.copy(alpha = 0.10f),
						selectedBorderColor = Color.Transparent,
					),
				)
			}
		}

		// 2x2 Summary Stat Grid
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(10.dp),
			) {
				val deltaText = snapshot.chaptersDelta?.let { delta ->
					when {
						delta > 0 -> stringResource(R.string.home_hub_delta_plus, delta)
						delta < 0 -> stringResource(R.string.home_hub_delta_minus, delta)
						else -> stringResource(R.string.home_hub_delta_same)
					}
				} ?: stringResource(R.string.home_hub_delta_all_time)
				StatGridTile(
					title = stringResource(R.string.home_hub_total_chapters_stat),
					value = formatCount(snapshot.totalChapters),
					subtitle = deltaText,
					icon = R.drawable.ic_book_page,
					modifier = Modifier.weight(1f),
				)
				StatGridTile(
					title = stringResource(R.string.home_hub_reading_time),
					value = formatDurationCompact(snapshot.totalDurationMs),
					subtitle = stringResource(R.string.home_hub_daily_avg, formatDurationCompact(snapshot.dailyAvgDurationMs)),
					icon = R.drawable.ic_timer,
					modifier = Modifier.weight(1f),
				)
			}
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(10.dp),
			) {
				StatGridTile(
					title = stringResource(R.string.home_hub_completed_works),
					value = formatCount(snapshot.completedWorksTotal),
					subtitle = stringResource(R.string.home_hub_completed_breakdown, snapshot.completedMangaCount, snapshot.completedNovelCount),
					icon = R.drawable.ic_check,
					modifier = Modifier.weight(1f),
				)
				StatGridTile(
					title = stringResource(R.string.home_hub_current_streak),
					value = stringResource(R.string.home_hub_streak_days, snapshot.currentStreak),
					subtitle = stringResource(R.string.home_hub_max_streak, snapshot.longestStreak),
					icon = R.drawable.ic_local_fire,
					modifier = Modifier.weight(1f),
				)
			}
		}

		// Reading Distribution Card (Donut chart + breakdown + top genres)
		ReadingDistributionCard(
			formats = snapshot.formatDistribution,
			topGenres = snapshot.topGenres,
			modifier = Modifier.padding(horizontal = 16.dp),
		)

		// Weekly & Hourly Activity Card
		WeeklyAndHourlyActivityCard(
			weeklyActivity = snapshot.weeklyActivity,
			hourlyActivity = snapshot.hourlyActivity,
			modifier = Modifier.padding(horizontal = 16.dp),
		)
	}
}

@Composable
private fun StatGridTile(
	title: String,
	value: String,
	subtitle: String,
	@DrawableRes icon: Int,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Column(
		modifier = modifier
			.summaryCardSurface(shape = RoundedCornerShape(18.dp))
			.padding(14.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			Icon(
				painter = painterResource(icon),
				contentDescription = null,
				tint = cs.onSurfaceVariant,
				modifier = Modifier.size(16.dp),
			)
			Text(
				text = title,
				style = MaterialTheme.typography.labelMedium,
				color = cs.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		Text(
			text = value,
			style = MaterialTheme.typography.headlineSmall,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
		Text(
			text = subtitle,
			style = MaterialTheme.typography.labelSmall,
			color = cs.onSurfaceVariant,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}

@Composable
private fun ReadingDistributionCard(
	formats: List<HomeFormatBucket>,
	topGenres: List<HomeGenreBucket>,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val totalDuration = remember(formats) { formats.sumOf { it.durationMs } }
	val totalPct = remember(formats) { formats.sumOf { it.percentage } }
	val trackColor = cs.onSurface.copy(alpha = 0.12f)
	val segmentColors = remember(formats, cs.primary, cs.tertiary) {
		formats.map { formatColor(it.format, cs.primary, cs.tertiary) }
	}

	Column(
		modifier = modifier
			.fillMaxWidth()
			.summaryCardSurface()
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		Text(
			text = stringResource(R.string.home_hub_reading_distribution),
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
		)

		Row(
			modifier = Modifier.fillMaxWidth(),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(18.dp),
		) {
			// Donut / Ring chart
			Box(
				modifier = Modifier.size(116.dp),
				contentAlignment = Alignment.Center,
			) {
				Canvas(modifier = Modifier.fillMaxSize()) {
					val strokeWidth = 14.dp.toPx()
					val diameter = size.minDimension - strokeWidth
					val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
					val arcSize = Size(diameter, diameter)
					drawArc(
						color = trackColor,
						startAngle = 0f,
						sweepAngle = 360f,
						useCenter = false,
						topLeft = topLeft,
						size = arcSize,
						style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
					)
					if (totalPct > 0) {
						var startAngle = -90f
						formats.forEachIndexed { idx, bucket ->
							if (bucket.percentage > 0) {
								val sweep = (bucket.percentage.toFloat() / totalPct.toFloat()) * 360f
								drawArc(
									color = segmentColors[idx],
									startAngle = startAngle,
									sweepAngle = sweep.coerceAtLeast(3f),
									useCenter = false,
									topLeft = topLeft,
									size = arcSize,
									style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
								)
								startAngle += sweep
							}
						}
					}
				}
				Column(horizontalAlignment = Alignment.CenterHorizontally) {
					Text(
						text = formatHoursDecimal(totalDuration),
						style = MaterialTheme.typography.titleMedium,
						fontWeight = FontWeight.Bold,
						color = cs.onSurface,
					)
					Text(
						text = stringResource(R.string.home_hub_total),
						style = MaterialTheme.typography.labelSmall,
						color = cs.onSurfaceVariant,
					)
				}
			}

			// Format breakdown
			Column(
				modifier = Modifier.weight(1f),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				formats.forEachIndexed { idx, bucket ->
					Row(
						modifier = Modifier.fillMaxWidth(),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.SpaceBetween,
					) {
						Row(
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							Box(
								modifier = Modifier
									.size(10.dp)
									.clip(CircleShape)
									.background(segmentColors[idx]),
							)
							Text(
								text = stringResource(bucket.format.labelRes),
								style = MaterialTheme.typography.bodyMedium,
								fontWeight = FontWeight.Medium,
								color = cs.onSurface,
							)
						}
						Text(
							text = "${bucket.percentage}% · ${formatHoursDecimal(bucket.durationMs)}",
							style = MaterialTheme.typography.labelMedium,
							color = cs.onSurfaceVariant,
						)
					}
				}
			}
		}

		HorizontalDivider(color = cs.onSurface.copy(alpha = 0.08f))

		// Top genres list with chapter counts and %
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			Text(
				text = stringResource(R.string.home_hub_top_genres),
				style = MaterialTheme.typography.labelLarge,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
			)
			if (topGenres.isEmpty()) {
				Text(
					text = stringResource(R.string.home_hub_no_genre_data),
					style = MaterialTheme.typography.bodySmall,
					color = cs.onSurfaceVariant,
				)
			} else {
				topGenres.forEach { genre ->
					Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
						Row(
							modifier = Modifier.fillMaxWidth(),
							horizontalArrangement = Arrangement.SpaceBetween,
						) {
							Text(
								text = genre.label,
								style = MaterialTheme.typography.bodySmall,
								fontWeight = FontWeight.SemiBold,
								color = cs.onSurface,
							)
							Text(
								text = stringResource(R.string.home_hub_genre_chapters, formatCount(genre.chapters), genre.percentage),
								style = MaterialTheme.typography.labelSmall,
								color = cs.onSurfaceVariant,
							)
						}
						LinearProgressIndicator(
							progress = { (genre.percentage / 100f).coerceIn(0f, 1f) },
							modifier = Modifier
								.fillMaxWidth()
								.height(5.dp)
								.clip(RoundedCornerShape(50)),
							color = cs.primary,
							trackColor = cs.onSurface.copy(alpha = 0.12f),
							strokeCap = StrokeCap.Round,
						)
					}
				}
			}
		}
	}
}

@Composable
private fun WeeklyAndHourlyActivityCard(
	weeklyActivity: List<HomeWeeklyBar>,
	hourlyActivity: HomeHourlyActivity,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val peakDay = remember(weeklyActivity) { weeklyActivity.firstOrNull { it.isPeak && it.durationMs > 0L } }

	Column(
		modifier = modifier
			.fillMaxWidth()
			.summaryCardSurface()
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(14.dp),
	) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(
				text = stringResource(R.string.home_hub_weekly_hourly_activity),
				style = MaterialTheme.typography.titleMedium,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)
			if (peakDay != null) {
				Box(
					modifier = Modifier
						.clip(RoundedCornerShape(50))
						.background(cs.primaryContainer)
						.padding(horizontal = 10.dp, vertical = 4.dp),
				) {
					Text(
						text = stringResource(R.string.home_hub_peak_day, localizedDayLabel(peakDay.dayOfWeekIndex, peakDay.dayLabel)),
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.SemiBold,
						color = cs.onPrimaryContainer,
					)
				}
			}
		}

		WeeklyBarChart(
			bars = weeklyActivity,
			highlightPeak = true,
			chartHeight = 96.dp,
		)

		// Reading Rhythm summary + 24h mini bar chart
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.summaryInsetSurface()
				.padding(12.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp),
		) {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Icon(
					painter = painterResource(R.drawable.ic_timer),
					contentDescription = null,
					tint = cs.onSurface,
					modifier = Modifier.size(16.dp),
				)
				Text(
					text = localizedRhythmSummary(hourlyActivity),
					style = MaterialTheme.typography.labelLarge,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurface,
				)
			}

			val maxHour = remember(hourlyActivity) { hourlyActivity.hourDurationsMs.maxOrNull()?.coerceAtLeast(1L) ?: 1L }
			val hasHourly = remember(hourlyActivity) { hourlyActivity.hourDurationsMs.any { it > 0L } }
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.height(34.dp),
				horizontalArrangement = Arrangement.spacedBy(2.dp),
				verticalAlignment = Alignment.Bottom,
			) {
				hourlyActivity.hourDurationsMs.forEachIndexed { hour, value ->
					val fraction = if (hasHourly && value > 0L) {
						(value.toFloat() / maxHour.toFloat()).coerceIn(0.14f, 1f)
					} else {
						0.08f
					}
					val color = when {
						hasHourly && hour == hourlyActivity.peakHour -> cs.primary
						value > 0L -> cs.primary.copy(alpha = 0.50f)
						else -> cs.onSurface.copy(alpha = 0.12f)
					}
					Box(
						modifier = Modifier
							.weight(1f)
							.fillMaxHeight(fraction)
							.clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
							.background(color),
					)
				}
			}

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Text("12 AM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
				Text("6 AM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
				Text("12 PM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
				Text("6 PM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
				Text("11 PM", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
			}
		}
	}
}

// =================================================================================================
// 3. ACHIEVEMENTS SUB-TAB (ACHIEVEMENTS 2.0)
// =================================================================================================

@Composable
fun HomeAchievementsTab(
	stats: ReadingStats,
	bottomInset: Dp,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	var filter by rememberSaveable { mutableStateOf(HomeAchievementFilter.ALL) }

	val allAchievements = stats.achievements
	val unlockedCount = remember(allAchievements) { allAchievements.count { it.isUnlocked } }
	val totalCount = allAchievements.size.coerceAtLeast(1)
	val overallFraction = unlockedCount.toFloat() / totalCount.toFloat()

	val journeyProgress = remember(stats.lifetimeXp) { ReaderJourneyRules.progress(stats.lifetimeXp) }
	val levelPercent = (journeyProgress.levelFraction * 100f).roundToInt()

	val filtered = remember(allAchievements, filter) {
		when (filter) {
			HomeAchievementFilter.ALL -> allAchievements
			HomeAchievementFilter.UNLOCKED -> allAchievements.filter { it.isUnlocked }
			HomeAchievementFilter.LOCKED -> allAchievements.filter { !it.isUnlocked }
		}
	}

	Column(
		modifier = modifier
			.fillMaxSize()
			.verticalScroll(rememberScrollState())
			.padding(horizontal = 16.dp, vertical = 10.dp)
			.padding(bottom = bottomInset + FLOATING_NAV_BOTTOM_CLEARANCE),
		verticalArrangement = Arrangement.spacedBy(14.dp),
	) {
		// Summary header card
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
					horizontalArrangement = Arrangement.spacedBy(10.dp),
				) {
					Box(
						modifier = Modifier
							.size(40.dp)
							.clip(CircleShape)
							.background(cs.primaryContainer),
						contentAlignment = Alignment.Center,
					) {
						Icon(
							painter = painterResource(R.drawable.ic_trophy),
							contentDescription = null,
							tint = cs.onPrimaryContainer,
							modifier = Modifier.size(22.dp),
						)
					}
					Column {
						Text(
							text = stringResource(R.string.home_hub_achievements_unlocked_count, unlockedCount, allAchievements.size),
							style = MaterialTheme.typography.titleMedium,
							fontWeight = FontWeight.Bold,
							color = cs.onSurface,
						)
						Text(
							text = stringResource(R.string.home_hub_level_xp_summary, journeyProgress.level, levelPercent, formatCount(stats.lifetimeXp)),
							style = MaterialTheme.typography.labelMedium,
							color = cs.onSurfaceVariant,
						)
					}
				}
			}

			LinearProgressIndicator(
				progress = { overallFraction },
				modifier = Modifier
					.fillMaxWidth()
					.height(8.dp)
					.clip(RoundedCornerShape(50)),
				color = cs.primary,
				trackColor = cs.onSurface.copy(alpha = 0.14f),
				strokeCap = StrokeCap.Round,
			)
		}

		// Filter chips: All, Unlocked, Locked
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			HomeAchievementFilter.entries.forEach { option ->
				val selected = option == filter
				FilterChip(
					selected = selected,
					onClick = { filter = option },
					label = {
						val count = when (option) {
							HomeAchievementFilter.ALL -> allAchievements.size
							HomeAchievementFilter.UNLOCKED -> unlockedCount
							HomeAchievementFilter.LOCKED -> (allAchievements.size - unlockedCount).coerceAtLeast(0)
						}
						Text(
							text = "${stringResource(option.labelRes)} ($count)",
							color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
							fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
							maxLines = 1,
						)
					},
					colors = FilterChipDefaults.filterChipColors(
						containerColor = cs.surfaceContainerHigh,
						selectedContainerColor = cs.primaryContainer,
						labelColor = cs.onSurfaceVariant,
						selectedLabelColor = cs.onPrimaryContainer,
					),
					border = FilterChipDefaults.filterChipBorder(
						enabled = true,
						selected = selected,
						borderColor = cs.onSurface.copy(alpha = 0.10f),
						selectedBorderColor = Color.Transparent,
					),
				)
			}
		}

		// Grouped Achievement Cards
		if (filtered.isEmpty()) {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.summaryCardSurface()
					.padding(24.dp),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				Text(
					text = if (filter == HomeAchievementFilter.UNLOCKED) {
						stringResource(R.string.home_hub_no_unlocked_achievements)
					} else {
						stringResource(R.string.home_hub_all_achievements_unlocked)
					},
					style = MaterialTheme.typography.titleSmall,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
				)
				Text(
					text = if (filter == HomeAchievementFilter.UNLOCKED) {
						stringResource(R.string.home_hub_no_unlocked_summary)
					} else {
						stringResource(R.string.home_hub_all_unlocked_summary)
					},
					style = MaterialTheme.typography.bodySmall,
					color = cs.onSurfaceVariant,
					textAlign = TextAlign.Center,
				)
			}
		} else {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.summaryCardSurface()
					.padding(vertical = 6.dp),
			) {
				filtered.forEachIndexed { index, achievement ->
					if (index > 0) {
						HorizontalDivider(
							modifier = Modifier.padding(horizontal = 16.dp),
							color = cs.onSurface.copy(alpha = 0.08f),
						)
					}
					AchievementItemRow(achievement = achievement)
				}
			}
		}
	}
}

@Composable
private fun AchievementItemRow(
	achievement: ReaderAchievementProgress,
) {
	val cs = MaterialTheme.colorScheme
	val percent = (achievement.fraction * 100f).roundToInt()
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp, vertical = 12.dp),
		verticalAlignment = Alignment.Top,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// Icon Badge
		Box(
			modifier = Modifier
				.size(44.dp)
				.clip(RoundedCornerShape(14.dp))
				.background(
					if (achievement.isUnlocked) cs.primaryContainer else cs.surfaceContainerHigh,
				),
			contentAlignment = Alignment.Center,
		) {
			Icon(
				painter = painterResource(
					if (achievement.isUnlocked) achievement.id.iconRes() else R.drawable.ic_lock,
				),
				contentDescription = null,
				tint = if (achievement.isUnlocked) cs.onPrimaryContainer else cs.onSurfaceVariant,
				modifier = Modifier.size(20.dp),
			)
		}

		Column(
			modifier = Modifier.weight(1f),
			verticalArrangement = Arrangement.spacedBy(5.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(
					text = stringResource(achievement.id.achievementTitleRes),
					style = MaterialTheme.typography.bodyMedium,
					fontWeight = FontWeight.Bold,
					color = if (achievement.isUnlocked) cs.onSurface else cs.onSurface.copy(alpha = 0.88f),
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.weight(1f),
				)
				Spacer(modifier = Modifier.width(8.dp))
				// XP Reward Pill
				Box(
					modifier = Modifier
						.clip(RoundedCornerShape(50))
						.background(
							if (achievement.isUnlocked) cs.primaryContainer else cs.surfaceContainerHigh,
						)
						.padding(horizontal = 8.dp, vertical = 3.dp),
				) {
					Text(
						text = "+${achievement.id.xpReward} XP",
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.SemiBold,
						color = if (achievement.isUnlocked) cs.onPrimaryContainer else cs.onSurfaceVariant,
					)
				}
			}

			Text(
				text = stringResource(achievement.id.descRes),
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurfaceVariant,
			)

			if (achievement.isUnlocked) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(5.dp),
				) {
					Icon(
						painter = painterResource(R.drawable.ic_check),
						contentDescription = null,
						tint = cs.primary,
						modifier = Modifier.size(14.dp),
					)
					Text(
						text = stringResource(R.string.home_hub_filter_unlocked),
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.SemiBold,
						color = cs.primary,
					)
				}
			} else {
				Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
					LinearProgressIndicator(
						progress = { achievement.fraction },
						modifier = Modifier
							.fillMaxWidth()
							.height(5.dp)
							.clip(RoundedCornerShape(50)),
						color = cs.primary,
						trackColor = cs.onSurface.copy(alpha = 0.12f),
						strokeCap = StrokeCap.Round,
					)
					Text(
						text = "${formatCount(achievement.progress)} / ${formatCount(achievement.target)} ${stringResource(achievement.id.metric.unitLabelRes())} ($percent%)",
						style = MaterialTheme.typography.labelSmall,
						color = cs.onSurfaceVariant,
					)
				}
			}
		}
	}
}
