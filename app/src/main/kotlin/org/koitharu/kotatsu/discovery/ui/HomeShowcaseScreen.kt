package org.koitharu.kotatsu.discovery.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import org.koitharu.kotatsu.discovery.domain.HomeShowcaseState
import org.koitharu.kotatsu.discovery.domain.PodiumEntry
import org.koitharu.kotatsu.discovery.domain.ShowcaseAuthorItem
import org.koitharu.kotatsu.discovery.domain.ShowcaseFormat
import org.koitharu.kotatsu.discovery.domain.ShowcaseResolvedRating
import org.koitharu.kotatsu.discovery.domain.ShowcaseWorkItem
import org.koitharu.kotatsu.parsers.model.Manga

private val SHOWCASE_BOTTOM_CLEARANCE = 108.dp
private const val SHOWCASE_PAGE_SIZE = 10
private const val SHOWCASE_EMPTY_COPY = "No read titles yet · Start reading to populate your showcase"
private val GOLD_ACCENT = Color(0xFFFFC845)
private val SILVER_ACCENT = Color(0xFFC8D0DA)
private val BRONZE_ACCENT = Color(0xFFDF9B68)

private enum class ShowcaseSeeAllType(val title: String) {
	MANGA("Featured Manga"),
	NOVELS("Featured Novels"),
	DOUJINS("Featured Doujins & One-shots"),
	AUTHORS("Favorite Authors"),
}

private enum class ShowcaseEditCategory(val label: String) {
	MANGA("Manga"),
	NOVELS("Novels"),
	DOUJINS("Doujins"),
	AUTHORS("Authors"),
}

@Composable
private fun Modifier.showcaseSurface(
	shape: Shape = RoundedCornerShape(22.dp),
	baseColor: Color = MaterialTheme.colorScheme.surfaceContainer,
	accent: Color = MaterialTheme.colorScheme.primary,
): Modifier {
	val config = LocalSurfaceStyleConfig.current
	val isAmoled = MaterialTheme.colorScheme.background.luminance() < 0.02f
	val resolvedBase = if (isAmoled) Color(0xFF121216) else baseColor
	return clip(shape).surfaceStyleFinish(
		config = config,
		baseColor = resolvedBase,
		shape = shape,
		hazeState = LocalHazeState.current,
		accent = accent,
	)
}

@Composable
fun HomeShowcaseScreen(
	state: HomeShowcaseState,
	imageLoader: ImageLoader,
	bottomInset: Dp,
	onMangaClick: (Manga) -> Unit,
	onTogglePinWork: (Long, ShowcaseFormat) -> Unit,
	onTogglePinAuthor: (String) -> Unit,
	onSetPodiumSlot: (Int, Long?, String?) -> Unit,
	onResetPodium: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	var showEditSheet by rememberSaveable { mutableStateOf(false) }
	var showPodiumSheet by rememberSaveable { mutableStateOf(false) }
	var initialPodiumRank by rememberSaveable { mutableIntStateOf(1) }
	var seeAllType by rememberSaveable { mutableStateOf<ShowcaseSeeAllType?>(null) }
	var selectedAuthorName by rememberSaveable { mutableStateOf<String?>(null) }

	Column(
		modifier = modifier
			.fillMaxSize()
			.verticalScroll(rememberScrollState())
			.padding(top = 8.dp, bottom = bottomInset + SHOWCASE_BOTTOM_CLEARANCE),
		verticalArrangement = Arrangement.spacedBy(20.dp),
	) {
		// Showcase header + Edit Showcase pill button
		ShowcaseHeader(
			onEditClick = { showEditSheet = true },
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp),
		)

		if (state.isLoading) {
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.height(220.dp),
				contentAlignment = Alignment.Center,
			) {
				CircularProgressIndicator(color = cs.onSurface)
			}
		} else if (state.isEmpty) {
			ShowcaseEmptyCard(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 16.dp),
			)
		} else {
			// Featured Manga carousel
			ShowcaseWorkCarousel(
				title = "Featured Manga",
				items = state.manga,
				showChapterCount = true,
				imageLoader = imageLoader,
				onSeeAll = { seeAllType = ShowcaseSeeAllType.MANGA },
				onMangaClick = onMangaClick,
			)

			// Featured Novels carousel
			ShowcaseWorkCarousel(
				title = "Featured Novels",
				items = state.novels,
				showChapterCount = true,
				imageLoader = imageLoader,
				onSeeAll = { seeAllType = ShowcaseSeeAllType.NOVELS },
				onMangaClick = onMangaClick,
			)

			// Featured Doujins & One-shots carousel
			ShowcaseWorkCarousel(
				title = "Featured Doujins & One-shots",
				items = state.doujinsAndOneShots,
				showChapterCount = false,
				imageLoader = imageLoader,
				onSeeAll = { seeAllType = ShowcaseSeeAllType.DOUJINS },
				onMangaClick = onMangaClick,
			)

			// Favorite Authors carousel
			ShowcaseAuthorsCarousel(
				authors = state.authors,
				imageLoader = imageLoader,
				onSeeAll = { seeAllType = ShowcaseSeeAllType.AUTHORS },
				onAuthorClick = { showEditSheet = true },
				onAuthorLongClick = { author -> selectedAuthorName = author.name },
			)

			// Podium / All-Time Top 3 centerpiece
			if (state.podium.isNotEmpty()) {
				ShowcasePodiumCard(
					entries = state.podium,
					imageLoader = imageLoader,
					onMangaClick = onMangaClick,
					onSlotLongPress = { rank ->
						initialPodiumRank = rank
						showPodiumSheet = true
					},
					onChangeTop3Click = {
						initialPodiumRank = 1
						showPodiumSheet = true
					},
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp),
				)
			}
		}
	}

	if (showEditSheet) {
		EditShowcaseSheet(
			state = state,
			imageLoader = imageLoader,
			onDismiss = { showEditSheet = false },
			onTogglePinWork = onTogglePinWork,
			onTogglePinAuthor = onTogglePinAuthor,
		)
	}

	if (showPodiumSheet) {
		ChangeTop3Sheet(
			state = state,
			initialRank = initialPodiumRank,
			imageLoader = imageLoader,
			onDismiss = { showPodiumSheet = false },
			onSaveSlot = onSetPodiumSlot,
			onResetAll = {
				onResetPodium()
				showPodiumSheet = false
			},
		)
	}

	seeAllType?.let { type ->
		ShowcaseSeeAllSheet(
			type = type,
			state = state,
			imageLoader = imageLoader,
			onDismiss = { seeAllType = null },
			onMangaClick = { manga ->
				seeAllType = null
				onMangaClick(manga)
			},
			onAuthorLongClick = { author ->
				selectedAuthorName = author.name
			},
		)
	}

	selectedAuthorName?.let { authorName ->
		val selectedAuthor = state.allAuthors.firstOrNull { it.name == authorName }
		if (selectedAuthor != null) {
			AuthorWorksBottomSheet(
				author = selectedAuthor,
				allWorks = state.allWorks,
				imageLoader = imageLoader,
				onDismiss = { selectedAuthorName = null },
				onMangaClick = { manga ->
					selectedAuthorName = null
					seeAllType = null
					onMangaClick(manga)
				},
			)
		}
	}
}

