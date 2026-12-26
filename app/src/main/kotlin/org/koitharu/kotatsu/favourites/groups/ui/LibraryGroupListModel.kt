package org.koitharu.kotatsu.favourites.groups.ui

import org.koitharu.kotatsu.core.model.MangaSource as resolveMangaSource
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroup
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.parsers.model.MangaSource

interface LibraryGroupUiModel : ListModel {
	val group: LibraryGroup
	val isPinned: Boolean

	val id: Long
		get() = group.id

	val title: String
		get() = group.title

	val memberCount: Int
		get() = group.members.size

	val coverUrl: String?
		get() = group.coverUrl?.takeIf { it.isNotBlank() }
			?: group.autoCoverUrl?.takeIf { it.isNotBlank() }
			?: group.members.firstOrNull()?.displayCoverUrl

	val coverSource: MangaSource?
		get() {
			if (coverUrl == null) return null
			val manual = group.coverUrl?.takeIf { it.isNotBlank() }
			if (manual != null) {
				return group.members.firstOrNull {
					!it.displayCoverUrl.isNullOrBlank() && it.displayCoverUrl == manual
				}?.let { resolveMangaSource(it.source) }
			}
			val autoSource = group.autoCoverSource
			if (autoSource != null) return resolveMangaSource(autoSource)
			return group.members.firstOrNull()?.let { resolveMangaSource(it.source) }
		}

	val fallbackCoverSource: MangaSource
		get() = resolveMangaSource(group.autoCoverSource ?: group.members.first().source)
}

data class LibraryGroupListModel(
	override val group: LibraryGroup,
	override val isPinned: Boolean = false,
) : LibraryGroupUiModel {

	override fun areItemsTheSame(other: ListModel): Boolean =
		other is LibraryGroupListModel && other.group.id == group.id
}

data class LibraryGroupGridModel(
	override val group: LibraryGroup,
	override val isPinned: Boolean = false,
	val counter: Int = 0,
) : LibraryGroupUiModel {

	override fun areItemsTheSame(other: ListModel): Boolean =
		other is LibraryGroupGridModel && other.group.id == group.id
}
