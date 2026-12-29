package org.koitharu.kotatsu.core.prefs

import androidx.annotation.StringRes
import org.koitharu.kotatsu.R

internal enum class MangaDetailsVisualStyle(val id: String, @StringRes val title: Int) {
	CLASSIC("classic", R.string.manga_details_style_classic),
	SIGNATURE("signature", R.string.manga_details_style_signature),
	AURORA("aurora", R.string.manga_details_style_aurora),
	OBSIDIAN("obsidian", R.string.manga_details_style_obsidian),
	MANGA_INK("manga_ink", R.string.manga_details_style_manga_ink),
	ROYAL("royal", R.string.manga_details_style_royal);

	companion object {
		fun fromStoredValue(value: Any?): MangaDetailsVisualStyle = entries.firstOrNull { it.id == value } ?: CLASSIC
	}
}

internal fun MangaDetailsVisualStyle.forContent(isNormal: Boolean, isManga: Boolean): MangaDetailsVisualStyle =
	if (isNormal && isManga) this else MangaDetailsVisualStyle.CLASSIC
