package org.koitharu.kotatsu.discovery.data

import org.koitharu.kotatsu.core.db.entity.TagEntity
import org.koitharu.kotatsu.parsers.model.MangaSource
import java.util.Locale

internal object DoujinClassifier {

	private val DOUJIN_SOURCE_KEYWORDS = listOf(
		"hitomi",
		"nhentai",
		"imhentai",
		"hentai",
		"doujin",
		"doujins",
		"asmhentai",
		"hentaiera",
		"hentairead",
		"hentainexus",
		"2read",
		"ehentai",
		"e-hentai",
		"exhentai",
		"tsumino",
		"hentaifox",
		"pururin",
		"fakku",
	)

	fun isDoujinOrOneShot(
		source: MangaSource?,
		title: String,
		tags: Collection<TagEntity>,
		chapterCount: Int,
	): Boolean {
		if (isDoujinSource(source)) return true
		if (tags.any { matchesDoujinOrOneShot(it.title) || matchesDoujinOrOneShot(it.key) }) return true
		if (hasDoujinTitleMarker(title)) return true
		return chapterCount == 1
	}

	fun isDoujinSource(source: MangaSource?): Boolean {
		if (source == null) return false
		val name = source.name.lowercase(Locale.ROOT)
		val rawString = source.toString().lowercase(Locale.ROOT)
		return DOUJIN_SOURCE_KEYWORDS.any { keyword ->
			name.contains(keyword) || rawString.contains(keyword)
		}
	}

	private fun hasDoujinTitleMarker(title: String): Boolean {
		val lower = title.lowercase(Locale.ROOT)
		return lower.contains("[doujin") ||
			lower.contains("(doujin") ||
			lower.contains("[one-shot") ||
			lower.contains("(one-shot") ||
			lower.contains("[oneshot") ||
			lower.contains("(oneshot")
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
}
