package org.koitharu.kotatsu.discovery.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalDensity
import androidx.annotation.StringRes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import coil3.size.Size as CoilSize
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
import org.koitharu.kotatsu.discovery.domain.normalizeShowcaseCreatorName
import org.koitharu.kotatsu.parsers.model.Manga

private val SHOWCASE_BOTTOM_CLEARANCE = 108.dp
private const val SHOWCASE_PAGE_SIZE = 10
private val GOLD_ACCENT = Color(0xFFFFC845)
private val GOLD_ACCENT_LIGHT_THEME = Color(0xFF8C6200)
private val SILVER_ACCENT = Color(0xFFC8D0DA)
private val BRONZE_ACCENT = Color(0xFFDF9B68)

@Composable
private fun adaptiveGoldAccent(): Color {
	val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
	return if (darkTheme) GOLD_ACCENT else GOLD_ACCENT_LIGHT_THEME
}

private enum class ShowcaseSeeAllType(@StringRes val titleRes: Int) {
	MANGA(R.string.home_hub_featured_manga),
	NOVELS(R.string.home_hub_featured_novels),
	DOUJINS(R.string.home_hub_featured_doujins),
	AUTHORS(R.string.home_hub_favorite_authors),
}

private enum class ShowcaseEditCategory(@StringRes val labelRes: Int) {
	MANGA(R.string.home_hub_format_manga),
	NOVELS(R.string.home_hub_format_novels),
	DOUJINS(R.string.home_hub_format_doujins),
	AUTHORS(R.string.authors),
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
fun HomeShowcaseTab(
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

	LazyColumn(
		modifier = modifier.fillMaxSize(),
		contentPadding = PaddingValues(
			top = 8.dp,
			bottom = bottomInset + SHOWCASE_BOTTOM_CLEARANCE,
		),
		verticalArrangement = Arrangement.spacedBy(20.dp),
	) {
		// Showcase header + Edit Showcase pill button
		item(key = "showcase_header", contentType = "showcase_header") {
			ShowcaseHeader(
				onEditClick = { showEditSheet = true },
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 16.dp),
			)
		}

		if (state.isLoading) {
			item(key = "showcase_loading", contentType = "showcase_loading") {
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.height(220.dp),
					contentAlignment = Alignment.Center,
				) {
					CircularProgressIndicator(color = cs.onSurface)
				}
			}
		} else if (state.isEmpty) {
			item(key = "showcase_empty", contentType = "showcase_empty") {
				ShowcaseEmptyCard(
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp),
				)
			}
		} else {
			// Featured Manga carousel
			item(key = "carousel_manga", contentType = "showcase_work_carousel") {
				ShowcaseWorkCarousel(
					title = stringResource(R.string.home_hub_featured_manga),
					items = state.manga,
					showChapterCount = true,
					imageLoader = imageLoader,
					onSeeAll = { seeAllType = ShowcaseSeeAllType.MANGA },
					onMangaClick = onMangaClick,
				)
			}

			// Featured Novels carousel
			item(key = "carousel_novels", contentType = "showcase_work_carousel") {
				ShowcaseWorkCarousel(
					title = stringResource(R.string.home_hub_featured_novels),
					items = state.novels,
					showChapterCount = true,
					imageLoader = imageLoader,
					onSeeAll = { seeAllType = ShowcaseSeeAllType.NOVELS },
					onMangaClick = onMangaClick,
				)
			}

			// Featured Doujins & One-shots carousel
			item(key = "carousel_doujins", contentType = "showcase_work_carousel") {
				ShowcaseWorkCarousel(
					title = stringResource(R.string.home_hub_featured_doujins),
					items = state.doujinsAndOneShots,
					showChapterCount = false,
					imageLoader = imageLoader,
					onSeeAll = { seeAllType = ShowcaseSeeAllType.DOUJINS },
					onMangaClick = onMangaClick,
				)
			}

			// Favorite Authors carousel
			item(key = "carousel_authors", contentType = "showcase_authors_carousel") {
				ShowcaseAuthorsCarousel(
					authors = state.authors,
					imageLoader = imageLoader,
					onSeeAll = { seeAllType = ShowcaseSeeAllType.AUTHORS },
					onAuthorClick = { showEditSheet = true },
					onAuthorLongClick = { author -> selectedAuthorName = author.name },
				)
			}

			// Podium / All-Time Top 3 centerpiece
			if (state.podium.isNotEmpty()) {
				item(key = "showcase_podium", contentType = "showcase_podium") {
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
		val selectedAuthor = remember(state.allAuthors, authorName) {
			state.allAuthors.firstOrNull { it.name == authorName }
		}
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
				text = stringResource(R.string.home_hub_tab_showcase),
				style = MaterialTheme.typography.headlineSmall,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			Text(
				text = stringResource(R.string.home_hub_showcase_subtitle),
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurfaceVariant,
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
				text = stringResource(R.string.home_hub_edit_showcase),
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
			tint = adaptiveGoldAccent(),
			modifier = Modifier.size(38.dp),
		)
		Text(
			text = stringResource(R.string.home_hub_showcase_empty_title),
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			textAlign = TextAlign.Center,
		)
		Text(
			text = stringResource(R.string.home_hub_showcase_empty_copy),
			style = MaterialTheme.typography.bodyMedium,
			color = cs.onSurfaceVariant,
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
			text = stringResource(R.string.home_hub_showcase_empty_copy),
			style = MaterialTheme.typography.bodySmall,
			color = cs.onSurfaceVariant,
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
					text = stringResource(R.string.home_hub_see_all_count, count),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurfaceVariant,
					maxLines = 1,
				)
				Icon(
					painter = painterResource(R.drawable.ic_chevron_right),
					contentDescription = null,
					tint = cs.onSurfaceVariant,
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
			val visibleItems = remember(items) { items.take(SHOWCASE_PAGE_SIZE) }
			LazyRow(
				contentPadding = PaddingValues(horizontal = 16.dp),
				horizontalArrangement = Arrangement.spacedBy(12.dp),
			) {
				items(
					items = visibleItems,
					key = { it.manga.id },
					contentType = { "showcase_work_card" },
				) { item ->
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
	val density = LocalDensity.current
	val cardShape = RoundedCornerShape(16.dp)
	val coverWidthPx = with(density) { 122.dp.roundToPx() }
	val coverHeightPx = with(density) { 174.dp.roundToPx() }
	val coverRequest = remember(context, item.manga.coverUrl, coverWidthPx, coverHeightPx) {
		ImageRequest.Builder(context)
			.data(item.manga.coverUrl)
			.size(CoilSize(coverWidthPx, coverHeightPx))
			.crossfade(true)
			.build()
	}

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
				model = coverRequest,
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
						contentDescription = stringResource(R.string.home_hub_pinned_cd),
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
			title = stringResource(R.string.home_hub_favorite_authors),
			count = authors.size,
			onSeeAll = onSeeAll,
		)
		if (authors.isEmpty()) {
			ShowcaseCategoryEmptyCard()
		} else {
			val density = LocalDensity.current
			val avatarSizePx = with(density) { 64.dp.roundToPx() }
			val visibleAuthors = remember(authors) { authors.take(SHOWCASE_PAGE_SIZE) }
			LazyRow(
				contentPadding = PaddingValues(horizontal = 16.dp),
				horizontalArrangement = Arrangement.spacedBy(14.dp),
			) {
				items(
					items = visibleAuthors,
					key = { it.name },
					contentType = { "showcase_author_card" },
				) { author ->
					val avatarRequest = remember(context, author.avatarCoverUrl, avatarSizePx) {
						author.avatarCoverUrl?.takeIf { it.isNotBlank() }?.let { url ->
							ImageRequest.Builder(context)
								.data(url)
								.size(CoilSize(avatarSizePx, avatarSizePx))
								.crossfade(true)
								.build()
						}
					}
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
						val displayName = remember(author.name) {
							normalizeShowcaseCreatorName(author.name)
						}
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
							if (avatarRequest != null) {
								AsyncImage(
									model = avatarRequest,
									imageLoader = imageLoader,
									contentDescription = displayName,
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
							text = displayName,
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
	val byRank = remember(entries) { entries.associateBy { it.rank } }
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
					tint = adaptiveGoldAccent(),
					modifier = Modifier.size(20.dp),
				)
				Text(
					text = stringResource(R.string.home_hub_podium_title),
					style = MaterialTheme.typography.titleMedium,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
					textAlign = TextAlign.Center,
				)
			}
			Text(
				text = stringResource(R.string.home_hub_podium_subtitle),
				style = MaterialTheme.typography.bodySmall,
				color = cs.onSurfaceVariant,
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
				.background(cs.surfaceContainerHigh, buttonShape)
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
				text = stringResource(R.string.home_hub_change_top_3),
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
				val density = LocalDensity.current
				val podiumWidthPx = with(density) { (if (isCenter) 136.dp else 112.dp).roundToPx() }
				val podiumHeightPx = with(density) { (if (isCenter) 200.dp else 165.dp).roundToPx() }
				val podiumRequest = remember(context, entry.item.manga.coverUrl, podiumWidthPx, podiumHeightPx) {
					ImageRequest.Builder(context)
						.data(entry.item.manga.coverUrl)
						.size(CoilSize(podiumWidthPx, podiumHeightPx))
						.crossfade(true)
						.build()
				}
				AsyncImage(
					model = podiumRequest,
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
						text = stringResource(R.string.home_hub_edit_showcase),
						style = MaterialTheme.typography.titleLarge,
						fontWeight = FontWeight.Bold,
						color = cs.onSurface,
					)
					Text(
						text = stringResource(R.string.home_hub_edit_showcase_subtitle),
						style = MaterialTheme.typography.bodySmall,
						color = cs.onSurfaceVariant,
					)
				}
				IconButton(onClick = onDismiss) {
					Icon(
						painter = painterResource(R.drawable.ic_close),
						contentDescription = stringResource(R.string.close),
						tint = cs.onSurface,
					)
				}
			}

			// Category chips
			val editCategories = remember { ShowcaseEditCategory.entries }
			LazyRow(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(
					items = editCategories,
					key = { it.name },
					contentType = { "edit_category_chip" },
				) { cat ->
					val selected = cat == category
					FilterChip(
						selected = selected,
						onClick = { category = cat },
						label = {
							Text(
								text = stringResource(cat.labelRes),
								color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
								fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
							)
						},
						colors = FilterChipDefaults.filterChipColors(
							containerColor = cs.surfaceContainerHigh,
							selectedContainerColor = cs.primaryContainer,
							labelColor = cs.onSurfaceVariant,
							selectedLabelColor = cs.onPrimaryContainer,
						),
						border = FilterChipDefaults.filterChipBorder(
							enabled = true,
							selected = selected,
							borderColor = cs.onSurface.copy(alpha = 0.10f),
							selectedBorderColor = Color.Transparent,
						),
					)
				}
			}

			OutlinedTextField(
				value = query,
				onValueChange = { query = it },
				placeholder = { Text(stringResource(R.string.home_hub_search_placeholder), color = cs.onSurfaceVariant) },
				singleLine = true,
				colors = OutlinedTextFieldDefaults.colors(
					focusedTextColor = cs.onSurface,
					unfocusedTextColor = cs.onSurface,
					focusedBorderColor = cs.primary,
					unfocusedBorderColor = cs.onSurface.copy(alpha = 0.24f),
				),
				modifier = Modifier.fillMaxWidth(),
			)

			val density = LocalDensity.current
			val authorAvatarPx = with(density) { 40.dp.roundToPx() }
			val workThumbWidthPx = with(density) { 38.dp.roundToPx() }
			val workThumbHeightPx = with(density) { 52.dp.roundToPx() }
			val needle = remember(query) { query.trim().lowercase() }
			val filteredAuthors = remember(state.allAuthors, needle) {
				state.allAuthors.filter {
					needle.isEmpty() || it.name.lowercase().contains(needle)
				}
			}
			val targetWorkList = remember(category, state.manga, state.novels, state.doujinsAndOneShots) {
				when (category) {
					ShowcaseEditCategory.MANGA -> state.manga
					ShowcaseEditCategory.NOVELS -> state.novels
					ShowcaseEditCategory.DOUJINS -> state.doujinsAndOneShots
					ShowcaseEditCategory.AUTHORS -> emptyList()
				}
			}
			val filteredWorks = remember(targetWorkList, needle) {
				targetWorkList.filter {
					needle.isEmpty() || it.manga.title.lowercase().contains(needle)
				}
			}
			LazyColumn(
				modifier = Modifier.weight(1f, fill = false),
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				if (category == ShowcaseEditCategory.AUTHORS) {
					items(
						items = filteredAuthors,
						key = { it.name },
						contentType = { "edit_author_row" },
					) { author ->
						val avatarRequest = remember(context, author.avatarCoverUrl, authorAvatarPx) {
							author.avatarCoverUrl?.takeIf { it.isNotBlank() }?.let { url ->
								ImageRequest.Builder(context)
									.data(url)
									.size(CoilSize(authorAvatarPx, authorAvatarPx))
									.crossfade(true)
									.build()
							}
						}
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
								if (avatarRequest != null) {
									AsyncImage(
										model = avatarRequest,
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
								val workCountText = if (author.workCount == 1) {
									stringResource(R.string.home_hub_work_count_one)
								} else {
									stringResource(R.string.home_hub_work_count_other, author.workCount)
								}
								val authorMeta = buildString {
									author.readingTimeLabel?.let { append(it) }
									if (author.workCount > 0) {
										if (isNotEmpty()) append(" · ")
										append(workCountText)
									}
								}
								if (authorMeta.isNotEmpty()) {
									Text(
										text = authorMeta,
										style = MaterialTheme.typography.labelSmall,
										color = cs.onSurfaceVariant,
									)
								}
							}
							Icon(
								painter = painterResource(if (author.isPinned) R.drawable.ic_pin else R.drawable.ic_unpin),
								contentDescription = stringResource(if (author.isPinned) R.string.home_hub_unpin_cd else R.string.home_hub_pin_cd),
								tint = if (author.isPinned) adaptiveGoldAccent() else cs.onSurfaceVariant,
								modifier = Modifier.size(20.dp),
							)
						}
					}
				} else {
					items(
						items = filteredWorks,
						key = { it.manga.id },
						contentType = { "edit_work_row" },
					) { item ->
						val coverRequest = remember(context, item.manga.coverUrl, workThumbWidthPx, workThumbHeightPx) {
							ImageRequest.Builder(context)
								.data(item.manga.coverUrl)
								.size(CoilSize(workThumbWidthPx, workThumbHeightPx))
								.crossfade(true)
								.build()
						}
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
								model = coverRequest,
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
										color = cs.onSurfaceVariant,
									)
								}
							}
							Icon(
								painter = painterResource(if (item.isPinned) R.drawable.ic_pin else R.drawable.ic_unpin),
								contentDescription = stringResource(if (item.isPinned) R.string.home_hub_unpin_cd else R.string.home_hub_pin_cd),
								tint = if (item.isPinned) adaptiveGoldAccent() else cs.onSurfaceVariant,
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
				Text(stringResource(R.string.done), fontWeight = FontWeight.SemiBold, color = cs.onPrimary)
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
	val existingEntry = remember(state.podium, selectedRank) {
		state.podium.firstOrNull { it.rank == selectedRank }
	}
	val existingOverride = remember(state.overrides.podiumOverrides, selectedRank) {
		state.overrides.podiumOverrides[selectedRank]
	}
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
					text = stringResource(R.string.home_hub_change_top_3),
					style = MaterialTheme.typography.titleLarge,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
				)
				TextButton(onClick = onResetAll) {
					Text(stringResource(R.string.home_hub_reset_to_auto), color = cs.onSurfaceVariant)
				}
			}

			// Slot selector (#1, #2, #3)
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				listOf(
					1 to stringResource(R.string.home_hub_podium_slot_1),
					2 to stringResource(R.string.home_hub_podium_slot_2),
					3 to stringResource(R.string.home_hub_podium_slot_3),
				).forEach { (rank, label) ->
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
								color = if (active) cs.onSurface else cs.onSurfaceVariant,
								fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
							)
						},
						colors = FilterChipDefaults.filterChipColors(
							containerColor = cs.surfaceContainerHigh,
							selectedContainerColor = accent.copy(alpha = 0.24f),
							labelColor = cs.onSurfaceVariant,
							selectedLabelColor = cs.onSurface,
						),
						border = FilterChipDefaults.filterChipBorder(
							enabled = true,
							selected = active,
							borderColor = cs.onSurface.copy(alpha = 0.10f),
							selectedBorderColor = accent.copy(alpha = 0.55f),
						),
						modifier = Modifier.weight(1f),
					)
				}
			}

			// Custom short tag
			OutlinedTextField(
				value = customTag,
				onValueChange = { customTag = it.take(28) },
				label = { Text(stringResource(R.string.home_hub_custom_tag), color = cs.onSurfaceVariant) },
				placeholder = { Text(stringResource(R.string.home_hub_custom_tag_placeholder), color = cs.onSurfaceVariant) },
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
				placeholder = { Text(stringResource(R.string.home_hub_search_works_placeholder), color = cs.onSurfaceVariant) },
				singleLine = true,
				colors = OutlinedTextFieldDefaults.colors(
					focusedTextColor = cs.onSurface,
					unfocusedTextColor = cs.onSurface,
					focusedBorderColor = cs.primary,
					unfocusedBorderColor = cs.onSurface.copy(alpha = 0.24f),
				),
				modifier = Modifier.fillMaxWidth(),
			)

			val density = LocalDensity.current
			val thumbWidthPx = with(density) { 36.dp.roundToPx() }
			val thumbHeightPx = with(density) { 50.dp.roundToPx() }
			val needle = remember(query) { query.trim().lowercase() }
			val filtered = remember(state.allWorks, needle) {
				state.allWorks.filter {
					needle.isEmpty() || it.manga.title.lowercase().contains(needle)
				}
			}
			LazyColumn(
				modifier = Modifier.weight(1f, fill = false),
				verticalArrangement = Arrangement.spacedBy(4.dp),
			) {
				items(
					items = filtered,
					key = { it.manga.id },
					contentType = { "podium_work_row" },
				) { item ->
					val isSelected = item.manga.id == selectedMangaId
					val coverRequest = remember(context, item.manga.coverUrl, thumbWidthPx, thumbHeightPx) {
						ImageRequest.Builder(context)
							.data(item.manga.coverUrl)
							.size(CoilSize(thumbWidthPx, thumbHeightPx))
							.crossfade(true)
							.build()
					}
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(12.dp))
							.background(if (isSelected) cs.primaryContainer.copy(alpha = 0.55f) else Color.Transparent)
							.clickable { selectedMangaId = item.manga.id }
							.padding(horizontal = 8.dp, vertical = 6.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(12.dp),
					) {
						AsyncImage(
							model = coverRequest,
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
									color = cs.onSurfaceVariant,
								)
							}
						}
						if (isSelected) {
							Icon(
								painter = painterResource(R.drawable.ic_check),
								contentDescription = stringResource(R.string.home_hub_selected_cd),
								tint = adaptiveGoldAccent(),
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
					Text(stringResource(R.string.home_hub_cancel), color = cs.onSurfaceVariant)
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
					Text(stringResource(R.string.home_hub_save_rank, selectedRank), fontWeight = FontWeight.SemiBold, color = cs.onPrimary)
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
					text = stringResource(type.titleRes),
					style = MaterialTheme.typography.titleLarge,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
					modifier = Modifier.weight(1f),
				)
				IconButton(onClick = onDismiss) {
					Icon(
						painter = painterResource(R.drawable.ic_close),
						contentDescription = stringResource(R.string.close),
						tint = cs.onSurface,
					)
				}
			}

			if (type == ShowcaseSeeAllType.AUTHORS) {
				if (state.allAuthors.isEmpty()) {
					ShowcaseCategoryEmptyCard(modifier = Modifier.padding(bottom = 16.dp))
				} else {
					val density = LocalDensity.current
					val avatarSizePx = with(density) { 64.dp.roundToPx() }
					val visibleAuthors = remember(state.allAuthors, visibleLimit) {
						state.allAuthors.take(visibleLimit)
					}
					val hasMoreAuthors = state.allAuthors.size > visibleAuthors.size
					LazyVerticalGrid(
						columns = GridCells.Fixed(3),
						verticalArrangement = Arrangement.spacedBy(14.dp),
						horizontalArrangement = Arrangement.spacedBy(10.dp),
						contentPadding = PaddingValues(bottom = 16.dp),
					) {
						items(
							items = visibleAuthors,
							key = { it.name },
							contentType = { "see_all_author_card" },
						) { author ->
							val avatarRequest = remember(context, author.avatarCoverUrl, avatarSizePx) {
								author.avatarCoverUrl?.takeIf { it.isNotBlank() }?.let { url ->
									ImageRequest.Builder(context)
										.data(url)
										.size(CoilSize(avatarSizePx, avatarSizePx))
										.crossfade(true)
										.build()
								}
							}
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
									if (avatarRequest != null) {
										AsyncImage(
											model = avatarRequest,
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
							item(
								span = { GridItemSpan(maxLineSpan) },
								key = "load_more_authors",
								contentType = "load_more_button",
							) {
								LoadMoreShowcaseButton(
									onClick = { visibleLimit += SHOWCASE_PAGE_SIZE },
								)
							}
						}
					}
				}
			} else {
				val workItems = remember(type, state.manga, state.novels, state.doujinsAndOneShots) {
					when (type) {
						ShowcaseSeeAllType.MANGA -> state.manga
						ShowcaseSeeAllType.NOVELS -> state.novels
						ShowcaseSeeAllType.DOUJINS -> state.doujinsAndOneShots
						ShowcaseSeeAllType.AUTHORS -> emptyList()
					}
				}
				if (workItems.isEmpty()) {
					ShowcaseCategoryEmptyCard(modifier = Modifier.padding(bottom = 16.dp))
				} else {
					val visibleWorks = remember(workItems, visibleLimit) {
						workItems.take(visibleLimit)
					}
					val hasMoreWorks = workItems.size > visibleWorks.size
					LazyVerticalGrid(
						columns = GridCells.Fixed(3),
						verticalArrangement = Arrangement.spacedBy(14.dp),
						horizontalArrangement = Arrangement.spacedBy(10.dp),
						contentPadding = PaddingValues(bottom = 16.dp),
					) {
						items(
							items = visibleWorks,
							key = { it.manga.id },
							contentType = { "see_all_work_card" },
						) { item ->
							ShowcaseWorkCard(
								item = item,
								showChapterCount = type != ShowcaseSeeAllType.DOUJINS,
								imageLoader = imageLoader,
								onClick = { onMangaClick(item.manga) },
							)
						}
						if (hasMoreWorks) {
							item(
								span = { GridItemSpan(maxLineSpan) },
								key = "load_more_works",
								contentType = "load_more_button",
							) {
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
				.clickable(onClick = onClick)
				.padding(horizontal = 24.dp, vertical = 11.dp),
			contentAlignment = Alignment.Center,
		) {
			Text(
				text = stringResource(R.string.home_hub_load_more_10),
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
	val totalReadingLabel = remember(author.readingTimeLabel, authorWorks) {
		author.readingTimeLabel
			?: org.koitharu.kotatsu.discovery.domain.formatShowcaseReadingTime(
				authorWorks.sumOf { it.readingTimeMs },
			)
	}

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
					val timePart = if (totalReadingLabel != null) {
						stringResource(R.string.home_hub_author_total_time, totalReadingLabel)
					} else {
						stringResource(R.string.home_hub_author_no_time)
					}
					val subtitle = if (authorWorks.isNotEmpty()) {
						val worksPart = if (authorWorks.size == 1) {
							stringResource(R.string.home_hub_work_count_one)
						} else {
							stringResource(R.string.home_hub_work_count_other, authorWorks.size)
						}
						"$timePart · $worksPart"
					} else {
						timePart
					}
					Text(
						text = subtitle,
						style = MaterialTheme.typography.bodySmall,
						color = cs.onSurfaceVariant,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
				IconButton(onClick = onDismiss) {
					Icon(
						painter = painterResource(R.drawable.ic_close),
						contentDescription = stringResource(R.string.close),
						tint = cs.onSurface,
					)
				}
			}

			HorizontalDivider(color = cs.onSurface.copy(alpha = 0.12f))

			if (authorWorks.isEmpty()) {
				Text(
					text = stringResource(R.string.home_hub_author_works_empty),
					style = MaterialTheme.typography.bodyMedium,
					color = cs.onSurfaceVariant,
					modifier = Modifier
						.fillMaxWidth()
						.padding(vertical = 24.dp),
					textAlign = TextAlign.Center,
				)
			} else {
				val density = LocalDensity.current
				val thumbWidthPx = with(density) { 48.dp.roundToPx() }
				val thumbHeightPx = with(density) { 68.dp.roundToPx() }
				LazyColumn(
					verticalArrangement = Arrangement.spacedBy(10.dp),
					contentPadding = PaddingValues(bottom = 16.dp),
				) {
					items(
						items = authorWorks,
						key = { it.manga.id },
						contentType = { "author_work_row" },
					) { item ->
						val coverRequest = remember(context, item.manga.coverUrl, thumbWidthPx, thumbHeightPx) {
							ImageRequest.Builder(context)
								.data(item.manga.coverUrl)
								.size(CoilSize(thumbWidthPx, thumbHeightPx))
								.crossfade(true)
								.build()
						}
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
								model = coverRequest,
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
											color = adaptiveGoldAccent(),
											maxLines = 1,
										)
									}
									item.readingTimeLabel?.let { timeLabel ->
										Text(
											text = timeLabel,
											style = MaterialTheme.typography.labelMedium,
											color = cs.onSurfaceVariant,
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
