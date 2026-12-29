package org.koitharu.kotatsu.discovery.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementId
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementMetric
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementRarity
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

internal val FLOATING_NAV_BOTTOM_CLEARANCE = 108.dp

internal fun formatDurationCompact(durationMs: Long): String {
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

internal fun formatHoursDecimal(durationMs: Long): String {
	if (durationMs <= 0L) return "0.0h"
	val hours = durationMs.toDouble() / TimeUnit.HOURS.toMillis(1)
	return if (hours < 1.0) {
		"${TimeUnit.MILLISECONDS.toMinutes(durationMs).coerceAtLeast(1)}m"
	} else {
		String.format(Locale.US, "%.1fh", hours)
	}
}

internal fun formatCount(value: Long): String = NumberFormat.getIntegerInstance(Locale.US).format(value)
internal fun formatCount(value: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(value)

@Composable
internal fun Modifier.summaryCardSurface(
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
internal fun Modifier.summaryInsetSurface(
	shape: Shape = RoundedCornerShape(16.dp),
): Modifier {
	val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
	return clip(shape).background(containerColor, shape)
}

internal fun formatColor(format: HomeReadingFormat, primary: Color, tertiary: Color): Color = when (format) {
	HomeReadingFormat.MANGA -> primary
	HomeReadingFormat.NOVELS -> Color(0xFF4DD0E1)
	HomeReadingFormat.DOUJINS -> tertiary
}

internal val ReaderAchievementId.descRes: Int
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

internal val ReaderAchievementId.xpReward: Int
	get() = when (rarity) {
		ReaderAchievementRarity.COMMON -> 50
		ReaderAchievementRarity.UNCOMMON -> 100
		ReaderAchievementRarity.RARE -> 250
		ReaderAchievementRarity.EPIC -> 500
		ReaderAchievementRarity.LEGENDARY -> 1_000
	}

@DrawableRes
internal fun ReaderAchievementId.iconRes(): Int = when (metric) {
	ReaderAchievementMetric.CHAPTERS -> R.drawable.ic_book_page
	ReaderAchievementMetric.NOVEL_CHAPTERS -> R.drawable.ic_novel_book
	ReaderAchievementMetric.TITLES -> R.drawable.ic_star_rate
	ReaderAchievementMetric.LONGEST_STREAK -> R.drawable.ic_local_fire
}

@StringRes
internal fun ReaderAchievementMetric.unitLabelRes(): Int = when (this) {
	ReaderAchievementMetric.CHAPTERS -> R.string.home_hub_unit_chapters
	ReaderAchievementMetric.NOVEL_CHAPTERS -> R.string.home_hub_unit_novel_chapters
	ReaderAchievementMetric.TITLES -> R.string.home_hub_unit_titles
	ReaderAchievementMetric.LONGEST_STREAK -> R.string.home_hub_unit_days
}

@Composable
internal fun localizedDayLabel(dayOfWeekIndex: Int, fallback: String): String = when (dayOfWeekIndex) {
	0 -> stringResource(R.string.home_hub_day_mon)
	1 -> stringResource(R.string.home_hub_day_tue)
	2 -> stringResource(R.string.home_hub_day_wed)
	3 -> stringResource(R.string.home_hub_day_thu)
	4 -> stringResource(R.string.home_hub_day_fri)
	5 -> stringResource(R.string.home_hub_day_sat)
	6 -> stringResource(R.string.home_hub_day_sun)
	else -> fallback
}

@Composable
internal fun WeeklyBarChart(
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
			val isEmphasized = (highlightPeak && bar.isPeak && hasData) || bar.isToday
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
					fontWeight = if (isEmphasized) FontWeight.Bold else FontWeight.Medium,
					color = if (isEmphasized) cs.onSurface else cs.onSurfaceVariant,
					maxLines = 1,
				)
			}
		}
	}
}
