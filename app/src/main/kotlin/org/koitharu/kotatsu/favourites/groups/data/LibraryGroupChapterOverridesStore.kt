package org.koitharu.kotatsu.favourites.groups.data

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class LibraryGroupChapterOverrides(
	val excludedChapters: Set<Pair<Long, Long>> = emptySet(),
	val chapterSubtitles: Map<Pair<Long, Long>, String> = emptyMap(),
	val memberSubtitles: Map<Long, String> = emptyMap(),
)

@Singleton
class LibraryGroupChapterOverridesStore @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
	private val _overridesVersion = MutableStateFlow(0L)
	val overridesVersion: StateFlow<Long> = _overridesVersion.asStateFlow()

	fun get(groupId: Long, space: Int): LibraryGroupChapterOverrides {
		val excluded = readExcludedSet(groupId, space)
		val chapterSubtitles = readChapterSubtitles(groupId, space)
		val memberSubtitles = readMemberSubtitles(groupId, space)
		return LibraryGroupChapterOverrides(
			excludedChapters = excluded,
			chapterSubtitles = chapterSubtitles,
			memberSubtitles = memberSubtitles,
		)
	}

	fun getExcludedChapters(groupId: Long, space: Int): Set<Pair<Long, Long>> =
		readExcludedSet(groupId, space)

	fun excludeChapter(groupId: Long, space: Int, mangaId: Long, chapterId: Long): Set<Pair<Long, Long>> {
		val updated = readExcludedSet(groupId, space).toMutableSet()
		updated.add(mangaId to chapterId)
		writeExcludedSet(groupId, space, updated)
		_overridesVersion.update { it + 1L }
		return updated
	}

	fun restoreExcludedChapters(groupId: Long, space: Int) {
		preferences.edit {
			remove(excludedKey(groupId, space))
		}
		_overridesVersion.update { it + 1L }
	}

	fun setChapterSubtitle(
		groupId: Long,
		space: Int,
		mangaId: Long,
		chapterId: Long,
		subtitle: String?,
	): Map<Pair<Long, Long>, String> {
		val updated = readChapterSubtitles(groupId, space).toMutableMap()
		val normalized = subtitle?.trim()?.takeIf { it.isNotEmpty() }
		val pair = mangaId to chapterId
		if (normalized == null) {
			updated.remove(pair)
		} else {
			updated[pair] = normalized
		}
		writeChapterSubtitles(groupId, space, updated)
		return updated
	}

	fun setMemberSubtitle(
		groupId: Long,
		space: Int,
		mangaId: Long,
		subtitle: String?,
	): Pair<Map<Long, String>, Map<Pair<Long, Long>, String>> {
		val updatedMembers = readMemberSubtitles(groupId, space).toMutableMap()
		val normalized = subtitle?.trim()?.takeIf { it.isNotEmpty() }
		if (normalized == null) {
			updatedMembers.remove(mangaId)
		} else {
			updatedMembers[mangaId] = normalized
		}
		writeMemberSubtitles(groupId, space, updatedMembers)

		// Clear single-chapter overrides for this member so all chapters immediately reflect the updated name.
		val updatedChapters = readChapterSubtitles(groupId, space).filterKeys { it.first != mangaId }
		writeChapterSubtitles(groupId, space, updatedChapters)
		return updatedMembers to updatedChapters
	}

	fun setMemberChapterSubtitles(
		groupId: Long,
		space: Int,
		mangaId: Long,
		subtitlesByChapterId: Map<Long, String>,
	): Pair<Map<Long, String>, Map<Pair<Long, Long>, String>> {
		val updatedMembers = readMemberSubtitles(groupId, space).toMutableMap()
		updatedMembers.remove(mangaId)
		writeMemberSubtitles(groupId, space, updatedMembers)

		val updatedChapters = readChapterSubtitles(groupId, space)
			.filterKeys { it.first != mangaId }
			.toMutableMap()
		subtitlesByChapterId.forEach { (chapterId, subtitle) ->
			val normalized = subtitle.trim()
			if (normalized.isNotEmpty()) {
				updatedChapters[mangaId to chapterId] = normalized
			}
		}
		writeChapterSubtitles(groupId, space, updatedChapters)
		return updatedMembers to updatedChapters
	}

	private fun readExcludedSet(groupId: Long, space: Int): Set<Pair<Long, Long>> {
		val raw = preferences.getStringSet(excludedKey(groupId, space), emptySet()).orEmpty()
		if (raw.isEmpty()) return emptySet()
		val result = LinkedHashSet<Pair<Long, Long>>(raw.size)
		for (entry in raw) {
			val separator = entry.indexOf(':')
			if (separator <= 0) continue
			val mangaId = entry.substring(0, separator).toLongOrNull() ?: continue
			val chapterId = entry.substring(separator + 1).toLongOrNull() ?: continue
			result.add(mangaId to chapterId)
		}
		return result
	}

	private fun writeExcludedSet(groupId: Long, space: Int, entries: Set<Pair<Long, Long>>) {
		val key = excludedKey(groupId, space)
		preferences.edit {
			if (entries.isEmpty()) {
				remove(key)
			} else {
				putStringSet(key, entries.mapTo(HashSet(entries.size)) { "${it.first}:${it.second}" })
			}
		}
	}

	private fun readChapterSubtitles(groupId: Long, space: Int): Map<Pair<Long, Long>, String> {
		val raw = preferences.getString(chapterSubtitlesKey(groupId, space), null) ?: return emptyMap()
		return runCatching {
			val json = JSONObject(raw)
			val result = LinkedHashMap<Pair<Long, Long>, String>(json.length())
			val keys = json.keys()
			while (keys.hasNext()) {
				val key = keys.next()
				val separator = key.indexOf(':')
				if (separator <= 0) continue
				val mangaId = key.substring(0, separator).toLongOrNull() ?: continue
				val chapterId = key.substring(separator + 1).toLongOrNull() ?: continue
				val value = json.optString(key).trim()
				if (value.isNotEmpty()) {
					result[mangaId to chapterId] = value
				}
			}
			result
		}.getOrDefault(emptyMap())
	}

	private fun writeChapterSubtitles(groupId: Long, space: Int, entries: Map<Pair<Long, Long>, String>) {
		val key = chapterSubtitlesKey(groupId, space)
		preferences.edit {
			if (entries.isEmpty()) {
				remove(key)
			} else {
				val json = JSONObject()
				entries.forEach { (pair, value) ->
					json.put("${pair.first}:${pair.second}", value)
				}
				putString(key, json.toString())
			}
		}
	}

	private fun readMemberSubtitles(groupId: Long, space: Int): Map<Long, String> {
		val raw = preferences.getString(memberSubtitlesKey(groupId, space), null) ?: return emptyMap()
		return runCatching {
			val json = JSONObject(raw)
			val result = LinkedHashMap<Long, String>(json.length())
			val keys = json.keys()
			while (keys.hasNext()) {
				val key = keys.next()
				val mangaId = key.toLongOrNull() ?: continue
				val value = json.optString(key).trim()
				if (value.isNotEmpty()) {
					result[mangaId] = value
				}
			}
			result
		}.getOrDefault(emptyMap())
	}

	private fun writeMemberSubtitles(groupId: Long, space: Int, entries: Map<Long, String>) {
		val key = memberSubtitlesKey(groupId, space)
		preferences.edit {
			if (entries.isEmpty()) {
				remove(key)
			} else {
				val json = JSONObject()
				entries.forEach { (mangaId, value) ->
					json.put(mangaId.toString(), value)
				}
				putString(key, json.toString())
			}
		}
	}

	private fun excludedKey(groupId: Long, space: Int): String = "excluded_chapters_${space}_${groupId}"
	private fun chapterSubtitlesKey(groupId: Long, space: Int): String = "chapter_subtitles_${space}_${groupId}"
	private fun memberSubtitlesKey(groupId: Long, space: Int): String = "member_subtitles_${space}_${groupId}"

	companion object {
		private const val PREFERENCES_NAME = "library_group_chapter_overrides"
	}
}
