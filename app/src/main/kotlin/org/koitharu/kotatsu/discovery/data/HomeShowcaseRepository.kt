package org.koitharu.kotatsu.discovery.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.db.entity.MangaWithTags
import org.koitharu.kotatsu.core.db.entity.TagEntity
import org.koitharu.kotatsu.core.db.entity.toManga
import org.koitharu.kotatsu.core.model.isNovelContent
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.discovery.domain.HomeShowcaseState
import org.koitharu.kotatsu.discovery.domain.PodiumEntry
import org.koitharu.kotatsu.discovery.domain.ShowcaseAuthorItem
import org.koitharu.kotatsu.discovery.domain.ShowcaseFormat
import org.koitharu.kotatsu.discovery.domain.ShowcaseOverrides
import org.koitharu.kotatsu.discovery.domain.ShowcaseRatingSource
import org.koitharu.kotatsu.discovery.domain.ShowcaseResolvedRating
import org.koitharu.kotatsu.discovery.domain.ShowcaseWorkItem
import org.koitharu.kotatsu.stats.data.StatsTagClassifier
import org.koitharu.kotatsu.stats.domain.StatsMatureMode
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HomeShowcaseRepository @Inject constructor(
	private val db: MangaDatabase,
	private val settings: AppSettings,
) {

	suspend fun loadShowcase(overrides: ShowcaseOverrides): HomeShowcaseState = withContext(Dispatchers.IO) {
		val matureMode = StatsMatureMode.fromPreference(settings.statsMatureMode)

		// Aggregate accumulated reading time per work from Reading Session logs (privacy-filtered).
		val allSessions = runCatching { db.getStatsDao().getSessions(0L, emptySet()) }
			.getOrDefault(emptyList())
		val readingTimeByMangaId = HashMap<Long, Long>()
		for (session in allSessions) {
			if (session.duration > 0L) {
				readingTimeByMangaId[session.mangaId] =
					(readingTimeByMangaId[session.mangaId] ?: 0L) + session.duration
			}
		}

		// Candidate works are strictly:
		// 1) Works with actual accumulated reading time > 0
		// 2) Works explicitly manually pinned via "Edit Showcase"
		// 3) Works explicitly assigned to a Top 3 Podium slot override
		val pinnedWorkIds = overrides.pinnedMangaIds + overrides.pinnedNovelIds + overrides.pinnedDoujinIds
		val podiumOverrideIds = overrides.podiumOverrides.values.mapNotNull { it.mangaId }.toSet()
		val candidateIds = LinkedHashSet<Long>(readingTimeByMangaId.size + pinnedWorkIds.size + podiumOverrideIds.size)
		candidateIds.addAll(readingTimeByMangaId.keys)
		candidateIds.addAll(pinnedWorkIds)
		candidateIds.addAll(podiumOverrideIds)

		if (candidateIds.isEmpty()) {
			return@withContext HomeShowcaseState(
				isLoading = false,
				authors = buildAuthors(emptyList(), overrides),
				allAuthors = buildAuthors(emptyList(), overrides),
				overrides = overrides,
			)
		}

		val loadedEntries = ArrayList<MangaWithTags>(candidateIds.size)
		val prefsOverrides = HashMap<Long, String?>()
		val chapterCounts = HashMap<Long, Int>(candidateIds.size)
		val notecardRatings = HashMap<Long, Pair<Float, Int>>() // mangaId -> (avgOutOf10, count)
		val trackerRatings = HashMap<Long, Float>() // mangaId -> bestScoreOutOf10

		for (chunk in candidateIds.chunked(SQLITE_BIND_CHUNK)) {
			runCatching { db.getMangaDao().findByIds(chunk) }
				.getOrDefault(emptyList())
				.let { loadedEntries.addAll(it) }

			runCatching { db.getPreferencesDao().findByIds(chunk) }
				.getOrDefault(emptyList())
				.forEach { prefs ->
					prefsOverrides[prefs.mangaId] = prefs.contentRatingOverride
				}

			// Logical chapter counts (max branch count per manga)
			runCatching { db.getChaptersDao().findLogicalCounts(chunk) }
				.getOrDefault(emptyList())
				.forEach { entry ->
					chapterCounts[entry.mangaId] = entry.chapterCount
				}

			// Priority 1: Notecard average score from chapter_personal (stored 1..5 stars -> scale to 0..10)
			val personalRows = runCatching { db.getChapterPersonalDao().findAll(chunk) }
				.getOrDefault(emptyList())
			personalRows
				.filter { it.rating != null && it.rating in 1..5 }
				.groupBy { it.mangaId }
				.forEach { (mangaId, rows) ->
					val avgStars = rows.mapNotNull { it.rating }.average().toFloat()
					notecardRatings[mangaId] = (avgStars * 2f).coerceIn(0f, 10f) to rows.size
				}

			// Priority 2: Connected Trackers score from scrobblings (normalized 0f..1f -> scale to 0..10)
			val scrobbleRows = runCatching { db.getScrobblingDao().findAllForMangaIds(chunk) }
				.getOrDefault(emptyList())
			scrobbleRows
				.filter { it.rating > 0f }
				.groupBy { it.mangaId }
				.forEach { (mangaId, rows) ->
					val bestNormalized = rows.maxOfOrNull { it.rating } ?: return@forEach
					val outOf10 = normalizeTrackerRatingTo10(bestNormalized)
					if (outOf10 > 0f) {
						trackerRatings[mangaId] = outOf10
					}
				}
		}

		val visibleEntries = loadedEntries
			.distinctBy { it.manga.id }
			.filter { entry ->
				if (matureMode == StatsMatureMode.INCLUDE) {
					true
				} else {
					val detectedMature = entry.manga.isNsfw ||
						entry.manga.contentRating.equals("ADULT", ignoreCase = true) ||
						entry.tags.any(StatsTagClassifier::isMatureTag)
					val isMature = when (prefsOverrides[entry.manga.id]?.uppercase(Locale.ROOT)) {
						"ADULT" -> true
						"SAFE" -> false
						else -> detectedMature
					}
					!isMature
				}
			}

		// Build classified work items
		val allCandidateItems = visibleEntries.map { entry ->
			val manga = entry.toManga()
			val chapterCount = chapterCounts[manga.id] ?: 0
			val format = classifyFormat(
				isNovel = manga.isNovelContent,
				title = manga.title,
				sourceName = manga.source.name,
				tags = entry.tags,
				chapterCount = chapterCount,
			)
			val resolvedRating = resolveRating(
				mangaId = manga.id,
				notecardRatings = notecardRatings,
				trackerRatings = trackerRatings,
			)
			val authors = extractAuthors(entry.manga.authors)
			val autoTag = deriveAutoTag(entry.tags, format)
			val readingTimeMs = readingTimeByMangaId[manga.id] ?: 0L
			ShowcaseWorkItem(
				manga = manga,
				format = format,
				chapterCount = chapterCount,
				resolvedRating = resolvedRating,
				authors = authors,
				isPinned = overrides.isPinned(manga.id, format) || overrides.isPinnedAny(manga.id),
				autoTag = autoTag,
				readingTimeMs = readingTimeMs,
			)
		}

		// Exclude unread items from carousels, Favorite Authors, and auto-ranked Podium unless manually pinned.
		val showcaseWorks = allCandidateItems.filter { it.readingTimeMs > 0L || it.isPinned }
		val podiumOverrideOnlyWorks = allCandidateItems.filter {
			it.readingTimeMs <= 0L && !it.isPinned && it.manga.id in podiumOverrideIds
		}

		val itemComparator = compareByDescending<ShowcaseWorkItem> { it.isPinned }
			.thenByDescending { it.readingTimeMs }
			.thenByDescending { it.resolvedRating?.valueOutOf10 ?: -1f }
			.thenByDescending { it.chapterCount }
			.thenBy { it.manga.title.lowercase(Locale.ROOT) }

		// Strict partitioning: Doujins & One-shots are excluded from Featured Manga (zero duplicates)
		val mangaList = showcaseWorks.filter { it.format == ShowcaseFormat.MANGA }.sortedWith(itemComparator)
		val novelList = showcaseWorks.filter { it.format == ShowcaseFormat.NOVEL }.sortedWith(itemComparator)
		val doujinList = showcaseWorks.filter { it.format == ShowcaseFormat.DOUJIN_ONESHOT }.sortedWith(itemComparator)

		// Authors aggregation (ranked by total accumulated reading time across read works)
		val authors = buildAuthors(showcaseWorks, overrides)

		// Top 3 Podium (auto-ranked by accumulated reading time descending unless manually overridden)
		val podium = buildPodium(
			eligibleWorks = showcaseWorks,
			explicitOverrideWorks = podiumOverrideOnlyWorks,
			overrides = overrides,
		)

		val sortedAllWorks = showcaseWorks.sortedWith(
			compareByDescending<ShowcaseWorkItem> { it.readingTimeMs }
				.thenByDescending { it.isPinned }
				.thenByDescending { it.resolvedRating?.valueOutOf10 ?: -1f }
				.thenByDescending { it.chapterCount }
				.thenBy { it.manga.title.lowercase(Locale.ROOT) },
		)

		HomeShowcaseState(
			isLoading = false,
			manga = mangaList,
			novels = novelList,
			doujinsAndOneShots = doujinList,
			authors = authors,
			podium = podium,
			allWorks = sortedAllWorks,
			allAuthors = authors,
			overrides = overrides,
		)
	}

	/**
	 * Rating Integration Engine:
	 * 1) Personal Notecards calculated average score (chapter_personal ratings)
	 * 2) Fallback to connected Trackers score (AniList, MangaBaka, MAL, Kitsu, Shikimori, etc.)
	 */
	private fun resolveRating(
		mangaId: Long,
		notecardRatings: Map<Long, Pair<Float, Int>>,
		trackerRatings: Map<Long, Float>,
	): ShowcaseResolvedRating? {
		notecardRatings[mangaId]?.let { (avgOutOf10, count) ->
			return ShowcaseResolvedRating(
				valueOutOf10 = avgOutOf10,
				source = ShowcaseRatingSource.NOTECARD,
				sampleCount = count,
			)
		}
		trackerRatings[mangaId]?.let { scoreOutOf10 ->
			return ShowcaseResolvedRating(
				valueOutOf10 = scoreOutOf10,
				source = ShowcaseRatingSource.TRACKER,
				sampleCount = 1,
			)
		}
		return null
	}

	private fun normalizeTrackerRatingTo10(raw: Float): Float = when {
		raw <= 0f -> 0f
		raw <= 1f -> (raw * 10f).coerceIn(0f, 10f)
		raw <= 10f -> raw.coerceIn(0f, 10f)
		else -> (raw / 10f).coerceIn(0f, 10f)
	}

	/**
	 * Smart Doujin & One-shot Classification Rule:
	 * - Novels always stay in Featured Novels.
	 * - A non-novel work is classified as "Doujins & One-shots" if EITHER:
	 *   a) Its tags/genres/metadata include "doujin", "doujinshi", "one-shot", or "oneshot"
	 *      (or it comes from a dedicated doujin source, regardless of chapter count), OR
	 *   b) Its total chapter count is exactly 1.
	 * - Everything else goes into Featured Manga (never duplicated).
	 */
	private fun classifyFormat(
		isNovel: Boolean,
		title: String,
		sourceName: String,
		tags: Collection<TagEntity>,
		chapterCount: Int,
	): ShowcaseFormat {
		if (isNovel) return ShowcaseFormat.NOVEL

		val isDedicatedDoujinSource = isDoujinSource(sourceName)
		val hasDoujinOrOneShotTag = tags.any { tag ->
			matchesDoujinOrOneShot(tag.title) || matchesDoujinOrOneShot(tag.key)
		}
		val hasTitleMarker = title.lowercase(Locale.ROOT).let { lower ->
			lower.contains("[doujin") ||
				lower.contains("(doujin") ||
				lower.contains("[one-shot") ||
				lower.contains("(one-shot") ||
				lower.contains("[oneshot") ||
				lower.contains("(oneshot")
		}
		val isSingleChapter = chapterCount == 1

		return if (isDedicatedDoujinSource || hasDoujinOrOneShotTag || hasTitleMarker || isSingleChapter) {
			ShowcaseFormat.DOUJIN_ONESHOT
		} else {
			ShowcaseFormat.MANGA
		}
	}

	private fun isDoujinSource(sourceName: String): Boolean {
		val normalized = sourceName.lowercase(Locale.ROOT)
		return DOUJIN_SOURCE_KEYWORDS.any { normalized.contains(it) }
	}

	private fun matchesDoujinOrOneShot(raw: String): Boolean {
		val lower = raw.trim().lowercase(Locale.ROOT)
		val value = lower.substringAfter(':', lower).trim()
		return value == "doujin" ||
			value == "doujinshi" ||
			value == "dōjinshi" ||
			value == "fanzine" ||
			value == "one-shot" ||
			value == "oneshot" ||
			value == "one shot" ||
			lower.contains("doujinshi") ||
			lower.contains("doujin") ||
			lower.contains("one-shot") ||
			lower.contains("oneshot")
	}

	private fun extractAuthors(raw: String?): List<String> {
		if (raw.isNullOrBlank()) return emptyList()
		return raw.split(',', ';', '/')
			.map { it.trim() }
			.filter { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
			.distinctBy { it.lowercase(Locale.ROOT) }
	}

	private fun buildAuthors(
		works: List<ShowcaseWorkItem>,
		overrides: ShowcaseOverrides,
	): List<ShowcaseAuthorItem> {
		val grouped = LinkedHashMap<String, MutableList<ShowcaseWorkItem>>()
		val canonicalNames = HashMap<String, String>()

		for (work in works) {
			for (author in work.authors) {
				val key = author.lowercase(Locale.ROOT)
				canonicalNames.putIfAbsent(key, author)
				grouped.getOrPut(key) { ArrayList() }.add(work)
			}
		}

		// Ensure pinned authors remain visible even if metadata changes slightly
		for (pinned in overrides.pinnedAuthors) {
			val key = pinned.lowercase(Locale.ROOT)
			canonicalNames.putIfAbsent(key, pinned)
			grouped.putIfAbsent(key, ArrayList())
		}

		return grouped.entries.mapNotNull { (key, authorWorks) ->
			val name = canonicalNames[key] ?: key
			val isPinned = overrides.pinnedAuthors.any { it.equals(name, ignoreCase = true) }
			val readWorks = authorWorks.filter { it.readingTimeMs > 0L }
			val totalReadingTimeMs = readWorks.sumOf { it.readingTimeMs }

			// Exclude authors with 0 total accumulated reading time unless manually pinned via "Edit Showcase".
			if (totalReadingTimeMs <= 0L && !isPinned) {
				return@mapNotNull null
			}

			val ratings = authorWorks.mapNotNull { it.resolvedRating?.valueOutOf10 }
			val avgRating = if (ratings.isNotEmpty()) ratings.average().toFloat() else null
			val bestCover = authorWorks
				.sortedWith(
					compareByDescending<ShowcaseWorkItem> { it.readingTimeMs }
						.thenByDescending { it.resolvedRating?.valueOutOf10 ?: -1f }
						.thenByDescending { it.chapterCount },
				)
				.firstOrNull { it.manga.coverUrl?.isNotBlank() == true }
				?.manga
				?.coverUrl

			ShowcaseAuthorItem(
				name = name,
				avatarCoverUrl = bestCover,
				workCount = if (readWorks.isNotEmpty()) readWorks.size else authorWorks.size,
				averageRatingOutOf10 = avgRating,
				isPinned = isPinned,
				totalReadingTimeMs = totalReadingTimeMs,
			)
		}.sortedWith(
			compareByDescending<ShowcaseAuthorItem> { it.isPinned }
				.thenByDescending { it.totalReadingTimeMs }
				.thenByDescending { it.averageRatingOutOf10 ?: -1f }
				.thenByDescending { it.workCount }
				.thenBy { it.name.lowercase(Locale.ROOT) },
		)
	}

	private fun buildPodium(
		eligibleWorks: List<ShowcaseWorkItem>,
		explicitOverrideWorks: List<ShowcaseWorkItem>,
		overrides: ShowcaseOverrides,
	): List<PodiumEntry> {
		if (eligibleWorks.isEmpty() && explicitOverrideWorks.isEmpty()) return emptyList()
		val byId = (eligibleWorks + explicitOverrideWorks).associateBy { it.manga.id }
		val autoRanked = eligibleWorks.sortedWith(
			compareByDescending<ShowcaseWorkItem> { it.readingTimeMs }
				.thenByDescending { it.resolvedRating?.valueOutOf10 ?: -1f }
				.thenByDescending { it.isPinned }
				.thenByDescending { it.chapterCount }
				.thenBy { it.manga.title.lowercase(Locale.ROOT) },
		)

		val usedIds = HashSet<Long>()
		val entries = ArrayList<PodiumEntry>(3)

		// First reserve explicitly selected custom mangaIds so auto-fill never steals them
		for (rank in 1..3) {
			val overrideId = overrides.podiumOverrides[rank]?.mangaId ?: continue
			if (overrideId in byId) {
				usedIds += overrideId
			}
		}

		for (rank in 1..3) {
			val slotOverride = overrides.podiumOverrides[rank]
			val explicitItem = slotOverride?.mangaId?.let { byId[it] }
			val item = if (explicitItem != null) {
				explicitItem
			} else {
				val nextAuto = autoRanked.firstOrNull { it.manga.id !in usedIds } ?: continue
				usedIds += nextAuto.manga.id
				nextAuto
			}
			val defaultTag = when (rank) {
				1 -> "Masterpiece"
				2 -> "All-Time Favorite"
				else -> item.autoTag
			}
			val resolvedTag = slotOverride?.customTag?.takeIf { it.isNotBlank() } ?: defaultTag
			entries += PodiumEntry(
				rank = rank,
				item = item,
				tag = resolvedTag,
				isCustom = explicitItem != null || !slotOverride?.customTag.isNullOrBlank(),
			)
		}

		return entries
	}

	private fun deriveAutoTag(tags: Collection<TagEntity>, format: ShowcaseFormat): String {
		if (format == ShowcaseFormat.NOVEL) return "Top Novel"
		if (format == ShowcaseFormat.DOUJIN_ONESHOT) return "Favorite One-shot"
		val genres = tags.mapNotNull(StatsTagClassifier::genreLabel)
		val lower = genres.map { it.lowercase(Locale.ROOT) }
		return when {
			lower.any { it.contains("comedy") } -> "Best Comedy"
			lower.any { it.contains("action") } -> "Best Action"
			lower.any { it.contains("romance") } -> "Best Romance"
			lower.any { it.contains("fantasy") } -> "Best Fantasy"
			lower.any { it.contains("drama") } -> "Best Drama"
			lower.any { it.contains("sci-fi") || it.contains("scifi") } -> "Best Sci-Fi"
			genres.isNotEmpty() -> genres.first()
			else -> "Top Pick"
		}
	}

	private companion object {
		const val SQLITE_BIND_CHUNK = 500
		val DOUJIN_SOURCE_KEYWORDS = listOf(
			"ehentai",
			"e-hentai",
			"exhentai",
			"nhentai",
			"hitomi",
			"tsumino",
			"hentaifox",
			"imhentai",
			"pururin",
			"doujin",
			"fakku",
			"asmhentai",
			"hentai2read",
		)
	}
}
