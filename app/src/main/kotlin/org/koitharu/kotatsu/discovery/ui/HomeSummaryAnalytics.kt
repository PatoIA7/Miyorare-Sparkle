package org.koitharu.kotatsu.discovery.ui

import androidx.annotation.StringRes
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.details.domain.ChapterReleasePredictionItem
import org.koitharu.kotatsu.parsers.model.Manga

enum class HomeSummaryTimeframe(@StringRes val labelRes: Int) {
	THIS_MONTH(R.string.home_hub_timeframe_month),
	LAST_3_MONTHS(R.string.home_hub_timeframe_3_months),
	CURRENT_YEAR(R.string.home_hub_timeframe_year),
	ALL_TIME(R.string.home_hub_timeframe_all),
}

enum class HomeAchievementFilter(@StringRes val labelRes: Int) {
	ALL(R.string.home_hub_all),
	UNLOCKED(R.string.home_hub_filter_unlocked),
	LOCKED(R.string.home_hub_filter_locked),
}

enum class HomeReadingFormat(@StringRes val labelRes: Int) {
	MANGA(R.string.home_hub_format_manga),
	NOVELS(R.string.home_hub_format_novels),
	DOUJINS(R.string.home_hub_format_doujins),
}

data class HomeWeeklyBar(
	val dayLabel: String,
	val dayOfWeekIndex: Int, // 0 = Mon .. 6 = Sun
	val durationMs: Long,
	val chapters: Int,
	val isPeak: Boolean = false,
	val isToday: Boolean = false,
)

data class HomeHourlyActivity(
	val hourDurationsMs: List<Long> = List(24) { 0L },
	val peakHour: Int? = null,
	val rhythmSummary: String = "Start reading to discover your rhythm",
)

data class HomeFormatBucket(
	val format: HomeReadingFormat,
	val titleCount: Int,
	val chapters: Int,
	val durationMs: Long,
	val percentage: Int,
)

data class HomeGenreBucket(
	val label: String,
	val chapters: Int,
	val titleCount: Int,
	val percentage: Int,
)

data class HomeShowcaseRow(
	val label: String,
	val coverUrls: List<String>,
	val totalCount: Int,
) {
	val extraCount: Int
		get() = (totalCount - 4).coerceAtLeast(0)
}

data class HomeUpcomingRelease(
	val item: ChapterReleasePredictionItem,
	val estimatedChapterLabel: String,
	val sourceLabel: String,
	val relativeDayLabel: String,
) {
	val manga: Manga
		get() = item.manga
}

data class HomeSummarySnapshot(
	val timeframe: HomeSummaryTimeframe = HomeSummaryTimeframe.THIS_MONTH,
	// General: Last 7 days Mon-Sun
	val last7Days: List<HomeWeeklyBar> = emptyDefaultWeek(),
	// Timeframe-filtered Journey 2.0 metrics
	val totalChapters: Int = 0,
	val chaptersDelta: Int? = null,
	val totalDurationMs: Long = 0L,
	val dailyAvgDurationMs: Long = 0L,
	val completedWorksTotal: Int = 0,
	val completedMangaCount: Int = 0,
	val completedNovelCount: Int = 0,
	val currentStreak: Int = 0,
	val longestStreak: Int = 0,
	val formatDistribution: List<HomeFormatBucket> = emptyFormats(),
	val topGenres: List<HomeGenreBucket> = emptyList(),
	val weeklyActivity: List<HomeWeeklyBar> = emptyDefaultWeek(),
	val hourlyActivity: HomeHourlyActivity = HomeHourlyActivity(),
	// Overall Reading DNA
	val dnaTopGenres: List<HomeGenreBucket> = emptyList(),
	val dnaFormats: List<HomeFormatBucket> = emptyFormats(),
	// Annual Goal
	val annualCompletedCount: Int = 0,
	// Showcase preview rows
	val showcaseRows: List<HomeShowcaseRow> = emptyShowcaseRows(),
	// Upcoming predicted releases (up to 3)
	val upcomingReleases: List<HomeUpcomingRelease> = emptyList(),
) {
	companion object {
		val DAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

		fun emptyDefaultWeek(): List<HomeWeeklyBar> = DAY_LABELS.mapIndexed { index, label ->
			HomeWeeklyBar(
				dayLabel = label,
				dayOfWeekIndex = index,
				durationMs = 0L,
				chapters = 0,
			)
		}

		fun emptyFormats(): List<HomeFormatBucket> = HomeReadingFormat.entries.map {
			HomeFormatBucket(
				format = it,
				titleCount = 0,
				chapters = 0,
				durationMs = 0L,
				percentage = 0,
			)
		}

		fun emptyShowcaseRows(): List<HomeShowcaseRow> = listOf(
			HomeShowcaseRow("Manga", emptyList(), 0),
			HomeShowcaseRow("Novels", emptyList(), 0),
			HomeShowcaseRow("Doujins", emptyList(), 0),
			HomeShowcaseRow("Authors", emptyList(), 0),
		)
	}
}
