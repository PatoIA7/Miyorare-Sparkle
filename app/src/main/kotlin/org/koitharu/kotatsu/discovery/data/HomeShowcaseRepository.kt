package org.koitharu.kotatsu.discovery.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.db.entity.TagEntity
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
import org.koitharu.kotatsu.favourites.data.FavouriteManga
import org.koitharu.kotatsu.favourites.data.toManga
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
		val rawFavourites = runCatching { db.getFavouritesDao().findAll() }.getOrDefault(emptyList())
		val visibleFavourites = rawFavourites
			.distinctBy { it.manga.id }
			.filter { fav ->
				if (matureMode == StatsMatureMode.INCLUDE) {
					true
				} else {
					val isMature = fav.manga.isNsfw ||
						fav.manga.contentRating.equals("ADULT", ignoreCase = true) ||
						fav.tags.any(StatsTagClassifier::isMatureTag)
					!isMature
				}
			}

		if (visibleFavourites.isEmpty()) {
			return@withContext HomeShowcaseState(
				isLoading = false,
				overrides = overrides,
			)
		}

		val mangaIds = visibleFavourites.map { it.manga.id }
		val chapterCounts = HashMap<Long, Int>(mangaIds.size)
		val notecardRatings = HashMap<Long, Pair<Float, Int>>() // mangaId -> (avgOutOf10, count)
		val trackerRatings = HashMap<Long, Float>() // mangaId -> bestScoreOutOf10

		for (chunk in mangaIds.chunked(SQLITE_BIND_CHUNK)) {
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

		// Build classified work items
		val allWorks = visibleFavourites.map { fav ->
			val manga = fav.toManga()
			val chapterCount = chapterCounts[manga.id] ?: 0
			val format = classifyFormat(
				isNovel = manga.isNovelContent,
				title = manga.title,
				sourceName = manga.source.name,
				tags = fav.tags,
				chapterCount = chapterCount,
			)
			val resolvedRating = resolveRating(
				mangaId = manga.id,
				notecardRatings = notecardRatings,
				trackerRatings = trackerRatings,
			)
			val authors = extractAuthors(fav.manga.authors)
			val autoTag = deriveAutoTag(fav.tags, format)
			ShowcaseWorkItem(
				manga = manga,
				format = format,
				chapterCount = chapterCount,
				resolvedRating = resolvedRating,
				authors = authors,
				isPinned = overrides.isPinned(manga.id, format),
				autoTag = autoTag,
			)
		}

		val itemComparator = compareByDescending<ShowcaseWorkItem> { it.isPinned }
			.thenByDescending { it.resolvedRating?.valueOutOf10 ?: -1f }
			.thenByDescending { it.chapterCount }
			.thenBy { it.manga.title.lowercase(Locale.ROOT) }

		// Strict partitioning: Doujins & One-shots are excluded from Featured Manga (zero duplicates)
		val mangaList = allWorks.filter { it.format == ShowcaseFormat.MANGA }.sortedWith(itemComparator)
		val novelList = allWorks.filter { it.format == ShowcaseFormat.NOVEL }.sortedWith(itemComparator)
		val doujinList = allWorks.filter { it.format == ShowcaseFormat.DOUJIN_ONESHOT }.sortedWith(itemComparator)

		// Authors aggregation
		val authors = buildAuthors(allWorks, overrides)

		// Top 3 Podium (auto-ranked by highest resolved rating unless manually overridden)
		val podium = buildPodium(allWorks, overrides)

		val sortedAllWorks = allWorks.sortedWith(
			compareByDescending<ShowcaseWorkItem> { it.resolvedRating?.valueOutOf10 ?: -1f }
				.thenByDescending { it.isPinned }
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

		return grouped.entries.map { (key, authorWorks) ->
			val name = canonicalNames[key] ?: key
			val ratings = authorWorks.mapNotNull { it.resolvedRating?.valueOutOf10 }
			val avgRating = if (ratings.isNotEmpty()) ratings.average().toFloat() else null
			val bestCover = authorWorks
				.sortedWith(
					compareByDescending<ShowcaseWorkItem> { it.resolvedRating?.valueOutOf10 ?: -1f }
						.thenByDescending { it.chapterCount },
				)
				.firstOrNull { it.manga.coverUrl?.isNotBlank() == true }
				?.manga
				?.coverUrl

			ShowcaseAuthorItem(
				name = name,
				avatarCoverUrl = bestCover,
				workCount = authorWorks.size,
				averageRatingOutOf10 = avgRating,
				isPinned = overrides.pinnedAuthors.any { it.equals(name, ignoreCase = true) },
			)
		}.sortedWith(
			compareByDescending<ShowcaseAuthorItem> { it.isPinned }
				.thenByDescending { it.averageRatingOutOf10 ?: -1f }
				.thenByDescending { it.workCount }
				.thenBy { it.name.lowercase(Locale.ROOT) },
		)
	}

	private fun buildPodium(
		works: List<ShowcaseWorkItem>,
		overrides: ShowcaseOverrides,
	): List<PodiumEntry> {
		if (works.isEmpty()) return emptyList()
		val byId = works.associateBy { it.manga.id }
		val autoRanked = works.sortedWith(
			compareByDescending<ShowcaseWorkItem> { it.resolvedRating?.valueOutOf10 ?: -1f }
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
