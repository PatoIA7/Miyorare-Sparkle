package org.koitharu.kotatsu.discovery.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.db.entity.MangaPrefsEntity
import org.koitharu.kotatsu.core.db.entity.MangaWithTags
import org.koitharu.kotatsu.core.db.entity.TagEntity
import org.koitharu.kotatsu.core.db.entity.toManga
import org.koitharu.kotatsu.core.model.isNovelContent
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.details.domain.ChapterReleasePredictionItem
import org.koitharu.kotatsu.details.domain.FavouriteReleasePredictionsUseCase
import org.koitharu.kotatsu.details.domain.NextChapterReleaseState
import org.koitharu.kotatsu.discovery.domain.extractShowcaseCreators
import org.koitharu.kotatsu.discovery.ui.HomeFormatBucket
import org.koitharu.kotatsu.discovery.ui.HomeGenreBucket
import org.koitharu.kotatsu.discovery.ui.HomeHourlyActivity
import org.koitharu.kotatsu.discovery.ui.HomeReadingFormat
import org.koitharu.kotatsu.discovery.ui.HomeShowcaseRow
import org.koitharu.kotatsu.discovery.ui.HomeSummarySnapshot
import org.koitharu.kotatsu.discovery.ui.HomeSummaryTimeframe
import org.koitharu.kotatsu.discovery.ui.HomeUpcomingRelease
import org.koitharu.kotatsu.discovery.ui.HomeWeeklyBar
import org.koitharu.kotatsu.favourites.data.FavouriteManga
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.favourites.data.toManga
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.stats.data.StatsEntity
import org.koitharu.kotatsu.stats.data.StatsTagClassifier
import org.koitharu.kotatsu.stats.domain.StatsMatureMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.TreeSet
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class HomeSummaryRepository @Inject constructor(
	private val db: MangaDatabase,
	private val settings: AppSettings,
	private val predictionsUseCase: FavouriteReleasePredictionsUseCase,
) {

	suspend fun loadSnapshot(
		timeframe: HomeSummaryTimeframe,
	): HomeSummarySnapshot = withContext(Dispatchers.IO) {
		val zone = ZoneId.systemDefault()
		val today = LocalDate.now(zone)
		val matureMode = StatsMatureMode.fromPreference(settings.statsMatureMode)

		// Load all privacy-filtered sessions from StatsDao
		val allSessions = db.getStatsDao().getSessions(0L, emptySet())
		val sessionIds = allSessions.mapTo(LinkedHashSet()) { it.mangaId }
		val prefsById = if (sessionIds.isEmpty()) {
			emptyMap()
		} else {
			db.getPreferencesDao().findByIds(sessionIds).associateBy { it.mangaId }
		}
		val metaById: Map<Long, TitleMeta> = if (sessionIds.isEmpty()) {
			emptyMap()
		} else {
			db.getMangaDao().findByIds(sessionIds).associate { stored ->
				val manga = stored.toManga()
				val detectedMature = stored.manga.isNsfw ||
					stored.manga.contentRating.equals("ADULT", ignoreCase = true) ||
					stored.tags.any(StatsTagClassifier::isMatureTag)
				val isMature = when (prefsById[stored.manga.id]?.contentRatingOverride?.uppercase(Locale.ROOT)) {
					"ADULT" -> true
					"SAFE" -> false
					else -> detectedMature
				}
				val format = classifyFormat(
					isNovel = manga.isNovelContent,
					source = manga.source,
					title = manga.title,
					tags = stored.tags,
					chapterCount = 0,
				)
				val isFinished = manga.state == MangaState.FINISHED
				stored.manga.id to TitleMeta(
					stored = stored,
					format = format,
					isMature = isMature,
					isFinished = isFinished,
				)
			}
		}

		val visibleSessions = allSessions.filter { session ->
			val meta = metaById[session.mangaId] ?: return@filter false
			matureMode != StatsMatureMode.EXCLUDE || !meta.isMature
		}

		// Timeframe window bounds
		val (windowStartMs, prevStartMs, prevEndMs) = timeframeBounds(timeframe, today, zone)
		val periodSessions = if (windowStartMs <= 0L) {
			visibleSessions
		} else {
			visibleSessions.filter { it.startedAt >= windowStartMs }
		}
		val prevSessions = if (prevStartMs != null && prevEndMs != null) {
			visibleSessions.filter { it.startedAt in prevStartMs until prevEndMs }
		} else {
			emptyList()
		}

		// Metrics for selected timeframe
		val totalChapters = periodSessions.sumOf { it.chapters }
		val chaptersDelta = if (prevStartMs != null) {
			totalChapters - prevSessions.sumOf { it.chapters }
		} else {
			null
		}
		val totalDurationMs = periodSessions.sumOf { it.duration }
		val windowDays = when (timeframe) {
			HomeSummaryTimeframe.THIS_MONTH -> today.dayOfMonth.coerceAtLeast(1)
			HomeSummaryTimeframe.LAST_3_MONTHS -> 90
			HomeSummaryTimeframe.CURRENT_YEAR -> today.dayOfYear.coerceAtLeast(1)
			HomeSummaryTimeframe.ALL_TIME -> {
				val firstDay = visibleSessions.minOfOrNull {
					Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate()
				}
				if (firstDay != null) {
					(ChronoUnit.DAYS.between(firstDay, today).toInt() + 1).coerceAtLeast(1)
				} else {
					1
				}
			}
		}
		val dailyAvgDurationMs = if (windowDays > 0) totalDurationMs / windowDays else 0L

		// Completed works in selected timeframe (unique titles read that are FINISHED or completed this period)
		val periodTitleIds = periodSessions.mapTo(LinkedHashSet()) { it.mangaId }
		val completedMangaCount = periodTitleIds.count { id ->
			val meta = metaById[id]
			meta != null && meta.format != HomeReadingFormat.NOVELS && meta.isFinished
		}
		val completedNovelCount = periodTitleIds.count { id ->
			val meta = metaById[id]
			meta != null && meta.format == HomeReadingFormat.NOVELS && meta.isFinished
		}
		val completedWorksTotal = completedMangaCount + completedNovelCount

		// Annual goal completed count (unique finished titles read in current calendar year)
		val yearStartMs = LocalDate.of(today.year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
		val annualCompletedCount = visibleSessions.asSequence()
			.filter { it.startedAt >= yearStartMs }
			.map { it.mangaId }
			.distinct()
			.count { metaById[it]?.isFinished == true }

		// Streaks (all-time)
		val (currentStreak, longestStreak) = calculateStreaks(visibleSessions, zone, today)

		// Last 7 days Mon–Sun bar chart for General tab
		val currentMonday = today.with(DayOfWeek.MONDAY)
		val currentWeekStartMs = currentMonday.atStartOfDay(zone).toInstant().toEpochMilli()
		val currentWeekEndMs = currentMonday.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
		val last7Sessions = visibleSessions.filter { it.startedAt in currentWeekStartMs until currentWeekEndMs }
		val last7Days = buildWeeklyBars(last7Sessions, zone, today)

		// Weekly & hourly activity for Statistics tab (filtered by timeframe)
		val weeklyActivity = buildWeeklyBars(periodSessions, zone, today)
		val hourlyActivity = buildHourlyActivity(periodSessions, zone)

		// Format distribution & Top Genres (timeframe)
		val formatDistribution = buildFormatDistribution(periodSessions, metaById, matureMode)
		val topGenres = buildGenreBuckets(periodSessions, metaById, matureMode, limit = 6)

		// Reading DNA (all-time)
		val dnaFormats = buildFormatDistribution(visibleSessions, metaById, matureMode)
		val dnaTopGenres = buildGenreBuckets(visibleSessions, metaById, matureMode, limit = 3)

		// Favorites Showcase preview rows
		val favourites = runCatching { db.getFavouritesDao().findAll() }.getOrDefault(emptyList())
		val showcaseRows = buildShowcaseRows(favourites, matureMode)

		// Upcoming predicted releases (up to 3)
		val upcomingReleases = buildUpcomingReleases(today)

		HomeSummarySnapshot(
			timeframe = timeframe,
			last7Days = last7Days,
			totalChapters = totalChapters,
			chaptersDelta = chaptersDelta,
			totalDurationMs = totalDurationMs,
			dailyAvgDurationMs = dailyAvgDurationMs,
			completedWorksTotal = completedWorksTotal,
			completedMangaCount = completedMangaCount,
			completedNovelCount = completedNovelCount,
			currentStreak = currentStreak,
			longestStreak = longestStreak,
			formatDistribution = formatDistribution,
			topGenres = topGenres,
			weeklyActivity = weeklyActivity,
			hourlyActivity = hourlyActivity,
			dnaTopGenres = dnaTopGenres,
			dnaFormats = dnaFormats,
			annualCompletedCount = annualCompletedCount,
			showcaseRows = showcaseRows,
			upcomingReleases = upcomingReleases,
		)
	}

	private fun classifyFormat(
		isNovel: Boolean,
		source: org.koitharu.kotatsu.parsers.model.MangaSource,
		title: String,
		tags: Collection<TagEntity>,
		chapterCount: Int,
	): HomeReadingFormat {
		if (isNovel) return HomeReadingFormat.NOVELS
		return if (DoujinClassifier.isDoujinOrOneShot(source, title, tags, chapterCount)) {
			HomeReadingFormat.DOUJINS
		} else {
			HomeReadingFormat.MANGA
		}
	}

	private fun timeframeBounds(
		timeframe: HomeSummaryTimeframe,
		today: LocalDate,
		zone: ZoneId,
	): Triple<Long, Long?, Long?> = when (timeframe) {
		HomeSummaryTimeframe.THIS_MONTH -> {
			val start = today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
			val prevStart = today.minusMonths(1).withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
			Triple(start, prevStart, start)
		}

		HomeSummaryTimeframe.LAST_3_MONTHS -> {
			val start = today.minusDays(89).atStartOfDay(zone).toInstant().toEpochMilli()
			val prevStart = today.minusDays(179).atStartOfDay(zone).toInstant().toEpochMilli()
			Triple(start, prevStart, start)
		}

		HomeSummaryTimeframe.CURRENT_YEAR -> {
			val start = LocalDate.of(today.year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
			val prevStart = LocalDate.of(today.year - 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
			Triple(start, prevStart, start)
		}

		HomeSummaryTimeframe.ALL_TIME -> Triple(0L, null, null)
	}

	private fun buildWeeklyBars(
		sessions: List<StatsEntity>,
		zone: ZoneId,
		today: LocalDate,
	): List<HomeWeeklyBar> {
		val durations = LongArray(7)
		val chapters = IntArray(7)
		for (session in sessions) {
			val dow = Instant.ofEpochMilli(session.startedAt).atZone(zone).dayOfWeek
			val idx = dow.value - 1 // MONDAY = 1 -> 0, SUNDAY = 7 -> 6
			durations[idx] += session.duration
			chapters[idx] += session.chapters
		}
		val maxDuration = durations.maxOrNull() ?: 0L
		val peakIdx = if (maxDuration > 0L) durations.indexOfFirst { it == maxDuration } else -1
		val todayIdx = today.dayOfWeek.value - 1
		return HomeSummarySnapshot.DAY_LABELS.mapIndexed { idx, label ->
			HomeWeeklyBar(
				dayLabel = label,
				dayOfWeekIndex = idx,
				durationMs = durations[idx],
				chapters = chapters[idx],
				isPeak = idx == peakIdx,
				isToday = idx == todayIdx,
			)
		}
	}

	private fun buildHourlyActivity(
		sessions: List<StatsEntity>,
		zone: ZoneId,
	): HomeHourlyActivity {
		if (sessions.isEmpty()) return HomeHourlyActivity()
		val buckets = LongArray(24)
		for (session in sessions) {
			val hour = Instant.ofEpochMilli(session.startedAt).atZone(zone).hour
			buckets[hour] += session.duration.coerceAtLeast(1L)
		}
		val max = buckets.maxOrNull() ?: 0L
		if (max <= 0L) return HomeHourlyActivity()
		val peakHour = buckets.indexOfFirst { it == max }
		val hourLabel = formatHour12(peakHour)
		val summary = when (peakHour) {
			in 5..11 -> "Morning Reader · Peaks around $hourLabel"
			in 12..16 -> "Afternoon Reader · Peaks around $hourLabel"
			in 17..21 -> "Evening Reader · Peaks around $hourLabel"
			else -> "Night Owl · Peaks around $hourLabel"
		}
		return HomeHourlyActivity(
			hourDurationsMs = buckets.toList(),
			peakHour = peakHour,
			rhythmSummary = summary,
		)
	}

	private fun formatHour12(hour24: Int): String = when {
		hour24 == 0 -> "12 AM"
		hour24 < 12 -> "$hour24 AM"
		hour24 == 12 -> "12 PM"
		else -> "${hour24 - 12} PM"
	}

	private fun buildFormatDistribution(
		sessions: List<StatsEntity>,
		metaById: Map<Long, TitleMeta>,
		matureMode: StatsMatureMode,
	): List<HomeFormatBucket> {
		val durations = mutableMapOf(
			HomeReadingFormat.MANGA to 0L,
			HomeReadingFormat.NOVELS to 0L,
			HomeReadingFormat.DOUJINS to 0L,
		)
		val chapters = mutableMapOf(
			HomeReadingFormat.MANGA to 0,
			HomeReadingFormat.NOVELS to 0,
			HomeReadingFormat.DOUJINS to 0,
		)
		val titles = mapOf(
			HomeReadingFormat.MANGA to HashSet<Long>(),
			HomeReadingFormat.NOVELS to HashSet(),
			HomeReadingFormat.DOUJINS to HashSet(),
		)
		for (session in sessions) {
			val meta = metaById[session.mangaId] ?: continue
			if (matureMode == StatsMatureMode.PRIVATE && meta.isMature) continue
			val fmt = meta.format
			durations[fmt] = (durations[fmt] ?: 0L) + session.duration
			chapters[fmt] = (chapters[fmt] ?: 0) + session.chapters
			titles[fmt]?.add(session.mangaId)
		}
		val totalDuration = durations.values.sum()
		val totalTitles = titles.values.sumOf { it.size }
		return HomeReadingFormat.entries.map { fmt ->
			val dur = durations[fmt] ?: 0L
			val titleCnt = titles[fmt]?.size ?: 0
			val pct = when {
				totalDuration > 0L -> ((dur.toDouble() / totalDuration) * 100.0).roundToInt()
				totalTitles > 0 -> ((titleCnt.toDouble() / totalTitles) * 100.0).roundToInt()
				else -> 0
			}
			HomeFormatBucket(
				format = fmt,
				titleCount = titleCnt,
				chapters = chapters[fmt] ?: 0,
				durationMs = dur,
				percentage = pct,
			)
		}
	}

	private fun buildGenreBuckets(
		sessions: List<StatsEntity>,
		metaById: Map<Long, TitleMeta>,
		matureMode: StatsMatureMode,
		limit: Int,
	): List<HomeGenreBucket> {
		val chaptersByGenre = HashMap<String, Int>()
		val titlesByGenre = HashMap<String, HashSet<Long>>()
		for (session in sessions) {
			val meta = metaById[session.mangaId] ?: continue
			if (matureMode == StatsMatureMode.PRIVATE && meta.isMature) continue
			val genres = meta.stored.tags.asSequence()
				.mapNotNull(StatsTagClassifier::genreLabel)
				.distinctBy { it.lowercase(Locale.ROOT) }
				.toList()
			val chapterWeight = session.chapters.coerceAtLeast(1)
			for (genre in genres) {
				chaptersByGenre[genre] = (chaptersByGenre[genre] ?: 0) + chapterWeight
				titlesByGenre.getOrPut(genre) { HashSet() }.add(session.mangaId)
			}
		}
		if (chaptersByGenre.isEmpty()) return emptyList()
		val totalWeight = chaptersByGenre.values.sum().coerceAtLeast(1)
		return chaptersByGenre.entries
			.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase(Locale.ROOT) })
			.take(limit)
			.map { (label, weight) ->
				HomeGenreBucket(
					label = label,
					chapters = weight,
					titleCount = titlesByGenre[label]?.size ?: 0,
					percentage = ((weight.toDouble() / totalWeight) * 100.0).roundToInt(),
				)
			}
	}

	private suspend fun buildShowcaseRows(
		favourites: List<FavouriteManga>,
		matureMode: StatsMatureMode,
	): List<HomeShowcaseRow> {
		val visible = favourites.filter { fav ->
			if (matureMode != StatsMatureMode.INCLUDE) {
				val isMature = fav.manga.isNsfw ||
					fav.manga.contentRating.equals("ADULT", ignoreCase = true) ||
					fav.tags.any(StatsTagClassifier::isMatureTag)
				!isMature
			} else {
				true
			}
		}.distinctBy { it.manga.id }

		val visibleIds = visible.map { it.manga.id }
		val prefsById: Map<Long, MangaPrefsEntity> = if (visibleIds.isEmpty()) {
			emptyMap()
		} else {
			visibleIds.chunked(500).flatMap { chunk ->
				runCatching { db.getPreferencesDao().findByIds(chunk) }
					.getOrDefault(emptyList())
			}.associateBy { it.mangaId }
		}
		val chapterCountsById: Map<Long, Int> = if (visibleIds.isEmpty()) {
			emptyMap()
		} else {
			visibleIds.chunked(500).flatMap { chunk ->
				runCatching { db.getChaptersDao().findLogicalCounts(chunk) }
					.getOrDefault(emptyList())
			}.associate { it.mangaId to it.chapterCount }
		}

		val mangaList = ArrayList<String>()
		val novelList = ArrayList<String>()
		val doujinList = ArrayList<String>()
		val authorsSeen = LinkedHashMap<String, String>() // normalized creator key -> coverUrl

		for (fav in visible) {
			val manga = fav.toManga()
			val format = classifyFormat(
				isNovel = manga.isNovelContent,
				source = manga.source,
				title = manga.title,
				tags = fav.tags,
				chapterCount = chapterCountsById[fav.manga.id] ?: 0,
			)
			val cover = fav.manga.coverUrl
			when (format) {
				HomeReadingFormat.MANGA -> mangaList += cover
				HomeReadingFormat.NOVELS -> novelList += cover
				HomeReadingFormat.DOUJINS -> doujinList += cover
			}
			val prefs = prefsById[fav.manga.id]
			val creators = extractShowcaseCreators(
				rawAuthors = fav.manga.authors,
				authorOverride = prefs?.authorOverride,
				artistOverride = prefs?.artistOverride,
			)
			for (creator in creators) {
				val key = creator.lowercase(Locale.ROOT)
				val existing = authorsSeen[key]
				if (existing == null || (existing.isBlank() && cover.isNotBlank())) {
					authorsSeen[key] = cover
				}
			}
		}

		return listOf(
			HomeShowcaseRow("Manga", mangaList.filter { it.isNotBlank() }.take(4), mangaList.size),
			HomeShowcaseRow("Novels", novelList.filter { it.isNotBlank() }.take(4), novelList.size),
			HomeShowcaseRow("Doujins", doujinList.filter { it.isNotBlank() }.take(4), doujinList.size),
			HomeShowcaseRow("Authors", authorsSeen.values.filter { it.isNotBlank() }.take(4), authorsSeen.size),
		)
	}

	private suspend fun buildUpcomingReleases(today: LocalDate): List<HomeUpcomingRelease> {
		val raw = runCatching { predictionsUseCase(FavouriteSpace.NORMAL) }
			.getOrDefault(emptyList())
			.take(3)
		if (raw.isEmpty()) return emptyList()
		val chapterLabels = HashMap<Long, String>()
		for (item in raw) {
			val chapters = runCatching { db.getChaptersDao().findAll(item.manga.id) }.getOrDefault(emptyList())
			val maxNumber = chapters.maxOfOrNull { it.number }?.takeIf { it > 0f }
			val label = if (maxNumber != null) {
				val nextNum = maxNumber.toInt() + 1
				"Est. Ch. $nextNum"
			} else if (chapters.isNotEmpty()) {
				"Est. Ch. ${chapters.size + 1}"
			} else {
				"Next Chapter"
			}
			chapterLabels[item.manga.id] = label
		}
		return raw.map { item ->
			HomeUpcomingRelease(
				item = item,
				estimatedChapterLabel = chapterLabels[item.manga.id] ?: "Next Chapter",
				sourceLabel = item.manga.source.name.replace('_', ' ').lowercase(Locale.ROOT)
					.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
				relativeDayLabel = relativeDayLabel(item, today),
			)
		}
	}

	private fun relativeDayLabel(item: ChapterReleasePredictionItem, today: LocalDate): String {
		if (item.prediction.state == NextChapterReleaseState.OVERDUE_GRACE) return "Due"
		val days = ChronoUnit.DAYS.between(today, item.prediction.expectedDate)
		return when {
			days < 0L -> "Due"
			days == 0L -> "Today"
			days == 1L -> "Tomorrow"
			days < 7L -> "In ${days}d"
			days < 14L -> "Next week"
			else -> "In ${(days / 7)}w"
		}
	}

	private fun calculateStreaks(
		sessions: List<StatsEntity>,
		zone: ZoneId,
		today: LocalDate,
	): Pair<Int, Int> {
		val days = sessions.mapTo(TreeSet()) {
			Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate()
		}
		if (days.isEmpty()) return 0 to 0
		var longest = 0
		var run = 0
		var previous: LocalDate? = null
		for (day in days) {
			run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
			if (run > longest) longest = run
			previous = day
		}
		val current = if (days.last() == today || days.last() == today.minusDays(1)) run else 0
		return current to longest
	}

	private data class TitleMeta(
		val stored: MangaWithTags,
		val format: HomeReadingFormat,
		val isMature: Boolean,
		val isFinished: Boolean,
	)
}
