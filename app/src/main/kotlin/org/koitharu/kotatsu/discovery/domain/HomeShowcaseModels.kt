package org.koitharu.kotatsu.discovery.domain

import org.koitharu.kotatsu.parsers.model.Manga
import java.util.Locale

enum class ShowcaseFormat(val label: String) {
	MANGA("Manga"),
	NOVEL("Novels"),
	DOUJIN_ONESHOT("Doujins & One-shots"),
}

enum class ShowcaseRatingSource {
	NOTECARD,
	TRACKER,
}

data class ShowcaseResolvedRating(
	val valueOutOf10: Float,
	val source: ShowcaseRatingSource,
	val sampleCount: Int = 1,
) {
	val compactText: String
		get() = String.format(Locale.US, "%.1f", valueOutOf10.coerceIn(0f, 10f))

	val podiumText: String
		get() {
			val clamped = valueOutOf10.coerceIn(0f, 10f)
			return if (clamped >= 9.95f) "10/10" else String.format(Locale.US, "%.1f", clamped)
		}

	val sourceLabel: String
		get() = when (source) {
			ShowcaseRatingSource.NOTECARD -> "Notecard avg"
			ShowcaseRatingSource.TRACKER -> "Tracker score"
		}
}

data class ShowcaseWorkItem(
	val manga: Manga,
	val format: ShowcaseFormat,
	val chapterCount: Int,
	val resolvedRating: ShowcaseResolvedRating?,
	val authors: List<String>,
	val isPinned: Boolean,
	val autoTag: String,
	val readingTimeMs: Long = 0L,
) {
	val chapterLabel: String?
		get() = when {
			chapterCount <= 0 -> null
			format == ShowcaseFormat.NOVEL -> "Ch. $chapterCount"
			else -> "Ch. $chapterCount"
		}

	val readingTimeLabel: String?
		get() = formatShowcaseReadingTime(readingTimeMs)
}

data class ShowcaseAuthorItem(
	val name: String,
	val avatarCoverUrl: String?,
	val workCount: Int,
	val averageRatingOutOf10: Float?,
	val isPinned: Boolean,
	val totalReadingTimeMs: Long = 0L,
) {
	val initial: String
		get() = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"

	val readingTimeLabel: String?
		get() = formatShowcaseReadingTime(totalReadingTimeMs)
}

fun formatShowcaseReadingTime(durationMs: Long): String? {
	if (durationMs <= 0L) return null
	val totalMinutes = durationMs / 60_000L
	if (totalMinutes < 1L) return "< 1m"
	val hours = totalMinutes / 60L
	val minutes = totalMinutes % 60L
	return when {
		hours <= 0L -> "${minutes}m"
		minutes == 0L -> "${hours}h"
		else -> "${hours}h ${minutes}m"
	}
}

fun normalizeShowcaseCreatorName(raw: String): String {
	val lines = raw.split('\n', '\r')
		.map { it.trim() }
		.filter { it.isNotEmpty() }
		.distinctBy { it.lowercase(Locale.ROOT) }
	if (lines.size != 1) return lines.joinToString(", ")
	val single = lines[0]
	val parts = single.split(Regex("\\s+"))
	if (parts.size >= 2 && parts.size % 2 == 0) {
		val mid = parts.size / 2
		val first = parts.subList(0, mid).joinToString(" ")
		val second = parts.subList(mid, parts.size).joinToString(" ")
		if (first.equals(second, ignoreCase = true)) {
			return first
		}
	}
	return single
}

fun extractShowcaseCreators(
	rawAuthors: String?,
	authorOverride: String? = null,
	artistOverride: String? = null,
): List<String> {
	val storedLines = rawAuthors
		?.split('\n', '\r')
		?.map { it.trim() }
		?.filter { it.isNotEmpty() }
		.orEmpty()
	val effectiveAuthor = authorOverride?.trim()?.takeIf { it.isNotEmpty() }
		?: storedLines.firstOrNull()
	val effectiveArtist = artistOverride?.trim()?.takeIf { it.isNotEmpty() }
		?: storedLines.drop(1).joinToString("\n").takeIf { it.isNotEmpty() }
	return listOfNotNull(effectiveAuthor, effectiveArtist)
		.flatMap { it.split('\n', '\r', ',', ';', '/') }
		.map(::normalizeShowcaseCreatorName)
		.filter { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
		.distinctBy { it.lowercase(Locale.ROOT) }
}

data class PodiumSlotOverride(
	val mangaId: Long? = null,
	val customTag: String? = null,
)

data class PodiumEntry(
	val rank: Int,
	val item: ShowcaseWorkItem,
	val tag: String,
	val isCustom: Boolean,
)

data class ShowcaseOverrides(
	val pinnedMangaIds: Set<Long> = emptySet(),
	val pinnedNovelIds: Set<Long> = emptySet(),
	val pinnedDoujinIds: Set<Long> = emptySet(),
	val pinnedAuthors: Set<String> = emptySet(),
	val podiumOverrides: Map<Int, PodiumSlotOverride> = emptyMap(),
) {
	fun isPinned(mangaId: Long, format: ShowcaseFormat): Boolean = when (format) {
		ShowcaseFormat.MANGA -> mangaId in pinnedMangaIds
		ShowcaseFormat.NOVEL -> mangaId in pinnedNovelIds
		ShowcaseFormat.DOUJIN_ONESHOT -> mangaId in pinnedDoujinIds
	}

	fun isPinnedAny(mangaId: Long): Boolean =
		mangaId in pinnedMangaIds || mangaId in pinnedNovelIds || mangaId in pinnedDoujinIds

	fun isAuthorPinned(name: String): Boolean = name in pinnedAuthors
}

data class HomeShowcaseState(
	val isLoading: Boolean = true,
	val manga: List<ShowcaseWorkItem> = emptyList(),
	val novels: List<ShowcaseWorkItem> = emptyList(),
	val doujinsAndOneShots: List<ShowcaseWorkItem> = emptyList(),
	val authors: List<ShowcaseAuthorItem> = emptyList(),
	val podium: List<PodiumEntry> = emptyList(),
	val allWorks: List<ShowcaseWorkItem> = emptyList(),
	val allAuthors: List<ShowcaseAuthorItem> = emptyList(),
	val overrides: ShowcaseOverrides = ShowcaseOverrides(),
) {
	val isEmpty: Boolean
		get() = allWorks.isEmpty() && allAuthors.isEmpty()
}
