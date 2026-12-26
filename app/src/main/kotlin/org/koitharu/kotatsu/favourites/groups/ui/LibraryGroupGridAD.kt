package org.koitharu.kotatsu.favourites.groups.ui

import android.content.Intent
import android.view.View
import androidx.core.view.isVisible
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.databinding.ItemLibraryGroupGridBinding
import org.koitharu.kotatsu.favourites.data.EXTRA_FAVOURITE_SPACE
import org.koitharu.kotatsu.favourites.groups.domain.LibraryGroup
import org.koitharu.kotatsu.favourites.ui.FavouritesActivity
import org.koitharu.kotatsu.image.ui.CoverImageView
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.size.ItemSizeResolver

internal fun libraryGroupGridAD(
	sizeResolver: ItemSizeResolver,
	onManage: (LibraryGroup, View) -> Unit,
	onLongClick: (LibraryGroup, View) -> Boolean,
	covers: LibraryGroupCoverActions,
) = adapterDelegateViewBinding<LibraryGroupGridModel, ListModel, ItemLibraryGroupGridBinding>(
	{ inflater, parent -> ItemLibraryGroupGridBinding.inflate(inflater, parent, false) },
) {
	sizeResolver.attachToView(itemView, binding.textViewTitle, null)
	itemView.setOnClickListener { view ->
		view.context.startActivity(
			Intent(view.context, FavouritesActivity::class.java)
				.putExtra(FavouritesActivity.EXTRA_LIBRARY_GROUP_ID, item.group.id)
				.putExtra(EXTRA_FAVOURITE_SPACE, item.group.space.dbValue),
		)
	}
	itemView.setOnLongClickListener { view -> onLongClick(item.group, view) }
	binding.imageViewMore.setOnClickListener { view -> onManage(item.group, view) }

	val collageViews: List<CoverImageView> = listOf(
		binding.imageViewCover1,
		binding.imageViewCover2,
		binding.imageViewCover3,
		binding.imageViewCover4,
	)

	bind {
		binding.textViewTitle.text = item.title
		binding.textViewSubtitle.text = context.resources.getQuantityString(
			R.plurals.library_group_members,
			item.memberCount,
			item.memberCount,
		)
		binding.imageViewPin.isVisible = item.isPinned

		binding.layoutCollage.isVisible = false
		val coverUrl = item.coverUrl
		binding.imageViewCustom.isVisible = coverUrl != null
		if (coverUrl != null) {
			if (item.group.coverUrl != null || item.group.members.isEmpty()) {
				binding.imageViewCustom.setImageAsync(coverUrl, manga = null)
			} else {
				binding.imageViewCustom.setImageAsync(coverUrl, item.fallbackCoverSource)
			}
		} else {
			binding.imageViewCustom.disposeImage()
		}
	}
}
