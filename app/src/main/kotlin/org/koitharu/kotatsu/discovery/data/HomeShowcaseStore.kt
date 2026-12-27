package org.koitharu.kotatsu.discovery.data

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.koitharu.kotatsu.discovery.domain.PodiumSlotOverride
import org.koitharu.kotatsu.discovery.domain.ShowcaseFormat
import org.koitharu.kotatsu.discovery.domain.ShowcaseOverrides
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Device-local persistence for manual Showcase overrides (pinned works, pinned authors,
 * and Top 3 Podium slot selections/custom tags).
 */
@Singleton
class HomeShowcaseStore @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
	private val _overrides = MutableStateFlow(load())
	val overrides: StateFlow<ShowcaseOverrides> = _overrides.asStateFlow()

	fun togglePinnedWork(mangaId: Long, format: ShowcaseFormat) {
		val current = _overrides.value
		val updated = when (format) {
			ShowcaseFormat.MANGA -> current.copy(
				pinnedMangaIds = current.pinnedMangaIds.toggle(mangaId),
			)
			ShowcaseFormat.NOVEL -> current.copy(
				pinnedNovelIds = current.pinnedNovelIds.toggle(mangaId),
			)
			ShowcaseFormat.DOUJIN_ONESHOT -> current.copy(
				pinnedDoujinIds = current.pinnedDoujinIds.toggle(mangaId),
			)
		}
		persist(updated)
	}

	fun togglePinnedAuthor(authorName: String) {
		val clean = authorName.trim()
		if (clean.isEmpty()) return
		val current = _overrides.value
		val updated = current.copy(
			pinnedAuthors = current.pinnedAuthors.toggle(clean),
		)
		persist(updated)
	}

	fun setPodiumSlot(rank: Int, mangaId: Long?, customTag: String?) {
		if (rank !in 1..3) return
		val cleanTag = customTag?.trim()?.take(MAX_TAG_LENGTH)?.takeIf { it.isNotEmpty() }
		val current = _overrides.value
		val map = current.podiumOverrides.toMutableMap()
		if (mangaId == null && cleanTag == null) {
			map.remove(rank)
		} else {
			map[rank] = PodiumSlotOverride(mangaId = mangaId, customTag = cleanTag)
		}
		persist(current.copy(podiumOverrides = map))
	}

	fun resetPodium() {
		val current = _overrides.value
		if (current.podiumOverrides.isEmpty()) return
		persist(current.copy(podiumOverrides = emptyMap()))
	}

	fun clearAllOverrides() {
		persist(ShowcaseOverrides())
	}

	private fun persist(updated: ShowcaseOverrides) {
		if (_overrides.value == updated) return
		prefs.edit {
			putString(KEY_PINNED_MANGA, updated.pinnedMangaIds.toJsonArrayString())
			putString(KEY_PINNED_NOVELS, updated.pinnedNovelIds.toJsonArrayString())
			putString(KEY_PINNED_DOUJINS, updated.pinnedDoujinIds.toJsonArrayString())
			putString(KEY_PINNED_AUTHORS, JSONArray(updated.pinnedAuthors.toList()).toString())
			putString(KEY_PODIUM_OVERRIDES, updated.podiumOverrides.toJsonObjectString())
		}
		_overrides.value = updated
	}

	private fun load(): ShowcaseOverrides = ShowcaseOverrides(
		pinnedMangaIds = parseLongSet(prefs.getString(KEY_PINNED_MANGA, null)),
		pinnedNovelIds = parseLongSet(prefs.getString(KEY_PINNED_NOVELS, null)),
		pinnedDoujinIds = parseLongSet(prefs.getString(KEY_PINNED_DOUJINS, null)),
		pinnedAuthors = parseStringSet(prefs.getString(KEY_PINNED_AUTHORS, null)),
		podiumOverrides = parsePodiumOverrides(prefs.getString(KEY_PODIUM_OVERRIDES, null)),
	)

	private fun <T> Set<T>.toggle(value: T): Set<T> =
		if (value in this) this - value else this + value

	private fun Set<Long>.toJsonArrayString(): String {
		val arr = JSONArray()
		forEach { arr.put(it) }
		return arr.toString()
	}

	private fun Map<Int, PodiumSlotOverride>.toJsonObjectString(): String {
		val root = JSONObject()
		for ((rank, entry) in this) {
			val obj = JSONObject()
			if (entry.mangaId != null) obj.put("mangaId", entry.mangaId)
			if (entry.customTag != null) obj.put("customTag", entry.customTag)
			root.put(rank.toString(), obj)
		}
		return root.toString()
	}

	private fun parseLongSet(raw: String?): Set<Long> {
		if (raw.isNullOrBlank()) return emptySet()
		return runCatching {
			val arr = JSONArray(raw)
			buildSet {
				for (i in 0 until arr.length()) {
					add(arr.getLong(i))
				}
			}
		}.getOrDefault(emptySet())
	}

	private fun parseStringSet(raw: String?): Set<String> {
		if (raw.isNullOrBlank()) return emptySet()
		return runCatching {
			val arr = JSONArray(raw)
			buildSet {
				for (i in 0 until arr.length()) {
					val value = arr.optString(i).trim()
					if (value.isNotEmpty()) add(value)
				}
			}
		}.getOrDefault(emptySet())
	}

	private fun parsePodiumOverrides(raw: String?): Map<Int, PodiumSlotOverride> {
		if (raw.isNullOrBlank()) return emptyMap()
		return runCatching {
			val root = JSONObject(raw)
			buildMap {
				for (rank in 1..3) {
					val obj = root.optJSONObject(rank.toString()) ?: continue
					val mangaId = if (obj.has("mangaId") && !obj.isNull("mangaId")) obj.optLong("mangaId") else null
					val customTag = obj.optString("customTag").trim().takeIf { it.isNotEmpty() }
					if (mangaId != null || customTag != null) {
						put(rank, PodiumSlotOverride(mangaId = mangaId, customTag = customTag))
					}
				}
			}
		}.getOrDefault(emptyMap())
	}

	private companion object {
		const val PREFS_NAME = "home_showcase_prefs"
		const val KEY_PINNED_MANGA = "pinned_manga_ids"
		const val KEY_PINNED_NOVELS = "pinned_novel_ids"
		const val KEY_PINNED_DOUJINS = "pinned_doujin_ids"
		const val KEY_PINNED_AUTHORS = "pinned_authors"
		const val KEY_PODIUM_OVERRIDES = "podium_overrides"
		const val MAX_TAG_LENGTH = 28
	}
}
