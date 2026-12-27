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
) {
	val chapterLabel: String?
		get() = when {
			chapterCount <= 0 -> null
			format == ShowcaseFormat.NOVEL -> "Ch. $chapterCount"
			else -> "Ch. $chapterCount"
		}
}

data class ShowcaseAuthorItem(
	val name: String,
	val avatarCoverUrl: String?,
	val workCount: Int,
	val averageRatingOutOf10: Float?,
	val isPinned: Boolean,
) {
	val initial: String
		get() = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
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
