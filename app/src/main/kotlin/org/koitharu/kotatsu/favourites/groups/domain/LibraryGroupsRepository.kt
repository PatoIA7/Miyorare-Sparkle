package org.koitharu.kotatsu.favourites.groups.domain

import androidx.room.withTransaction
import dagger.Reusable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.core.model.isLocal
import org.koitharu.kotatsu.core.model.isNovelContentPath
import org.koitharu.kotatsu.core.model.isNovelContentSource
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.favourites.groups.data.LibraryGroupCategoryEntity
import org.koitharu.kotatsu.favourites.groups.data.LibraryGroupChapterOverridesStore
import org.koitharu.kotatsu.favourites.groups.data.LibraryGroupEntity
import org.koitharu.kotatsu.favourites.groups.data.LibraryGroupMemberDisplay
import org.koitharu.kotatsu.favourites.groups.data.LibraryGroupMemberEntity
import org.koitharu.kotatsu.favourites.groups.data.LibraryGroupTimelineItemEntity
import javax.inject.Inject

data class LibraryGroupMember(
	val mangaId: Long,
	val position: Int,
	val displayTitle: String,
	val displayCoverUrl: String?,
	val isNsfw: Boolean,
	val contentRating: String?,
	val source: String,
)

data class LibraryGroupTimelineItem(
	val mangaId: Long,
	val chapterId: Long,
	val position: Int,
)

data class LibraryGroup(
	val id: Long,
	val title: String,
	val coverUrl: String?,
	val members: List<LibraryGroupMember>,
	val createdAt: Long,
	val categoryIds: Set<Long> = emptySet(),
	val space: FavouriteSpace = FavouriteSpace.NORMAL,
	val alternativeTitle: String? = null,
	val author: String? = null,
	val artist: String? = null,
	val description: String? = null,
	val metadataSource: Int? = null,
	val metadataTargetId: Long? = null,
	val autoCoverUrl: String? = null,
	val autoCoverSource: String? = null,
) {
	val memberIds: List<Long>
		get() = members.map { it.mangaId }

	val containsNsfw: Boolean
		get() = members.any { it.isNsfw || it.contentRating.equals("ADULT", ignoreCase = true) }
}

data class LibraryGroupAddResult(
	val addedCount: Int,
	val movedCount: Int,
	val dissolvedGroupCount: Int,
)