@Composable
private fun ShowcaseHeader(
	onEditClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Row(
		modifier = modifier,
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		Column(
			modifier = Modifier.weight(1f),
			verticalArrangement = Arrangement.spacedBy(3.dp),
		) {
			Text(
				text = "Showcase",
				style = MaterialTheme.typography.headlineSmall,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Text(
				text = "Your featured collection · Organize and display your favorite works",
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurface.copy(alpha = 0.78f),
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
			)
		}

		// Edit Showcase pill button
		val pillShape = RoundedCornerShape(50)
		Row(
			modifier = Modifier
				.showcaseSurface(shape = pillShape)
				.clickable(onClick = onEditClick)
				.padding(horizontal = 14.dp, vertical = 9.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			Icon(
				painter = painterResource(R.drawable.ic_edit),
				contentDescription = null,
				tint = cs.onSurface,
				modifier = Modifier.size(16.dp),
			)
			Text(
				text = "Edit Showcase",
				style = MaterialTheme.typography.labelLarge,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
				maxLines = 1,
			)
		}
	}
}

@Composable
private fun ShowcaseEmptyCard(modifier: Modifier = Modifier) {
	val cs = MaterialTheme.colorScheme
	Column(
		modifier = modifier
			.showcaseSurface(shape = RoundedCornerShape(24.dp))
			.padding(28.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		Icon(
			painter = painterResource(R.drawable.ic_trophy),
			contentDescription = null,
			tint = GOLD_ACCENT,
			modifier = Modifier.size(38.dp),
		)
		Text(
			text = "No read titles yet",
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			textAlign = TextAlign.Center,
		)
		Text(
			text = SHOWCASE_EMPTY_COPY,
			style = MaterialTheme.typography.bodyMedium,
			color = cs.onSurface.copy(alpha = 0.78f),
			textAlign = TextAlign.Center,
		)
	}
}

@Composable
private fun ShowcaseCategoryEmptyCard(modifier: Modifier = Modifier) {
	val cs = MaterialTheme.colorScheme
	Box(
		modifier = modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp)
			.showcaseSurface(shape = RoundedCornerShape(18.dp))
			.padding(horizontal = 18.dp, vertical = 20.dp),
		contentAlignment = Alignment.Center,
	) {
		Text(
			text = SHOWCASE_EMPTY_COPY,
			style = MaterialTheme.typography.bodySmall,
			color = cs.onSurface.copy(alpha = 0.78f),
			textAlign = TextAlign.Center,
		)
	}
}

@Composable
private fun ShowcaseSectionHeader(
	title: String,
	count: Int,
	onSeeAll: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Row(
		modifier = modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.SpaceBetween,
	) {
		Text(
			text = title,
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.weight(1f),
		)
		if (count > 0) {
			Row(
				modifier = Modifier
					.clip(RoundedCornerShape(50))
					.clickable(onClick = onSeeAll)
					.padding(horizontal = 8.dp, vertical = 4.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(2.dp),
			) {
				Text(
					text = "See all ($count)",
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurface.copy(alpha = 0.78f),
					maxLines = 1,
				)
				Icon(
					painter = painterResource(R.drawable.ic_chevron_right),
					contentDescription = null,
					tint = cs.onSurface.copy(alpha = 0.78f),
					modifier = Modifier.size(16.dp),
				)
			}
		}
	}
}

@Composable
private fun ShowcaseWorkCarousel(
	title: String,
	items: List<ShowcaseWorkItem>,
	showChapterCount: Boolean,
	imageLoader: ImageLoader,
	onSeeAll: () -> Unit,
	onMangaClick: (Manga) -> Unit,
) {
	Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
		ShowcaseSectionHeader(
			title = title,
			count = items.size,
			onSeeAll = onSeeAll,
		)
		if (items.isEmpty()) {
			ShowcaseCategoryEmptyCard()
		} else {
			LazyRow(
				contentPadding = PaddingValues(horizontal = 16.dp),
				horizontalArrangement = Arrangement.spacedBy(12.dp),
			) {
				items(items.take(SHOWCASE_PAGE_SIZE), key = { it.manga.id }) { item ->
					ShowcaseWorkCard(
						item = item,
						showChapterCount = showChapterCount,
						imageLoader = imageLoader,
						onClick = { onMangaClick(item.manga) },
						modifier = Modifier.width(122.dp),
					)
				}
			}
		}
	}
}

@Composable
private fun ShowcaseWorkCard(
	item: ShowcaseWorkItem,
	showChapterCount: Boolean,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val cardShape = RoundedCornerShape(16.dp)

	Column(
		modifier = modifier
			.clip(cardShape)
			.clickable(onClick = onClick),
		verticalArrangement = Arrangement.spacedBy(6.dp),
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.aspectRatio(0.70f)
				.showcaseSurface(shape = cardShape),
		) {
			AsyncImage(
				model = ImageRequest.Builder(context)
					.data(item.manga.coverUrl)
					.crossfade(true)
					.build(),
				imageLoader = imageLoader,
				contentDescription = item.manga.title,
				contentScale = ContentScale.Crop,
				modifier = Modifier
					.fillMaxSize()
					.clip(cardShape),
			)

			// Rating badge overlay (top-left)
			item.resolvedRating?.let { rating ->
				ShowcaseRatingBadge(
					rating = rating,
					modifier = Modifier
						.align(Alignment.TopStart)
						.padding(6.dp),
				)
			}

			// Pin indicator (top-right)
			if (item.isPinned) {
				Box(
					modifier = Modifier
						.align(Alignment.TopEnd)
						.padding(6.dp)
						.size(22.dp)
						.clip(CircleShape)
						.background(Color.Black.copy(alpha = 0.72f)),
					contentAlignment = Alignment.Center,
				) {
					Icon(
						painter = painterResource(R.drawable.ic_pin_small),
						contentDescription = "Pinned",
						tint = GOLD_ACCENT,
						modifier = Modifier.size(12.dp),
					)
				}
			}

			// Subtle bottom gradient for chapter count badge
			if (showChapterCount && item.chapterLabel != null) {
				Box(
					modifier = Modifier
						.align(Alignment.BottomCenter)
						.fillMaxWidth()
						.background(
							Brush.verticalGradient(
								colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
							),
						)
						.padding(horizontal = 7.dp, vertical = 5.dp),
				) {
					Text(
						text = item.chapterLabel.orEmpty(),
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.SemiBold,
						color = Color.White,
						maxLines = 1,
					)
				}
			}
		}

		Text(
			text = item.manga.title,
			style = MaterialTheme.typography.bodySmall,
			fontWeight = FontWeight.SemiBold,
			color = cs.onSurface,
			maxLines = 2,
			overflow = TextOverflow.Ellipsis,
			lineHeight = 16.sp,
		)
	}
}

@Composable
private fun ShowcaseRatingBadge(
	rating: ShowcaseResolvedRating,
	usePodiumFormat: Boolean = false,
	modifier: Modifier = Modifier,
) {
	val text = if (usePodiumFormat) rating.podiumText else rating.compactText
	Row(
		modifier = modifier
			.clip(RoundedCornerShape(8.dp))
			.background(Color.Black.copy(alpha = 0.78f))
			.border(0.75.dp, GOLD_ACCENT.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
			.padding(horizontal = 6.dp, vertical = 3.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(3.dp),
	) {
		Text(
			text = "★",
			fontSize = 10.sp,
			color = GOLD_ACCENT,
			fontWeight = FontWeight.Bold,
		)
		Text(
			text = text,
			style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
			fontWeight = FontWeight.Bold,
			color = Color.White,
			maxLines = 1,
		)
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShowcaseAuthorsCarousel(
	authors: List<ShowcaseAuthorItem>,
	imageLoader: ImageLoader,
	onSeeAll: () -> Unit,
	onAuthorClick: (ShowcaseAuthorItem) -> Unit,
	onAuthorLongClick: (ShowcaseAuthorItem) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current

	Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
		ShowcaseSectionHeader(
			title = "Favorite Authors",
			count = authors.size,
			onSeeAll = onSeeAll,
		)
		if (authors.isEmpty()) {
			ShowcaseCategoryEmptyCard()
		} else {
			LazyRow(
				contentPadding = PaddingValues(horizontal = 16.dp),
				horizontalArrangement = Arrangement.spacedBy(14.dp),
			) {
				items(authors.take(SHOWCASE_PAGE_SIZE), key = { it.name }) { author ->
					Column(
						modifier = Modifier
							.width(78.dp)
							.clip(RoundedCornerShape(14.dp))
							.combinedClickable(
								onClick = { onAuthorClick(author) },
								onLongClick = { onAuthorLongClick(author) },
							)
							.padding(vertical = 2.dp),
						horizontalAlignment = Alignment.CenterHorizontally,
						verticalArrangement = Arrangement.spacedBy(6.dp),
					) {
						Box(
							modifier = Modifier
								.size(64.dp)
								.showcaseSurface(shape = CircleShape)
								.then(
									if (author.isPinned) {
										Modifier.border(1.5.dp, GOLD_ACCENT, CircleShape)
									} else {
										Modifier
									},
								),
							contentAlignment = Alignment.Center,
						) {
							if (!author.avatarCoverUrl.isNullOrBlank()) {
								AsyncImage(
									model = ImageRequest.Builder(context)
										.data(author.avatarCoverUrl)
										.crossfade(true)
										.build(),
									imageLoader = imageLoader,
									contentDescription = author.name,
									contentScale = ContentScale.Crop,
									modifier = Modifier
										.fillMaxSize()
										.clip(CircleShape),
								)
							} else {
								Text(
									text = author.initial,
									style = MaterialTheme.typography.titleMedium,
									fontWeight = FontWeight.Bold,
									color = cs.onSurface,
								)
							}
						}
						Text(
							text = author.name,
							style = MaterialTheme.typography.labelSmall,
							fontWeight = FontWeight.Medium,
							color = cs.onSurface,
							textAlign = TextAlign.Center,
							maxLines = 2,
							overflow = TextOverflow.Ellipsis,
							lineHeight = 14.sp,
						)
					}
				}
			}
		}
	}
}

@Composable
private fun ShowcasePodiumCard(
	entries: List<PodiumEntry>,
	imageLoader: ImageLoader,
	onMangaClick: (Manga) -> Unit,
	onSlotLongPress: (Int) -> Unit,
	onChangeTop3Click: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val byRank = entries.associateBy { it.rank }
	val first = byRank[1]
	val second = byRank[2]
	val third = byRank[3]

	Column(
		modifier = modifier
			.showcaseSurface(shape = RoundedCornerShape(26.dp))
			.padding(horizontal = 16.dp, vertical = 20.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		// Header
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(4.dp),
		) {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Icon(
					painter = painterResource(R.drawable.ic_trophy),
					contentDescription = null,
					tint = GOLD_ACCENT,
					modifier = Modifier.size(20.dp),
				)
				Text(
					text = "Podium / All-Time Top 3",
					style = MaterialTheme.typography.titleMedium,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
					textAlign = TextAlign.Center,
				)
			}
			Text(
				text = "Your definitive works",
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurface.copy(alpha = 0.78f),
				textAlign = TextAlign.Center,
			)
		}

		// 3-step visual podium: #2 (left) · #1 (center elevated) · #3 (right)
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(10.dp),
			verticalAlignment = Alignment.Bottom,
		) {
			// Left slot: #2
			Box(
				modifier = Modifier
					.weight(1f)
					.padding(top = 24.dp),
				contentAlignment = Alignment.BottomCenter,
			) {
				if (second != null) {
					PodiumSlotColumn(
						entry = second,
						accent = SILVER_ACCENT,
						isCenter = false,
						imageLoader = imageLoader,
						onClick = { onMangaClick(second.item.manga) },
					)
				}
			}

			// Center elevated slot: #1
			Box(
				modifier = Modifier.weight(1.18f),
				contentAlignment = Alignment.BottomCenter,
			) {
				if (first != null) {
					PodiumSlotColumn(
						entry = first,
						accent = GOLD_ACCENT,
						isCenter = true,
						imageLoader = imageLoader,
						onClick = { onMangaClick(first.item.manga) },
					)
				}
			}

			// Right slot: #3
			Box(
				modifier = Modifier
					.weight(1f)
					.padding(top = 34.dp),
				contentAlignment = Alignment.BottomCenter,
			) {
				if (third != null) {
					PodiumSlotColumn(
						entry = third,
						accent = BRONZE_ACCENT,
						isCenter = false,
						imageLoader = imageLoader,
						onClick = { onMangaClick(third.item.manga) },
					)
				}
			}
		}

		// Change Top 3 pill button
		val buttonShape = RoundedCornerShape(50)
		Row(
			modifier = Modifier
				.clip(buttonShape)
				.background(cs.onSurface.copy(alpha = 0.12f), buttonShape)
				.border(1.dp, cs.onSurface.copy(alpha = 0.20f), buttonShape)
				.clickable(onClick = onChangeTop3Click)
				.padding(horizontal = 20.dp, vertical = 11.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			Icon(
				painter = painterResource(R.drawable.ic_edit),
				contentDescription = null,
				tint = cs.onSurface,
				modifier = Modifier.size(16.dp),
			)
			Text(
				text = "Change Top 3",
				style = MaterialTheme.typography.labelLarge,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
			)
		}
	}
}

@Composable
private fun PodiumSlotColumn(
	entry: PodiumEntry,
	accent: Color,
	isCenter: Boolean,
	imageLoader: ImageLoader,
	onClick: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val coverShape = RoundedCornerShape(if (isCenter) 18.dp else 14.dp)

	Column(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(18.dp))
			.clickable(onClick = onClick)
			.padding(vertical = 4.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(6.dp),
	) {
		// Crown icon for #1
		if (isCenter) {
			GoldCrownIcon(modifier = Modifier.size(width = 30.dp, height = 20.dp))
		} else {
			Spacer(modifier = Modifier.height(6.dp))
		}

		// Cover with subtle glow on #1
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.then(
					if (isCenter) {
						Modifier
							.background(
								Brush.radialGradient(
									colors = listOf(
										GOLD_ACCENT.copy(alpha = 0.28f),
										Color.Transparent,
									),
								),
								shape = RoundedCornerShape(22.dp),
							)
							.padding(3.dp)
					} else {
						Modifier
					},
				),
		) {
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.aspectRatio(0.68f)
					.clip(coverShape)
					.border(
						width = if (isCenter) 2.dp else 1.dp,
						color = accent.copy(alpha = if (isCenter) 0.85f else 0.50f),
						shape = coverShape,
					),
			) {
				AsyncImage(
					model = ImageRequest.Builder(context)
						.data(entry.item.manga.coverUrl)
						.crossfade(true)
						.build(),
					imageLoader = imageLoader,
					contentDescription = entry.item.manga.title,
					contentScale = ContentScale.Crop,
					modifier = Modifier.fillMaxSize(),
				)

				// Rank badge (#1, #2, #3)
				Box(
					modifier = Modifier
						.align(Alignment.TopStart)
						.padding(6.dp)
						.clip(RoundedCornerShape(8.dp))
						.background(accent)
						.padding(horizontal = 6.dp, vertical = 2.dp),
					contentAlignment = Alignment.Center,
				) {
					Text(
						text = "#${entry.rank}",
						style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
						fontWeight = FontWeight.ExtraBold,
						color = Color(0xFF111114),
					)
				}

				// Resolved score badge (bottom-center)
				entry.item.resolvedRating?.let { rating ->
					ShowcaseRatingBadge(
						rating = rating,
						usePodiumFormat = true,
						modifier = Modifier
							.align(Alignment.BottomCenter)
							.padding(bottom = 6.dp),
					)
				}
			}
		}

		// Title
		Text(
			text = entry.item.manga.title,
			style = if (isCenter) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			textAlign = TextAlign.Center,
			maxLines = 2,
			overflow = TextOverflow.Ellipsis,
			lineHeight = 14.sp,
		)

		// Tag pill (e.g., Masterpiece, All-Time Favorite, Best Comedy)
		Box(
			modifier = Modifier
				.clip(RoundedCornerShape(50))
				.background(accent.copy(alpha = 0.16f))
				.border(0.75.dp, accent.copy(alpha = 0.40f), RoundedCornerShape(50))
				.padding(horizontal = 8.dp, vertical = 3.dp),
		) {
			Text(
				text = entry.tag,
				style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
	}
}

@Composable
private fun GoldCrownIcon(modifier: Modifier = Modifier) {
	Canvas(modifier = modifier) {
		val w = size.width
		val h = size.height
		val path = Path().apply {
			moveTo(w * 0.08f, h * 0.88f)
			lineTo(w * 0.02f, h * 0.25f)
			lineTo(w * 0.30f, h * 0.52f)
			lineTo(w * 0.50f, h * 0.06f)
			lineTo(w * 0.70f, h * 0.52f)
			lineTo(w * 0.98f, h * 0.25f)
			lineTo(w * 0.92f, h * 0.88f)
			close()
		}
		drawPath(path = path, color = GOLD_ACCENT)
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditShowcaseSheet(
	state: HomeShowcaseState,
	imageLoader: ImageLoader,
	onDismiss: () -> Unit,
	onTogglePinWork: (Long, ShowcaseFormat) -> Unit,
	onTogglePinAuthor: (String) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
	var category by rememberSaveable { mutableStateOf(ShowcaseEditCategory.MANGA) }
	var query by rememberSaveable { mutableStateOf("") }

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		sheetState = sheetState,
		containerColor = Color.Transparent,
		contentColor = cs.onSurface,
		dragHandle = null,
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.heightIn(max = 600.dp)
				.showcaseSurface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
				.padding(horizontal = 20.dp, vertical = 18.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Column(modifier = Modifier.weight(1f)) {
					Text(
						text = "Edit Showcase",
						style = MaterialTheme.typography.titleLarge,
						fontWeight = FontWeight.Bold,
						color = cs.onSurface,
					)
					Text(
						text = "Pin items to always appear first in each carousel",
						style = MaterialTheme.typography.bodySmall,
						color = cs.onSurface.copy(alpha = 0.78f),
					)
				}
				IconButton(onClick = onDismiss) {
					Icon(
						painter = painterResource(R.drawable.ic_close),
						contentDescription = "Close",
						tint = cs.onSurface,
					)
				}
			}

			// Category chips
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.horizontalScroll(rememberScrollState()),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				ShowcaseEditCategory.entries.forEach { cat ->
					val selected = cat == category
					FilterChip(
						selected = selected,
						onClick = { category = cat },
						label = {
							Text(
								text = cat.label,
								color = if (selected) cs.onSurface else cs.onSurface.copy(alpha = 0.78f),
								fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
							)
						},
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = cs.primary.copy(alpha = 0.28f),
							selectedLabelColor = cs.onSurface,
						),
					)
				}
			}

			OutlinedTextField(
				value = query,
				onValueChange = { query = it },
				placeholder = { Text("Search...", color = cs.onSurface.copy(alpha = 0.56f)) },
				singleLine = true,
				colors = OutlinedTextFieldDefaults.colors(
					focusedTextColor = cs.onSurface,
					unfocusedTextColor = cs.onSurface,
					focusedBorderColor = cs.primary,
					unfocusedBorderColor = cs.onSurface.copy(alpha = 0.24f),
				),
				modifier = Modifier.fillMaxWidth(),
			)

			val needle = query.trim().lowercase()
			LazyColumn(
				modifier = Modifier.weight(1f, fill = false),
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				if (category == ShowcaseEditCategory.AUTHORS) {
					val filtered = state.allAuthors.filter {
						needle.isEmpty() || it.name.lowercase().contains(needle)
					}
					items(filtered, key = { it.name }) { author ->
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(12.dp))
								.clickable { onTogglePinAuthor(author.name) }
								.padding(horizontal = 8.dp, vertical = 8.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(12.dp),
						) {
							Box(
								modifier = Modifier
									.size(40.dp)
									.clip(CircleShape)
									.background(cs.surfaceContainerHigh),
								contentAlignment = Alignment.Center,
							) {
								if (!author.avatarCoverUrl.isNullOrBlank()) {
									AsyncImage(
										model = ImageRequest.Builder(context)
											.data(author.avatarCoverUrl)
											.crossfade(true)
											.build(),
										imageLoader = imageLoader,
										contentDescription = author.name,
										contentScale = ContentScale.Crop,
										modifier = Modifier.fillMaxSize().clip(CircleShape),
									)
								} else {
									Text(author.initial, color = cs.onSurface, fontWeight = FontWeight.Bold)
								}
							}
							Column(modifier = Modifier.weight(1f)) {
								Text(
									text = author.name,
									style = MaterialTheme.typography.bodyMedium,
									fontWeight = FontWeight.SemiBold,
									color = cs.onSurface,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
								val authorMeta = buildString {
									author.readingTimeLabel?.let { append(it) }
									if (author.workCount > 0) {
										if (isNotEmpty()) append(" · ")
										append(if (author.workCount == 1) "1 work" else "${author.workCount} works")
									}
								}
								if (authorMeta.isNotEmpty()) {
									Text(
										text = authorMeta,
										style = MaterialTheme.typography.labelSmall,
										color = cs.onSurface.copy(alpha = 0.78f),
									)
								}
							}
							Icon(
								painter = painterResource(if (author.isPinned) R.drawable.ic_pin else R.drawable.ic_unpin),
								contentDescription = if (author.isPinned) "Unpin" else "Pin",
								tint = if (author.isPinned) GOLD_ACCENT else cs.onSurface.copy(alpha = 0.65f),
								modifier = Modifier.size(20.dp),
							)
						}
					}
				} else {
					val targetList = when (category) {
						ShowcaseEditCategory.MANGA -> state.manga
						ShowcaseEditCategory.NOVELS -> state.novels
						ShowcaseEditCategory.DOUJINS -> state.doujinsAndOneShots
						ShowcaseEditCategory.AUTHORS -> emptyList()
					}
					val filtered = targetList.filter {
						needle.isEmpty() || it.manga.title.lowercase().contains(needle)
					}
					items(filtered, key = { it.manga.id }) { item ->
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(12.dp))
								.clickable { onTogglePinWork(item.manga.id, item.format) }
								.padding(horizontal = 8.dp, vertical = 6.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(12.dp),
						) {
							AsyncImage(
								model = ImageRequest.Builder(context)
									.data(item.manga.coverUrl)
									.crossfade(true)
									.build(),
								imageLoader = imageLoader,
								contentDescription = item.manga.title,
								contentScale = ContentScale.Crop,
								modifier = Modifier
									.size(width = 38.dp, height = 52.dp)
									.clip(RoundedCornerShape(8.dp)),
							)
							Column(modifier = Modifier.weight(1f)) {
								Text(
									text = item.manga.title,
									style = MaterialTheme.typography.bodyMedium,
									fontWeight = FontWeight.SemiBold,
									color = cs.onSurface,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
								val meta = buildString {
									item.readingTimeLabel?.let { append(it) }
									item.resolvedRating?.let {
										if (isNotEmpty()) append(" · ")
										append("★ ${it.compactText}")
									}
									item.chapterLabel?.let {
										if (isNotEmpty()) append(" · ")
										append(it)
									}
								}
								if (meta.isNotEmpty()) {
									Text(
										text = meta,
										style = MaterialTheme.typography.labelSmall,
										color = cs.onSurface.copy(alpha = 0.78f),
									)
								}
							}
							Icon(
								painter = painterResource(if (item.isPinned) R.drawable.ic_pin else R.drawable.ic_unpin),
								contentDescription = if (item.isPinned) "Unpin" else "Pin",
								tint = if (item.isPinned) GOLD_ACCENT else cs.onSurface.copy(alpha = 0.65f),
								modifier = Modifier.size(20.dp),
							)
						}
					}
				}
			}

			Button(
				onClick = onDismiss,
				modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
				colors = ButtonDefaults.buttonColors(
					containerColor = cs.primary,
					contentColor = cs.onPrimary,
				),
			) {
				Text("Done", fontWeight = FontWeight.SemiBold)
			}
		}
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChangeTop3Sheet(
	state: HomeShowcaseState,
	initialRank: Int,
	imageLoader: ImageLoader,
	onDismiss: () -> Unit,
	onSaveSlot: (Int, Long?, String?) -> Unit,
	onResetAll: () -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
	var selectedRank by rememberSaveable { mutableIntStateOf(initialRank.coerceIn(1, 3)) }
	val existingEntry = state.podium.firstOrNull { it.rank == selectedRank }
	val existingOverride = state.overrides.podiumOverrides[selectedRank]
	var selectedMangaId by remember(selectedRank, existingOverride?.mangaId, existingEntry?.item?.manga?.id) {
		mutableStateOf(existingOverride?.mangaId ?: existingEntry?.item?.manga?.id)
	}
	var customTag by remember(selectedRank, existingOverride?.customTag, existingEntry?.tag) {
		mutableStateOf(existingOverride?.customTag ?: existingEntry?.tag.orEmpty())
	}
	var query by rememberSaveable { mutableStateOf("") }

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		sheetState = sheetState,
		containerColor = Color.Transparent,
		contentColor = cs.onSurface,
		dragHandle = null,
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.heightIn(max = 640.dp)
				.showcaseSurface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
				.padding(horizontal = 20.dp, vertical = 18.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Text(
					text = "Change Top 3",
					style = MaterialTheme.typography.titleLarge,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
				)
				TextButton(onClick = onResetAll) {
					Text("Reset to Auto", color = cs.onSurface.copy(alpha = 0.84f))
				}
			}

			// Slot selector (#1, #2, #3)
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				listOf(1 to "#1 Crown", 2 to "#2 Silver", 3 to "#3 Bronze").forEach { (rank, label) ->
					val active = rank == selectedRank
					val accent = when (rank) {
						1 -> GOLD_ACCENT
						2 -> SILVER_ACCENT
						else -> BRONZE_ACCENT
					}
					FilterChip(
						selected = active,
						onClick = { selectedRank = rank },
						label = {
							Text(
								text = label,
								color = if (active) cs.onSurface else cs.onSurface.copy(alpha = 0.78f),
								fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
							)
						},
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = accent.copy(alpha = 0.24f),
							selectedLabelColor = cs.onSurface,
						),
						modifier = Modifier.weight(1f),
					)
				}
			}

			// Custom short tag
			OutlinedTextField(
				value = customTag,
				onValueChange = { customTag = it.take(28) },
				label = { Text("Custom Tag", color = cs.onSurface.copy(alpha = 0.78f)) },
				placeholder = { Text("e.g., Masterpiece", color = cs.onSurface.copy(alpha = 0.56f)) },
				singleLine = true,
				colors = OutlinedTextFieldDefaults.colors(
					focusedTextColor = cs.onSurface,
					unfocusedTextColor = cs.onSurface,
					focusedBorderColor = cs.primary,
					unfocusedBorderColor = cs.onSurface.copy(alpha = 0.24f),
				),
				modifier = Modifier.fillMaxWidth(),
			)

			// Search works
			OutlinedTextField(
				value = query,
				onValueChange = { query = it },
				placeholder = { Text("Search your works...", color = cs.onSurface.copy(alpha = 0.56f)) },
				singleLine = true,
				colors = OutlinedTextFieldDefaults.colors(
					focusedTextColor = cs.onSurface,
					unfocusedTextColor = cs.onSurface,
					focusedBorderColor = cs.primary,
					unfocusedBorderColor = cs.onSurface.copy(alpha = 0.24f),
				),
				modifier = Modifier.fillMaxWidth(),
			)

			val needle = query.trim().lowercase()
			val filtered = state.allWorks.filter {
				needle.isEmpty() || it.manga.title.lowercase().contains(needle)
			}
			LazyColumn(
				modifier = Modifier.weight(1f, fill = false),
				verticalArrangement = Arrangement.spacedBy(4.dp),
			) {
				items(filtered, key = { it.manga.id }) { item ->
					val isSelected = item.manga.id == selectedMangaId
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.background(if (isSelected) cs.primary.copy(alpha = 0.20f) else Color.Transparent)
							.clickable { selectedMangaId = item.manga.id }
							.padding(horizontal = 8.dp, vertical = 6.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(12.dp),
					) {
						AsyncImage(
							model = ImageRequest.Builder(context)
								.data(item.manga.coverUrl)
								.crossfade(true)
								.build(),
							imageLoader = imageLoader,
							contentDescription = item.manga.title,
							contentScale = ContentScale.Crop,
							modifier = Modifier
								.size(width = 36.dp, height = 50.dp)
								.clip(RoundedCornerShape(8.dp)),
						)
						Column(modifier = Modifier.weight(1f)) {
							Text(
								text = item.manga.title,
								style = MaterialTheme.typography.bodyMedium,
								fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
								color = cs.onSurface,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
							val slotMeta = buildString {
								item.readingTimeLabel?.let { append(it) }
								item.resolvedRating?.let { rating ->
									if (isNotEmpty()) append(" · ")
									append("★ ${rating.podiumText} · ${rating.sourceLabel}")
								}
							}
							if (slotMeta.isNotEmpty()) {
								Text(
									text = slotMeta,
									style = MaterialTheme.typography.labelSmall,
									color = cs.onSurface.copy(alpha = 0.78f),
								)
							}
						}
						if (isSelected) {
							Icon(
								painter = painterResource(R.drawable.ic_check),
								contentDescription = "Selected",
								tint = GOLD_ACCENT,
								modifier = Modifier.size(20.dp),
							)
						}
					}
				}
			}

			HorizontalDivider(color = cs.onSurface.copy(alpha = 0.12f))

			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
				verticalAlignment = Alignment.CenterVertically,
			) {
				TextButton(onClick = onDismiss) {
					Text("Cancel", color = cs.onSurface.copy(alpha = 0.78f))
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = {
						onSaveSlot(selectedRank, selectedMangaId, customTag)
						onDismiss()
					},
					colors = ButtonDefaults.buttonColors(
						containerColor = cs.primary,
						contentColor = cs.onPrimary,
					),
				) {
					Text("Save #$selectedRank", fontWeight = FontWeight.SemiBold)
				}
			}
		}
	}
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ShowcaseSeeAllSheet(
	type: ShowcaseSeeAllType,
	state: HomeShowcaseState,
	imageLoader: ImageLoader,
	onDismiss: () -> Unit,
	onMangaClick: (Manga) -> Unit,
	onAuthorLongClick: (ShowcaseAuthorItem) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
	var visibleLimit by rememberSaveable(type) { mutableIntStateOf(SHOWCASE_PAGE_SIZE) }

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		sheetState = sheetState,
		containerColor = Color.Transparent,
		contentColor = cs.onSurface,
		dragHandle = null,
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.heightIn(max = 620.dp)
				.showcaseSurface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
				.padding(horizontal = 16.dp, vertical = 18.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Text(
					text = type.title,
					style = MaterialTheme.typography.titleLarge,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
					modifier = Modifier.weight(1f),
				)
				IconButton(onClick = onDismiss) {
					Icon(
						painter = painterResource(R.drawable.ic_close),
						contentDescription = "Close",
						tint = cs.onSurface,
					)
				}
			}

			if (type == ShowcaseSeeAllType.AUTHORS) {
				if (state.allAuthors.isEmpty()) {
					ShowcaseCategoryEmptyCard(modifier = Modifier.padding(bottom = 16.dp))
				} else {
					val visibleAuthors = state.allAuthors.take(visibleLimit)
					val hasMoreAuthors = state.allAuthors.size > visibleAuthors.size
					LazyVerticalGrid(
						columns = GridCells.Fixed(3),
						verticalArrangement = Arrangement.spacedBy(14.dp),
						horizontalArrangement = Arrangement.spacedBy(10.dp),
						contentPadding = PaddingValues(bottom = 16.dp),
					) {
						items(visibleAuthors, key = { it.name }) { author ->
							Column(
								modifier = Modifier
									.clip(RoundedCornerShape(14.dp))
									.combinedClickable(
										onClick = {},
										onLongClick = { onAuthorLongClick(author) },
									)
									.padding(vertical = 4.dp),
								horizontalAlignment = Alignment.CenterHorizontally,
								verticalArrangement = Arrangement.spacedBy(6.dp),
							) {
								Box(
									modifier = Modifier
										.size(64.dp)
										.showcaseSurface(shape = CircleShape),
									contentAlignment = Alignment.Center,
								) {
									if (!author.avatarCoverUrl.isNullOrBlank()) {
										AsyncImage(
											model = ImageRequest.Builder(context)
												.data(author.avatarCoverUrl)
												.crossfade(true)
												.build(),
											imageLoader = imageLoader,
											contentDescription = author.name,
											contentScale = ContentScale.Crop,
											modifier = Modifier.fillMaxSize().clip(CircleShape),
										)
									} else {
										Text(author.initial, color = cs.onSurface, fontWeight = FontWeight.Bold)
									}
								}
								Text(
									text = author.name,
									style = MaterialTheme.typography.labelSmall,
									color = cs.onSurface,
									textAlign = TextAlign.Center,
									maxLines = 2,
									overflow = TextOverflow.Ellipsis,
								)
							}
						}
						if (hasMoreAuthors) {
							item(span = { GridItemSpan(maxLineSpan) }, key = "load_more_authors") {
								LoadMoreShowcaseButton(
									onClick = { visibleLimit += SHOWCASE_PAGE_SIZE },
								)
							}
						}
					}
				}
			} else {
				val workItems = when (type) {
					ShowcaseSeeAllType.MANGA -> state.manga
					ShowcaseSeeAllType.NOVELS -> state.novels
					ShowcaseSeeAllType.DOUJINS -> state.doujinsAndOneShots
					ShowcaseSeeAllType.AUTHORS -> emptyList()
				}
				if (workItems.isEmpty()) {
					ShowcaseCategoryEmptyCard(modifier = Modifier.padding(bottom = 16.dp))
				} else {
					val visibleWorks = workItems.take(visibleLimit)
					val hasMoreWorks = workItems.size > visibleWorks.size
					LazyVerticalGrid(
						columns = GridCells.Fixed(3),
						verticalArrangement = Arrangement.spacedBy(14.dp),
						horizontalArrangement = Arrangement.spacedBy(10.dp),
						contentPadding = PaddingValues(bottom = 16.dp),
					) {
						items(visibleWorks, key = { it.manga.id }) { item ->
							ShowcaseWorkCard(
								item = item,
								showChapterCount = type != ShowcaseSeeAllType.DOUJINS,
								imageLoader = imageLoader,
								onClick = { onMangaClick(item.manga) },
							)
						}
						if (hasMoreWorks) {
							item(span = { GridItemSpan(maxLineSpan) }, key = "load_more_works") {
								LoadMoreShowcaseButton(
									onClick = { visibleLimit += SHOWCASE_PAGE_SIZE },
								)
							}
						}
					}
				}
			}
		}
	}
}

