package org.koitharu.kotatsu.details.data

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.koitharu.kotatsu.parsers.model.MangaChapter
import javax.inject.Inject
import javax.inject.Singleton

data class MangaChapterOverrides(
	val excludedChapterIds: Set<Long> = emptySet(),
	val orderedChapterIds: List<Long> = emptyList(),
) {
	val isEmpty: Boolean
		get() = excludedChapterIds.isEmpty() && orderedChapterIds.isEmpty()
}

fun List<MangaChapter>.applyChapterOverrides(overrides: MangaChapterOverrides): List<MangaChapter> {
	if (isEmpty() || overrides.isEmpty) {
		return this
	}
	val visible = if (overrides.excludedChapterIds.isEmpty()) {
		this
	} else {
		filterNot { it.id in overrides.excludedChapterIds }
	}
	if (overrides.orderedChapterIds.isEmpty() || visible.size <= 1) {
		return visible
	}
	val byId = LinkedHashMap<Long, MangaChapter>(visible.size)
	for (chapter in visible) {
		byId.putIfAbsent(chapter.id, chapter)
	}
	val ordered = ArrayList<MangaChapter>(visible.size)
	val seen = HashSet<Long>(visible.size)
	for (id in overrides.orderedChapterIds) {
		val chapter = byId[id] ?: continue
		if (seen.add(id)) {
			ordered += chapter
		}
	}
	for (chapter in visible) {
		if (seen.add(chapter.id)) {
			ordered += chapter
		}
	}
	return ordered
}

@Singleton
class MangaChapterOverridesStore @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
	private val _overridesVersion = MutableStateFlow(0L)
	val overridesVersion: StateFlow<Long> = _overridesVersion.asStateFlow()

	fun get(mangaId: Long): MangaChapterOverrides {
		if (mangaId == 0L) return MangaChapterOverrides()
		return MangaChapterOverrides(
			excludedChapterIds = readExcludedIds(mangaId),
			orderedChapterIds = readOrderedIds(mangaId),
		)
	}

	fun excludeChapter(mangaId: Long, chapterId: Long): MangaChapterOverrides {
		if (mangaId == 0L) return MangaChapterOverrides()
		val updated = readExcludedIds(mangaId).toMutableSet()
		updated.add(chapterId)
		writeExcludedIds(mangaId, updated)
		_overridesVersion.update { it + 1L }
		return MangaChapterOverrides(
			excludedChapterIds = updated,
			orderedChapterIds = readOrderedIds(mangaId),
		)
	}

	fun restoreExcludedChapters(mangaId: Long): MangaChapterOverrides {
		if (mangaId == 0L) return MangaChapterOverrides()
		preferences.edit {
			remove(excludedKey(mangaId))
		}
		_overridesVersion.update { it + 1L }
		return MangaChapterOverrides(
			excludedChapterIds = emptySet(),
			orderedChapterIds = readOrderedIds(mangaId),
		)
	}

	fun saveChapterOrder(mangaId: Long, orderedChapterIds: List<Long>): MangaChapterOverrides {
		if (mangaId == 0L) return MangaChapterOverrides()
		val distinct = orderedChapterIds.distinct()
		writeOrderedIds(mangaId, distinct)
		_overridesVersion.update { it + 1L }
		return MangaChapterOverrides(
			excludedChapterIds = readExcludedIds(mangaId),
			orderedChapterIds = distinct,
		)
	}

	private fun readExcludedIds(mangaId: Long): Set<Long> {
		val raw = preferences.getStringSet(excludedKey(mangaId), emptySet()).orEmpty()
		if (raw.isEmpty()) return emptySet()
		val result = LinkedHashSet<Long>(raw.size)
		for (entry in raw) {
			entry.toLongOrNull()?.let(result::add)
		}
		return result
	}

	private fun writeExcludedIds(mangaId: Long, ids: Set<Long>) {
		val key = excludedKey(mangaId)
		preferences.edit {
			if (ids.isEmpty()) {
				remove(key)
			} else {
				putStringSet(key, ids.mapTo(HashSet(ids.size)) { it.toString() })
			}
		}
	}

	private fun readOrderedIds(mangaId: Long): List<Long> {
		val raw = preferences.getString(orderKey(mangaId), null) ?: return emptyList()
		return runCatching {
			val array = JSONArray(raw)
			val result = ArrayList<Long>(array.length())
			for (i in 0 until array.length()) {
				result.add(array.getLong(i))
			}
			result
		}.getOrDefault(emptyList())
	}

	private fun writeOrderedIds(mangaId: Long, ids: List<Long>) {
		val key = orderKey(mangaId)
		preferences.edit {
			if (ids.isEmpty()) {
				remove(key)
			} else {
				val array = JSONArray()
				for (id in ids) {
					array.put(id)
				}
				putString(key, array.toString())
			}
		}
	}

	private fun excludedKey(mangaId: Long): String = "excluded_chapters_$mangaId"
	private fun orderKey(mangaId: Long): String = "ordered_chapters_$mangaId"

	companion object {
		private const val PREFERENCES_NAME = "manga_chapter_overrides"
	}
}