@Reusable
class LibraryGroupsRepository @Inject constructor(
	private val db: MangaDatabase,
	private val chapterOverridesStore: LibraryGroupChapterOverridesStore,
) {

	private val dao
		get() = db.getLibraryGroupsDao()

	fun observeGroups(space: FavouriteSpace = FavouriteSpace.NORMAL): Flow<List<LibraryGroup>> = combine(
		dao.observeGroups(space.dbValue),
		dao.observeMemberDisplays(space.dbValue),
		dao.observeCategories(space.dbValue),
		dao.observeTimelines(space.dbValue),
		chapterOverridesStore.overridesVersion,
	) { groups, members, categories, timelines, _ ->
		val membersByGroup = members.groupBy { it.groupId }
		val categoriesByGroup = categories.groupBy { it.groupId }
		val timelinesByGroup = timelines.groupBy { it.groupId }
		groups.mapNotNull { group ->
			val groupMembers = membersByGroup[group.groupId].orEmpty()
			val categoryIds = categoriesByGroup[group.groupId]
				.orEmpty()
				.mapTo(LinkedHashSet()) { it.categoryId }
			val memberById = groupMembers.associateBy { it.mangaId }
			val excluded = chapterOverridesStore.getExcludedChapters(group.groupId, space.dbValue)
			val firstVisibleMember = timelinesByGroup[group.groupId]
				.orEmpty()
				.firstOrNull { item ->
					(item.mangaId to item.chapterId) !in excluded && item.mangaId in memberById
				}
				?.let { memberById[it.mangaId] }
			group.toDomain(
				members = groupMembers,
				categoryIds = categoryIds,
				autoCoverUrl = firstVisibleMember?.displayCoverUrl,
				autoCoverSource = firstVisibleMember?.source,
			).takeIf { it.members.size >= 2 }
		}
	}.distinctUntilChanged()

	fun observeActiveChapterCounts(space: FavouriteSpace = FavouriteSpace.NORMAL): Flow<Map<Long, Int>> = combine(
		dao.observeGroupChapterKeys(space.dbValue),
		chapterOverridesStore.overridesVersion,
	) { keys, _ ->
		if (keys.isEmpty()) return@combine emptyMap()
		keys.groupBy { it.groupId }.mapValues { (groupId, groupKeys) ->
			val excluded = chapterOverridesStore.getExcludedChapters(groupId, space.dbValue)
			if (excluded.isEmpty()) {
				groupKeys.size
			} else {
				groupKeys.count { (it.mangaId to it.chapterId) !in excluded }
			}
		}
	}.distinctUntilChanged()

	fun observeTimeline(
		groupId: Long,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	): Flow<List<LibraryGroupTimelineItem>> = dao.observeTimeline(groupId)
		.map { items ->
			if (dao.findGroup(groupId)?.space != space.dbValue) emptyList() else items.map { it.toDomain() }
		}
		.distinctUntilChanged()

	suspend fun getGroup(
		groupId: Long,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	): LibraryGroup? = db.withTransaction {
		val group = dao.findGroup(groupId)?.takeIf { it.space == space.dbValue } ?: return@withTransaction null
		val categoryIds = dao.findCategories(groupId).mapTo(LinkedHashSet()) { it.categoryId }
		val members = dao.findMemberDisplays(groupId, space.dbValue)
		val memberById = members.associateBy { it.mangaId }
		val excluded = chapterOverridesStore.getExcludedChapters(groupId, space.dbValue)
		val firstVisibleMember = dao.findTimeline(groupId)
			.firstOrNull { item ->
				(item.mangaId to item.chapterId) !in excluded && item.mangaId in memberById
			}
			?.let { memberById[it.mangaId] }
		group.toDomain(
			members = members,
			categoryIds = categoryIds,
			autoCoverUrl = firstVisibleMember?.displayCoverUrl,
			autoCoverSource = firstVisibleMember?.source,
		).takeIf { it.members.size >= 2 }
	}

	suspend fun getTimeline(
		groupId: Long,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	): List<LibraryGroupTimelineItem> = db.withTransaction {
		requireGroupLocked(groupId, space)
		dao.findTimeline(groupId).map { it.toDomain() }
	}

	suspend fun ensureTimelineInitialized(
		groupId: Long,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	): List<LibraryGroupTimelineItem> = db.withTransaction {
		requireGroupLocked(groupId, space)
		ensureDefaultTimelineLocked(groupId)
	}

	suspend fun syncTimelineWithMembers(
		groupId: Long,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	): List<LibraryGroupTimelineItem> = db.withTransaction {
		requireGroupLocked(groupId, space)
		syncTimelineWithMembersLocked(groupId)
	}

	suspend fun createGroup(
		title: String,
		mangaIds: Collection<Long>,
		coverUrl: String? = null,
		categoryIds: Collection<Long> = emptyList(),
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	): Long = db.withTransaction {
		val normalizedTitle = title.trim()
		require(normalizedTitle.isNotEmpty()) { "Group title cannot be empty" }
		val uniqueIds = LinkedHashSet(mangaIds).toList()
		require(uniqueIds.size >= 2) { "A library group needs at least two manga" }
		val normalizedCategoryIds = validateCategoryIdsLocked(categoryIds, space)
		val alreadyGrouped = dao.findMembersByMangaIds(uniqueIds, space.dbValue)
		require(alreadyGrouped.isEmpty()) { "A manga can belong to only one library group in this library space" }
		for (mangaId in uniqueIds) validateMemberLocked(mangaId, space)
		val groupId = dao.insertGroup(
			LibraryGroupEntity(
				title = normalizedTitle,
				coverUrl = coverUrl.normalizeOptionalText(),
				createdAt = System.currentTimeMillis(),
				space = space.dbValue,
			),
		)
		dao.insertMembers(uniqueIds.mapIndexed { index, mangaId ->
			LibraryGroupMemberEntity(groupId = groupId, mangaId = mangaId, position = index)
		})
		if (normalizedCategoryIds.isNotEmpty()) {
			dao.insertCategories(normalizedCategoryIds.map { LibraryGroupCategoryEntity(groupId, it) })
		}
		ensureDefaultTimelineLocked(groupId)
		groupId
	}

	suspend fun addMembers(
		groupId: Long,
		mangaIds: Collection<Long>,
		moveFromExistingGroups: Boolean = false,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	): LibraryGroupAddResult = db.withTransaction {
		requireGroupLocked(groupId, space)
		val requestedIds = LinkedHashSet(mangaIds).toList()
		if (requestedIds.isEmpty()) return@withTransaction LibraryGroupAddResult(0, 0, 0)
		val targetMemberIds = dao.findMembers(groupId).mapTo(HashSet()) { it.mangaId }
		val idsToAdd = requestedIds.filterNot { it in targetMemberIds }
		if (idsToAdd.isEmpty()) return@withTransaction LibraryGroupAddResult(0, 0, 0)
		for (mangaId in idsToAdd) validateMemberLocked(mangaId, space)
		val conflicts = dao.findMembersByMangaIds(idsToAdd, space.dbValue).filter { it.groupId != groupId }
		require(moveFromExistingGroups || conflicts.isEmpty()) {
			"One or more selected manga already belong to another library group"
		}
		val sourceGroupIds = conflicts.mapTo(LinkedHashSet()) { it.groupId }
		if (moveFromExistingGroups) {
			for (member in conflicts) dao.deleteMember(member.groupId, member.mangaId)
		}
		val startPosition = dao.countMembers(groupId)
		dao.insertMembers(idsToAdd.mapIndexed { index, mangaId ->
			LibraryGroupMemberEntity(groupId = groupId, mangaId = mangaId, position = startPosition + index)
		})
		var dissolvedGroupCount = 0
		if (moveFromExistingGroups) {
			for (sourceGroupId in sourceGroupIds) {
				if (dao.countMembers(sourceGroupId) < 2) {
					dao.deleteGroup(sourceGroupId)
					dissolvedGroupCount++
				} else {
					normalizePositionsLocked(sourceGroupId)
					syncTimelineWithMembersLocked(sourceGroupId)
				}
			}
		}
		syncTimelineWithMembersLocked(groupId)
		LibraryGroupAddResult(idsToAdd.size, conflicts.size, dissolvedGroupCount)
	}

	suspend fun updateGroup(
		groupId: Long,
		title: String,
		coverUrl: String?,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	) = db.withTransaction {
		requireGroupLocked(groupId, space)
		val normalizedTitle = title.trim()
		require(normalizedTitle.isNotEmpty()) { "Group title cannot be empty" }
		dao.updateGroup(groupId, normalizedTitle, coverUrl.normalizeOptionalText())
	}

	suspend fun updateMetadata(
		groupId: Long,
		title: String,
		coverUrl: String?,
		alternativeTitle: String?,
		author: String?,
		artist: String?,
		description: String?,
		metadataSource: Int?,
		metadataTargetId: Long?,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	) = db.withTransaction {
		requireGroupLocked(groupId, space)
		val normalizedTitle = title.trim()
		require(normalizedTitle.isNotEmpty()) { "Group title cannot be empty" }
		val updated = db.getLibraryGroupMetadataDao().update(
			groupId = groupId,
			space = space.dbValue,
			title = normalizedTitle,
			coverUrl = coverUrl.normalizeOptionalText(),
			alternativeTitle = alternativeTitle.normalizeOptionalText(),
			author = author.normalizeOptionalText(),
			artist = artist.normalizeOptionalText(),
			description = description.normalizeOptionalText(),
			metadataSource = metadataSource,
			metadataTargetId = metadataTargetId,
		)
		require(updated == 1) { "Unable to update library group metadata" }
	}

	suspend fun replaceCategories(
		groupId: Long,
		categoryIds: Collection<Long>,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	) = db.withTransaction {
		requireGroupLocked(groupId, space)
		val normalized = validateCategoryIdsLocked(categoryIds, space)
		dao.deleteCategories(groupId)
		if (normalized.isNotEmpty()) dao.insertCategories(normalized.map { LibraryGroupCategoryEntity(groupId, it) })
	}

	suspend fun replaceTimeline(
		groupId: Long,
		orderedItems: List<LibraryGroupTimelineItem>,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	) = db.withTransaction {
		require(groupId != 0L) { "Missing library group id" }
		requireGroupLocked(groupId, space)
		val memberIds = dao.findMembers(groupId).mapTo(HashSet<Long>()) { it.mangaId }
		val uniqueKeys = HashSet<Pair<Long, Long>>()
		orderedItems.forEach { item ->
			require(item.mangaId in memberIds) { "Timeline chapter belongs to a manga outside this group" }
			require(uniqueKeys.add(item.mangaId to item.chapterId)) { "Timeline contains a duplicate chapter" }
		}
		dao.deleteTimeline(groupId)
		if (orderedItems.isNotEmpty()) {
			dao.insertTimeline(orderedItems.mapIndexed { index, item ->
				LibraryGroupTimelineItemEntity(groupId, item.mangaId, item.chapterId, index)
			})
		}
	}

	suspend fun removeMember(
		groupId: Long,
		mangaId: Long,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	) = db.withTransaction {
		requireGroupLocked(groupId, space)
		dao.deleteMember(groupId, mangaId)
		if (dao.countMembers(groupId) < 2) {
			dao.deleteGroup(groupId)
		} else {
			normalizePositionsLocked(groupId)
			syncTimelineWithMembersLocked(groupId)
		}
	}

	suspend fun deleteGroup(
		groupId: Long,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	) = db.withTransaction {
		requireGroupLocked(groupId, space)
		dao.deleteGroup(groupId)
	}

	suspend fun reorder(
		groupId: Long,
		orderedMangaIds: List<Long>,
		space: FavouriteSpace = FavouriteSpace.NORMAL,
	) = db.withTransaction {
		requireGroupLocked(groupId, space)
		val currentIds = dao.findMembers(groupId).map { it.mangaId }
		require(orderedMangaIds.size == currentIds.size && orderedMangaIds.toSet() == currentIds.toSet()) {
			"Reorder must contain every group member exactly once"
		}
		orderedMangaIds.forEachIndexed { index, mangaId -> dao.updateMemberPosition(groupId, mangaId, index) }
		ensureDefaultTimelineLocked(groupId)
	}

	private suspend fun ensureDefaultTimelineLocked(groupId: Long): List<LibraryGroupTimelineItem> {
		val existing = dao.findTimeline(groupId)
		if (existing.isNotEmpty()) return existing.map { it.toDomain() }
		return rebuildDefaultTimelineLocked(groupId)
	}

	private suspend fun syncTimelineWithMembersLocked(groupId: Long): List<LibraryGroupTimelineItem> {
		val members = dao.findMembers(groupId)
		if (members.isEmpty()) {
			dao.deleteTimeline(groupId)
			return emptyList()
		}
		val memberIds = members.map { it.mangaId }
		val memberIdSet = memberIds.toHashSet()
		val existing = dao.findTimeline(groupId)
		if (existing.isEmpty()) {
			return rebuildDefaultTimelineLocked(groupId)
		}
		val chaptersByManga = db.getChaptersDao().findAll(memberIds).groupBy { it.mangaId }
		val ordered = ArrayList<Pair<Long, Long>>()
		val seen = HashSet<Pair<Long, Long>>()
		var changed = false
		for (item in existing) {
			if (item.mangaId !in memberIdSet) {
				changed = true
				continue
			}
			val key = item.mangaId to item.chapterId
			if (seen.add(key)) {
				ordered += key
			} else {
				changed = true
			}
		}
		for (member in members) {
			val chapters = chaptersByManga[member.mangaId].orEmpty()
			for (chapter in chapters) {
				val key = member.mangaId to chapter.chapterId
				if (seen.add(key)) {
					ordered += key
					changed = true
				}
			}
		}
		if (!changed) return existing.map { it.toDomain() }
		val entities = ordered.mapIndexed { index, (mangaId, chapterId) ->
			LibraryGroupTimelineItemEntity(groupId, mangaId, chapterId, index)
		}
		dao.deleteTimeline(groupId)
		if (entities.isNotEmpty()) {
			dao.insertTimeline(entities)
		}
		return entities.map { it.toDomain() }
	}

	private suspend fun rebuildDefaultTimelineLocked(groupId: Long): List<LibraryGroupTimelineItem> {
		val members = dao.findMembers(groupId)
		if (members.isEmpty()) return emptyList()
		val memberIds = members.map { it.mangaId }
		val chaptersByManga = db.getChaptersDao().findAll(memberIds).groupBy { it.mangaId }
		val entities = ArrayList<LibraryGroupTimelineItemEntity>()
		val seen = HashSet<Pair<Long, Long>>()
		for (member in members) {
			val chapters = chaptersByManga[member.mangaId].orEmpty()
			for (chapter in chapters) {
				val key = member.mangaId to chapter.chapterId
				if (seen.add(key)) {
					entities += LibraryGroupTimelineItemEntity(groupId, member.mangaId, chapter.chapterId, entities.size)
				}
			}
		}
		if (entities.isNotEmpty()) {
			dao.deleteTimeline(groupId)
			dao.insertTimeline(entities)
		}
		return entities.map { it.toDomain() }
	}

	suspend fun repairInvalidGroups(space: FavouriteSpace = FavouriteSpace.NORMAL) = db.withTransaction {
		dao.deleteMembersNotInLibrary(space.dbValue)
		dao.deleteCategoriesNotInLibrary(space.dbValue)
		dao.deleteInvalidGroups(space.dbValue)
	}

	private suspend fun validateCategoryIdsLocked(
		categoryIds: Collection<Long>,
		space: FavouriteSpace,
	): List<Long> {
		val normalized = LinkedHashSet(categoryIds.filter { it > 0L }).toList()
		if (normalized.isEmpty()) return emptyList()
		val active = db.getFavouriteCategoriesDao().findAllInSpace(space.dbValue).mapTo(HashSet()) { it.categoryId.toLong() }
		require(normalized.all { it in active }) { "One or more library group categories are unavailable" }
		return normalized
	}

	private suspend fun validateMemberLocked(mangaId: Long, space: FavouriteSpace) {
		require(isFavouriteLocked(mangaId, space)) { "Only manga currently in this library space can be grouped" }
		val manga = db.getMangaDao().find(mangaId)?.manga
		requireNotNull(manga) { "Manga $mangaId is missing from the library database" }
		val source = MangaSource(manga.source)
		val isNovel = source.isNovelContentSource || (source.isLocal && manga.url.isNovelContentPath())
		require(!isNovel) { "Novel entries are not supported by Advanced Library Groups yet" }
	}

	private suspend fun isFavouriteLocked(mangaId: Long, space: FavouriteSpace): Boolean = when (space) {
		FavouriteSpace.NORMAL -> db.getFavouritesDao().findCategoriesCount(mangaId) > 0
		FavouriteSpace.PRIVATE -> db.getPrivateFavouritesDao().findCategoriesCount(mangaId) > 0
	}

	private suspend fun requireGroupLocked(groupId: Long, space: FavouriteSpace): LibraryGroupEntity =
		requireNotNull(dao.findGroup(groupId)?.takeIf { it.space == space.dbValue }) {
			"Library group is no longer available in this library space"
		}

	private suspend fun normalizePositionsLocked(groupId: Long) {
		dao.findMembers(groupId).forEachIndexed { index, member ->
			if (member.position != index) dao.updateMemberPosition(groupId, member.mangaId, index)
		}
	}

	private fun LibraryGroupEntity.toDomain(
		members: List<LibraryGroupMemberDisplay>,
		categoryIds: Set<Long>,
		autoCoverUrl: String? = null,
		autoCoverSource: String? = null,
	) = LibraryGroup(
		id = groupId,
		title = title,
		coverUrl = coverUrl,
		members = members.sortedWith(compareBy<LibraryGroupMemberDisplay> { it.position }.thenBy { it.mangaId }).map { member ->
			LibraryGroupMember(
				mangaId = member.mangaId,
				position = member.position,
				displayTitle = member.displayTitle,
				displayCoverUrl = member.displayCoverUrl,
				isNsfw = member.isNsfw,
				contentRating = member.contentRating,
				source = member.source,
			)
		},
		createdAt = createdAt,
		categoryIds = categoryIds,
		space = FavouriteSpace.fromDb(space),
		alternativeTitle = alternativeTitle,
		author = author,
		artist = artist,
		description = description,
		metadataSource = metadataSource,
		metadataTargetId = metadataTargetId,
		autoCoverUrl = autoCoverUrl,
		autoCoverSource = autoCoverSource,
	)

	private fun LibraryGroupTimelineItemEntity.toDomain() = LibraryGroupTimelineItem(
		mangaId = mangaId,
		chapterId = chapterId,
		position = position,
	)

	private fun String?.normalizeOptionalText(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