@Composable
private fun LoadMoreShowcaseButton(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val buttonShape = RoundedCornerShape(50)
	Box(
		modifier = modifier
			.fillMaxWidth()
			.padding(top = 6.dp),
		contentAlignment = Alignment.Center,
	) {
		Box(
			modifier = Modifier
				.showcaseSurface(shape = buttonShape)
				.border(1.dp, cs.onSurface.copy(alpha = 0.20f), buttonShape)
				.clickable(onClick = onClick)
				.padding(horizontal = 24.dp, vertical = 11.dp),
			contentAlignment = Alignment.Center,
		) {
			Text(
				text = "Load 10 more",
				style = MaterialTheme.typography.labelLarge,
				fontWeight = FontWeight.SemiBold,
				color = cs.onSurface,
				maxLines = 1,
			)
		}
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthorWorksBottomSheet(
	author: ShowcaseAuthorItem,
	allWorks: List<ShowcaseWorkItem>,
	imageLoader: ImageLoader,
	onDismiss: () -> Unit,
	onMangaClick: (Manga) -> Unit,
) {
	val cs = MaterialTheme.colorScheme
	val context = LocalContext.current
	val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
	val authorWorks = remember(allWorks, author.name) {
		allWorks
			.filter { work ->
				work.readingTimeMs > 0L && work.authors.any { it.equals(author.name, ignoreCase = true) }
			}
			.sortedByDescending { it.readingTimeMs }
	}
	val totalReadingLabel = author.readingTimeLabel
		?: org.koitharu.kotatsu.discovery.domain.formatShowcaseReadingTime(
			authorWorks.sumOf { it.readingTimeMs },
		)

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		sheetState = sheetState,
		containerColor = Color.Transparent,
		contentColor = cs.onSurface,
		dragHandle = null,
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.heightIn(max = 620.dp)
				.showcaseSurface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
				.padding(horizontal = 16.dp, vertical = 18.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Column(
					modifier = Modifier.weight(1f),
					verticalArrangement = Arrangement.spacedBy(2.dp),
				) {
					Text(
						text = author.name,
						style = MaterialTheme.typography.titleLarge,
						fontWeight = FontWeight.Bold,
						color = cs.onSurface,
						maxLines = 2,
						overflow = TextOverflow.Ellipsis,
					)
					val subtitle = buildString {
						if (totalReadingLabel != null) {
							append("Total reading time: ")
							append(totalReadingLabel)
						} else {
							append("No reading time recorded")
						}
						if (authorWorks.isNotEmpty()) {
							append(" · ")
							append(authorWorks.size)
							append(if (authorWorks.size == 1) " work" else " works")
						}
					}
					Text(
						text = subtitle,
						style = MaterialTheme.typography.bodySmall,
						color = cs.onSurface.copy(alpha = 0.78f),
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
				IconButton(onClick = onDismiss) {
					Icon(
						painter = painterResource(R.drawable.ic_close),
						contentDescription = "Close",
						tint = cs.onSurface,
					)
				}
			}

			HorizontalDivider(color = cs.onSurface.copy(alpha = 0.12f))

			if (authorWorks.isEmpty()) {
				Text(
					text = "No read works with accumulated reading time yet.",
					style = MaterialTheme.typography.bodyMedium,
					color = cs.onSurface.copy(alpha = 0.78f),
					modifier = Modifier
						.fillMaxWidth()
						.padding(vertical = 24.dp),
					textAlign = TextAlign.Center,
				)
			} else {
				LazyColumn(
					verticalArrangement = Arrangement.spacedBy(10.dp),
					contentPadding = PaddingValues(bottom = 16.dp),
				) {
					items(authorWorks, key = { it.manga.id }) { item ->
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.showcaseSurface(shape = RoundedCornerShape(14.dp))
								.clickable { onMangaClick(item.manga) }
								.padding(10.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(12.dp),
						) {
							AsyncImage(
								model = ImageRequest.Builder(context)
									.data(item.manga.coverUrl)
									.crossfade(true)
									.build(),
								imageLoader = imageLoader,
								contentDescription = item.manga.title,
								contentScale = ContentScale.Crop,
								modifier = Modifier
									.width(48.dp)
									.height(68.dp)
									.clip(RoundedCornerShape(8.dp))
									.background(cs.surfaceContainerHighest),
							)
							Column(
								modifier = Modifier.weight(1f),
								verticalArrangement = Arrangement.spacedBy(4.dp),
							) {
								Text(
									text = item.manga.title,
									style = MaterialTheme.typography.bodyMedium,
									fontWeight = FontWeight.SemiBold,
									color = cs.onSurface,
									maxLines = 2,
									overflow = TextOverflow.Ellipsis,
								)
								Row(
									verticalAlignment = Alignment.CenterVertically,
									horizontalArrangement = Arrangement.spacedBy(10.dp),
								) {
									item.resolvedRating?.let { rating ->
										Text(
											text = "★ ${rating.compactText}",
											style = MaterialTheme.typography.labelMedium,
											fontWeight = FontWeight.SemiBold,
											color = GOLD_ACCENT,
											maxLines = 1,
										)
									}
									item.readingTimeLabel?.let { timeLabel ->
										Text(
											text = timeLabel,
											style = MaterialTheme.typography.labelMedium,
											color = cs.onSurface.copy(alpha = 0.78f),
											maxLines = 1,
										)
									}
								}
							}
						}
					}
				}
			}
		}
	}
}
