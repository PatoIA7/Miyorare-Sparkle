package org.koitharu.kotatsu.discovery.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.FavouriteCategory
import org.koitharu.kotatsu.core.model.MangaNovelSection
import org.koitharu.kotatsu.core.prefs.ListMode
import org.koitharu.kotatsu.core.ui.LocalHazeState
import org.koitharu.kotatsu.core.ui.LocalSurfaceStyleConfig
import org.koitharu.kotatsu.core.ui.surfaceStyleFinish
import org.koitharu.kotatsu.details.domain.FavouriteReleasePredictionsUseCase
import org.koitharu.kotatsu.details.ui.detailsOverlayBorder
import org.koitharu.kotatsu.details.ui.detailsOverlayContainerColor
import org.koitharu.kotatsu.details.ui.prediction.ChapterReleasePredictionRoute
import org.koitharu.kotatsu.discovery.domain.CatalogAccountState
import org.koitharu.kotatsu.discovery.domain.CatalogFilter
import org.koitharu.kotatsu.discovery.domain.CatalogSectionKey
import org.koitharu.kotatsu.discovery.domain.CatalogTrackingEntry
import org.koitharu.kotatsu.discovery.domain.DiscoveryHubState
import org.koitharu.kotatsu.discovery.domain.HomeShowcaseState
import org.koitharu.kotatsu.discovery.domain.MangaBakaExploreType
import org.koitharu.kotatsu.discovery.domain.MangaBakaPersonalHomeState
import org.koitharu.kotatsu.discovery.domain.ShowcaseFormat
import org.koitharu.kotatsu.discovery.domain.TrackerCatalogKey
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.history.ui.NativeHistoryUiState
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.list.domain.ListSortOrder
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.readerjourney.domain.ReaderAchievementId
import org.koitharu.kotatsu.readerjourney.domain.ReaderJourneyCosmeticLoadout
import org.koitharu.kotatsu.readerjourney.domain.ReaderJourneyRules
import org.koitharu.kotatsu.readerjourney.domain.ReaderProfileSettings
import org.koitharu.kotatsu.readerjourney.ui.titleRes as rankTitleRes
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblerService
import org.koitharu.kotatsu.stats.domain.ReadingStats
import org.koitharu.kotatsu.stats.domain.StatsContentScope
import org.koitharu.kotatsu.stats.domain.StatsMatureMode
import org.koitharu.kotatsu.stats.domain.StatsPeriod
import org.koitharu.kotatsu.stats.domain.YearInReview
import org.koitharu.kotatsu.stats.ui.titleRes as achievementTitleRes
import java.time.Instant

enum class HomeHubMode(@androidx.annotation.StringRes val labelRes: Int) {
	SUMMARY(R.string.home_hub_mode_summary),
	HISTORY(R.string.history),
}

private enum class HomeSummaryTab(@androidx.annotation.StringRes val labelRes: Int) {
	GENERAL(R.string.home_hub_tab_general),
	TRENDING(R.string.home_hub_tab_trending),
	STATISTICS(R.string.home_hub_tab_statistics),
	SHOWCASE(R.string.home_hub_tab_showcase),
	ACHIEVEMENTS(R.string.home_hub_tab_achievements),
}

@Composable
fun HomeHubScreen(
	// Discovery / Trending state
	discoveryState: DiscoveryHubState,
	services: List<ScrobblerService>,
	imageLoader: ImageLoader,
	onProvider: (ScrobblerService) -> Unit,
	onFilter: (CatalogFilter) -> Unit,
	onRefresh: () -> Unit,
	onSearch: () -> Unit,
	onItem: (TrackerCatalogKey) -> Unit,
	onSection: (CatalogSectionKey) -> Unit,
	onAttribution: () -> Unit,
	scrollRequests: Flow<Unit>,
	showLocalSearch: Boolean,
	account: CatalogAccountState,
	knownTracking: Map<Long, CatalogTrackingEntry>,
	mangaBakaPersonal: MangaBakaPersonalHomeState,
	onAccountLogin: () -> Unit,
	onAccountProfile: () -> Unit,
	onAccountMyList: () -> Unit,
	onAccountManage: () -> Unit,
	onAccountLogout: () -> Unit,
	onMangaBakaPersonalRetry: () -> Unit,
	onMangaBakaReconnect: () -> Unit,
	onMangaBakaLibrarySeeAll: () -> Unit,
	onMangaBakaExploreType: (MangaBakaExploreType) -> Unit,
	onMangaBakaExploreSeeAll: (MangaBakaExploreType) -> Unit,
	// Profile & Reader Journey state
	stats: ReadingStats,
	statsLoading: Boolean,
	period: StatsPeriod,
	scope: StatsContentScope,
	matureMode: StatsMatureMode,
	categories: List<FavouriteCategory>,
	selectedCategories: Set<Long>,
	readerProfile: ReaderProfileSettings,
	yearInReview: YearInReview,
	onPeriodChange: (StatsPeriod) -> Unit,
	onScopeChange: (StatsContentScope) -> Unit,
	onMatureModeChange: (StatsMatureMode) -> Unit,
	onCategoryToggle: (FavouriteCategory) -> Unit,
	onCategoriesClear: () -> Unit,
	onProfileUpdate: (String, ReaderAchievementId?, List<ReaderAchievementId>) -> Unit,
	onDisplayNameUpdate: (String) -> Unit,
	onBannerUpdate: (Uri?) -> Unit,
	onAvatarUpdate: (Uri?) -> Unit,
	onCosmeticsUpdate: (ReaderJourneyCosmeticLoadout) -> Unit,
	onShareYearInReview: (YearInReview) -> Unit,
	onMangaClick: (Manga) -> Unit,
	// Upgraded Home Summary analytics
	summarySnapshot: HomeSummarySnapshot,
	summaryTimeframe: HomeSummaryTimeframe,
	onSummaryTimeframeChange: (HomeSummaryTimeframe) -> Unit,
	onUpdateAnnualGoal: (Int) -> Unit,
	// Phase 3 Showcase state
	showcaseState: HomeShowcaseState,
	onToggleShowcasePinWork: (Long, ShowcaseFormat) -> Unit,
	onToggleShowcasePinAuthor: (String) -> Unit,
	onSetShowcasePodiumSlot: (Int, Long?, String?) -> Unit,
	onResetShowcasePodium: () -> Unit,
	predictionsUseCase: FavouriteReleasePredictionsUseCase,
	// Native Compose History state & callbacks
	historyState: NativeHistoryUiState,
	onHistorySectionChange: (MangaNovelSection) -> Unit,
	onHistoryToggleFilter: (ListFilterOption) -> Unit,
	onHistoryCycleStatus: () -> Unit,
	onHistoryToggleDoujins: () -> Unit,
	onHistoryClearFilters: () -> Unit,
	onHistorySortChange: (ListSortOrder) -> Unit,
	onHistoryListModeChange: (ListMode) -> Unit,
	onHistoryClearAll: (Instant?) -> Unit,
	onHistoryRemoveNotFavorite: () -> Unit,
	onHistoryRemoveEntry: (Long) -> Unit,
	onHistoryToggleFavorite: (Manga) -> Unit,
	onHistoryResumeClick: (Manga) -> Unit,
	onHistoryLoadMore: () -> Unit,
	selectedHistoryIds: Set<Long> = emptySet(),
	canSaveOrFixSelectedHistory: Boolean = false,
	onHistoryToggleSelection: (Long) -> Unit = {},
	onHistoryStartSelection: (Long) -> Unit = {},
	onHistoryClearSelection: () -> Unit = {},
	onHistoryShareSelected: () -> Unit = {},
	onHistoryRemoveSelected: () -> Unit = {},
	onHistorySaveSelected: () -> Unit = {},
	onHistoryAddToFavoritesSelected: () -> Unit = {},
	onHistoryFixSelected: () -> Unit = {},
	onHistoryMarkCompletedSelected: () -> Unit = {},
	historySortDialogRequest: Int = 0,
	historyClearDialogRequest: Int = 0,
	historyDisplayDialogRequest: Int = 0,
	onModeChange: (HomeHubMode) -> Unit = {},
) {
	var mode by rememberSaveable { mutableStateOf(HomeHubMode.SUMMARY) }
	var summaryTab by rememberSaveable { mutableStateOf(HomeSummaryTab.GENERAL) }
	var showEditDialog by rememberSaveable { mutableStateOf(false) }
	var showCalendarSheet by rememberSaveable { mutableStateOf(false) }
	val isHistorySelectionActive = mode == HomeHubMode.HISTORY && selectedHistoryIds.isNotEmpty()

	BackHandler(enabled = isHistorySelectionActive) {
		onHistoryClearSelection()
	}

	LaunchedEffect(mode) {
		onModeChange(mode)
	}

	val density = LocalDensity.current
	var headerHeightPx by remember { mutableFloatStateOf(0f) }
	var headerOffsetPx by remember { mutableFloatStateOf(0f) }

	val nestedScrollConnection = remember {
		object : NestedScrollConnection {
			override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
				val delta = available.y
				if (delta < 0f && headerHeightPx > 0f) {
					val newOffset = (headerOffsetPx + delta).coerceIn(-headerHeightPx, 0f)
					val consumed = newOffset - headerOffsetPx
					headerOffsetPx = newOffset
					if (consumed != 0f) return Offset(0f, consumed)
				}
				return Offset.Zero
			}

			override fun onPostScroll(
				consumed: Offset,
				available: Offset,
				source: NestedScrollSource,
			): Offset {
				val delta = available.y
				if (delta > 0f && headerOffsetPx < 0f) {
					val newOffset = (headerOffsetPx + delta).coerceIn(-headerHeightPx, 0f)
					val taken = newOffset - headerOffsetPx
					headerOffsetPx = newOffset
					if (taken != 0f) return Offset(0f, taken)
				}
				return Offset.Zero
			}
		}
	}

	val collapseFraction = if (headerHeightPx > 0f) (-headerOffsetPx / headerHeightPx).coerceIn(0f, 1f) else 0f
	val visibleHeaderHeightDp = with(density) { (headerHeightPx + headerOffsetPx).coerceAtLeast(0f).toDp() }
	val bottomInset = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

	val backgroundColor = MaterialTheme.colorScheme.background

	CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
		Column(
			modifier = Modifier
				.fillMaxSize()
				.background(backgroundColor)
				.nestedScroll(nestedScrollConnection),
		) {
			// Collapsible Profile Header
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.then(
						if (headerHeightPx > 0f) Modifier.height(visibleHeaderHeightDp)
						else Modifier.wrapContentHeight(),
					)
					.clip(RoundedCornerShape(0.dp)),
			) {
				ProfileHubHeader(
					profile = readerProfile,
					stats = stats,
					imageLoader = imageLoader,
					onEditClick = { showEditDialog = true },
					modifier = Modifier
						.fillMaxWidth()
						.wrapContentHeight(align = Alignment.Top, unbounded = true)
						.onSizeChanged { size ->
							if (size.height > 0 && headerOffsetPx == 0f) {
								headerHeightPx = size.height.toFloat()
							}
						}
						.offset { IntOffset(0, headerOffsetPx.roundToInt()) }
						.graphicsLayer { alpha = 1f - collapseFraction * 0.65f },
				)
			}

			// Top Mode Switcher: Summary / History (replaced by contextual bar during History selection)
			if (isHistorySelectionActive) {
				HistorySelectionActionBar(
					selectedCount = selectedHistoryIds.size,
					canSaveOrFix = canSaveOrFixSelectedHistory,
					onClose = onHistoryClearSelection,
					onShare = onHistoryShareSelected,
					onRemove = onHistoryRemoveSelected,
					onSave = onHistorySaveSelected,
					onAddToFavorites = onHistoryAddToFavoritesSelected,
					onFix = onHistoryFixSelected,
					onMarkCompleted = onHistoryMarkCompletedSelected,
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp, vertical = 8.dp),
				)
			} else {
				HomeModeSwitcher(
					selected = mode,
					onSelect = { mode = it },
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp, vertical = 8.dp),
				)
			}

			// Content area
			when (mode) {
				HomeHubMode.SUMMARY -> {
					HomeSummarySubTabs(
						selected = summaryTab,
						onSelect = { summaryTab = it },
						modifier = Modifier
							.fillMaxWidth()
							.padding(bottom = 6.dp),
					)

					Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
						when (summaryTab) {
							HomeSummaryTab.GENERAL -> {
								HomeGeneralTab(
									snapshot = summarySnapshot,
									stats = stats,
									profile = readerProfile,
									imageLoader = imageLoader,
									bottomInset = bottomInset,
									onOpenShowcase = { summaryTab = HomeSummaryTab.SHOWCASE },
									onOpenAchievements = { summaryTab = HomeSummaryTab.ACHIEVEMENTS },
									onOpenStatistics = { summaryTab = HomeSummaryTab.STATISTICS },
									onOpenCalendar = { showCalendarSheet = true },
									onMangaClick = onMangaClick,
									onUpdateAnnualGoal = onUpdateAnnualGoal,
								)
							}

							HomeSummaryTab.TRENDING -> {
								DiscoveryHubScreen(
									state = discoveryState,
									services = services,
									imageLoader = imageLoader,
									onProvider = onProvider,
									onFilter = onFilter,
									onRefresh = onRefresh,
									onSearch = onSearch,
									onItem = onItem,
									onSection = onSection,
									onAttribution = onAttribution,
									scrollRequests = scrollRequests,
									showLocalSearch = showLocalSearch,
									account = account,
									knownTracking = knownTracking,
									mangaBakaPersonal = mangaBakaPersonal,
									onAccountLogin = onAccountLogin,
									onAccountProfile = onAccountProfile,
									onAccountMyList = onAccountMyList,
									onAccountManage = onAccountManage,
									onAccountLogout = onAccountLogout,
									onMangaBakaPersonalRetry = onMangaBakaPersonalRetry,
									onMangaBakaReconnect = onMangaBakaReconnect,
									onMangaBakaLibrarySeeAll = onMangaBakaLibrarySeeAll,
									onMangaBakaExploreType = onMangaBakaExploreType,
									onMangaBakaExploreSeeAll = onMangaBakaExploreSeeAll,
								)
							}

							HomeSummaryTab.STATISTICS -> {
								HomeStatisticsTab(
									snapshot = summarySnapshot,
									selectedTimeframe = summaryTimeframe,
									onTimeframeSelect = onSummaryTimeframeChange,
									bottomInset = bottomInset,
								)
							}

							HomeSummaryTab.SHOWCASE -> {
								HomeShowcaseScreen(
									state = showcaseState,
									imageLoader = imageLoader,
									bottomInset = bottomInset,
									onMangaClick = onMangaClick,
									onTogglePinWork = onToggleShowcasePinWork,
									onTogglePinAuthor = onToggleShowcasePinAuthor,
									onSetPodiumSlot = onSetShowcasePodiumSlot,
									onResetPodium = onResetShowcasePodium,
									modifier = Modifier.fillMaxSize(),
								)
							}

							HomeSummaryTab.ACHIEVEMENTS -> {
								HomeAchievementsTab(
									stats = stats,
									bottomInset = bottomInset,
								)
							}
						}
					}
				}

				HomeHubMode.HISTORY -> {
					Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
						HomeHistoryContent(
							state = historyState,
							imageLoader = imageLoader,
							bottomInset = bottomInset,
							onSectionChange = onHistorySectionChange,
							onToggleFilter = onHistoryToggleFilter,
							onCycleStatus = onHistoryCycleStatus,
							onToggleDoujins = onHistoryToggleDoujins,
							onClearFilters = onHistoryClearFilters,
							onSortChange = onHistorySortChange,
							onListModeChange = onHistoryListModeChange,
							onClearHistory = onHistoryClearAll,
							onRemoveNotFavorite = onHistoryRemoveNotFavorite,
							onRemoveEntry = onHistoryRemoveEntry,
							onToggleFavorite = onHistoryToggleFavorite,
							onMangaClick = onMangaClick,
							onResumeClick = onHistoryResumeClick,
							onLoadMore = onHistoryLoadMore,
							selectedIds = selectedHistoryIds,
							onToggleSelection = onHistoryToggleSelection,
							onStartSelection = onHistoryStartSelection,
							sortDialogRequest = historySortDialogRequest,
							clearDialogRequest = historyClearDialogRequest,
							displayDialogRequest = historyDisplayDialogRequest,
						)
					}
				}
			}
		}
	}

	if (showEditDialog) {
		EditLocalProfileSheet(
			profile = readerProfile,
			imageLoader = imageLoader,
			onDismiss = { showEditDialog = false },
			onSaveName = { name ->
				onDisplayNameUpdate(name)
				showEditDialog = false
			},
			onPickBanner = onBannerUpdate,
			onPickAvatar = onAvatarUpdate,
		)
	}

	if (showCalendarSheet) {
		ChapterReleasePredictionRoute(
			originMangaId = -1L,
			origin = null,
			space = FavouriteSpace.NORMAL,
			canReadFavourites = true,
			useCase = predictionsUseCase,
			originTitle = null,
			onCheckLatestChapters = null,
			onReloadChapterList = {},
			imageLoader = imageLoader,
			onDismiss = { showCalendarSheet = false },
			applyGlobalSurfaceStyle = true,
		)
	}
}

@Composable
private fun Modifier.hubSurface(
	shape: Shape,
	baseColor: Color = MaterialTheme.colorScheme.surfaceContainer,
	accent: Color = MaterialTheme.colorScheme.primary,
): Modifier {
	val config = LocalSurfaceStyleConfig.current
	val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
	val resolvedBase = if (darkTheme && MaterialTheme.colorScheme.background == Color.Black) {
		Color(0xFF121216)
	} else {
		baseColor
	}
	return clip(shape).surfaceStyleFinish(
		config = config,
		baseColor = resolvedBase,
		shape = shape,
		darkTheme = darkTheme,
		accent = accent,
		isFloatingNavBar = false,
		hazeState = LocalHazeState.current,
	)
}

@Composable
private fun ProfileHubHeader(
	profile: ReaderProfileSettings,
	stats: ReadingStats,
	imageLoader: ImageLoader,
	onEditClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val context = LocalContext.current
	val density = LocalDensity.current
	val cs = MaterialTheme.colorScheme
	val progress = remember(stats.lifetimeXp) { ReaderJourneyRules.progress(stats.lifetimeXp) }
	val selectedTitle = remember(profile.selectedTitle, stats.achievements) {
		profile.selectedTitle
			?.takeIf { selected -> stats.achievements.any { it.id == selected && it.isUnlocked } }
	}
	val titleText = selectedTitle?.let { stringResource(it.achievementTitleRes) }
		?: stringResource(progress.rank.rankTitleRes)
	val displayName = profile.displayName.ifBlank { stringResource(R.string.home_hub_default_reader_name) }
	val streakDays = stats.currentStreak

	val bannerHeight = 132.dp
	val avatarSize = 80.dp
	val bannerHeightPx = with(density) { bannerHeight.roundToPx() }
	val bannerWidthPx = context.resources.displayMetrics.widthPixels.coerceAtMost(1080)
	val avatarSizePx = with(density) { avatarSize.roundToPx() }
	val bannerRequest = remember(context, profile.bannerUri, bannerWidthPx, bannerHeightPx) {
		profile.bannerUri?.takeIf { it.isNotBlank() }?.let { uri ->
			ImageRequest.Builder(context)
				.data(uri)
				.size(Size(bannerWidthPx, bannerHeightPx))
				.crossfade(true)
				.build()
		}
	}
	val avatarRequest = remember(context, profile.avatarUri, avatarSizePx) {
		profile.avatarUri?.takeIf { it.isNotBlank() }?.let { uri ->
			ImageRequest.Builder(context)
				.data(uri)
				.size(Size(avatarSizePx, avatarSizePx))
				.crossfade(true)
				.build()
		}
	}

	Column(modifier = modifier.background(cs.background)) {
		Box(modifier = Modifier.fillMaxWidth().height(bannerHeight + avatarSize / 2)) {
			// Wide Banner Image or dark fallback gradient
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.height(bannerHeight)
					.background(
						Brush.verticalGradient(
							colors = listOf(
								cs.primary.copy(alpha = 0.28f),
								cs.surfaceContainerHigh.copy(alpha = 0.65f),
								cs.background,
							),
						),
					),
			) {
				if (bannerRequest != null) {
					AsyncImage(
						model = bannerRequest,
						imageLoader = imageLoader,
						contentDescription = stringResource(R.string.home_hub_profile_banner_cd),
						contentScale = ContentScale.Crop,
						modifier = Modifier.fillMaxSize(),
					)
				}
				// Subtle bottom scrim so overlapping avatar & text always have high contrast
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.height(56.dp)
						.align(Alignment.BottomCenter)
						.background(
							Brush.verticalGradient(
								colors = listOf(Color.Transparent, cs.background.copy(alpha = 0.92f)),
							),
						),
				)
			}

			// Overlapping circular Avatar
			Box(
				modifier = Modifier
					.padding(start = 16.dp)
					.size(avatarSize)
					.align(Alignment.BottomStart)
					.clip(CircleShape)
					.background(cs.surfaceContainerHigh)
					.border(2.5.dp, cs.background, CircleShape),
				contentAlignment = Alignment.Center,
			) {
				if (avatarRequest != null) {
					AsyncImage(
						model = avatarRequest,
						imageLoader = imageLoader,
						contentDescription = stringResource(R.string.home_hub_profile_avatar_cd),
						contentScale = ContentScale.Crop,
						modifier = Modifier.fillMaxSize().clip(CircleShape),
					)
				} else {
					Box(
						modifier = Modifier
							.fillMaxSize()
							.background(
								Brush.linearGradient(
									colors = listOf(
										cs.primary.copy(alpha = 0.35f),
										cs.tertiary.copy(alpha = 0.25f),
									),
								),
							),
						contentAlignment = Alignment.Center,
					) {
						Text(
							text = profile.initial,
							style = MaterialTheme.typography.headlineMedium,
							fontWeight = FontWeight.Bold,
							color = cs.onSurface,
						)
					}
				}
			}

			// Edit pill button on the right
			Row(
				modifier = Modifier
					.align(Alignment.BottomEnd)
					.padding(end = 16.dp, bottom = 6.dp)
					.hubSurface(shape = RoundedCornerShape(50))
					.clickable(onClick = onEditClick)
					.padding(horizontal = 16.dp, vertical = 8.dp),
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
					text = stringResource(R.string.edit),
					style = MaterialTheme.typography.labelLarge,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurface,
				)
			}
		}

		// Name, Title pill, Streak badge, Level + XP progress bar
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp, vertical = 8.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Text(
					text = displayName,
					style = MaterialTheme.typography.titleLarge,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.weight(1f, fill = false),
				)
				// Daily Streak badge
				Row(
					modifier = Modifier
						.hubSurface(
							shape = RoundedCornerShape(50),
							accent = cs.primary,
						)
						.padding(horizontal = 10.dp, vertical = 4.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(3.dp),
				) {
					Text(
						text = "🔥",
						fontSize = 12.sp,
					)
					Text(
						text = stringResource(R.string.home_hub_streak_days, streakDays),
						style = MaterialTheme.typography.labelMedium,
						fontWeight = FontWeight.SemiBold,
						color = cs.onSurface,
					)
				}
			}

			// Active Reader Title pill + XP summary aligned side-by-side without clipping
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(10.dp),
			) {
				Text(
					text = titleText,
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold,
					color = cs.onSurface,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier
						.hubSurface(
							shape = RoundedCornerShape(50),
							accent = cs.primary,
						)
						.padding(horizontal = 10.dp, vertical = 5.dp),
				)
				Spacer(modifier = Modifier.weight(1f))
				val xpLabel = progress.xpForNextLevel?.let { next ->
					"${progress.xpIntoLevel} / $next XP"
				} ?: "${progress.lifetimeXp} XP"
				Text(
					text = xpLabel,
					style = MaterialTheme.typography.labelMedium,
					color = cs.onSurfaceVariant,
					maxLines = 1,
					modifier = Modifier.padding(vertical = 2.dp),
				)
			}

			// Level + XP progress bar
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.padding(bottom = 4.dp),
				verticalArrangement = Arrangement.spacedBy(5.dp),
			) {
				Text(
					text = stringResource(R.string.home_hub_level_format, progress.level),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.Bold,
					color = cs.onSurface,
					maxLines = 1,
					modifier = Modifier.padding(horizontal = 2.dp),
				)
				LinearProgressIndicator(
					progress = { progress.levelFraction },
					modifier = Modifier
						.fillMaxWidth()
						.height(6.dp)
						.clip(RoundedCornerShape(50)),
					color = cs.primary,
					trackColor = cs.surfaceContainerHighest.copy(alpha = 0.65f),
					strokeCap = StrokeCap.Round,
				)
			}
		}
	}
}

@Composable
private fun HomeModeSwitcher(
	selected: HomeHubMode,
	onSelect: (HomeHubMode) -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val containerShape = RoundedCornerShape(50)
	Row(
		modifier = modifier
			.hubSurface(shape = containerShape)
			.padding(4.dp),
		horizontalArrangement = Arrangement.spacedBy(4.dp),
	) {
		HomeHubMode.entries.forEach { entry ->
			val isSelected = entry == selected
			val pillShape = RoundedCornerShape(50)
			Box(
				modifier = Modifier
					.weight(1f)
					.clip(pillShape)
					.background(
						if (isSelected) cs.primary else Color.Transparent,
						shape = pillShape,
					)
					.clickable { onSelect(entry) }
					.padding(vertical = 10.dp),
				contentAlignment = Alignment.Center,
			) {
				Text(
					text = stringResource(entry.labelRes),
					style = MaterialTheme.typography.labelLarge,
					fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
					color = if (isSelected) cs.onPrimary else cs.onSurfaceVariant,
					maxLines = 1,
				)
			}
		}
	}
}

@Composable
private fun HistorySelectionActionBar(
	selectedCount: Int,
	canSaveOrFix: Boolean,
	onClose: () -> Unit,
	onShare: () -> Unit,
	onRemove: () -> Unit,
	onSave: () -> Unit,
	onAddToFavorites: () -> Unit,
	onFix: () -> Unit,
	onMarkCompleted: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	val surfaceConfig = LocalSurfaceStyleConfig.current
	val darkTheme = cs.background.luminance() < 0.5f
	var menuExpanded by remember { mutableStateOf(false) }
	val barShape = RoundedCornerShape(50)

	Row(
		modifier = modifier
			.hubSurface(shape = barShape, accent = cs.primary)
			.padding(horizontal = 6.dp, vertical = 2.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		IconButton(onClick = onClose) {
			Icon(
				painter = painterResource(R.drawable.ic_close),
				contentDescription = stringResource(R.string.close),
				tint = cs.onSurface,
				modifier = Modifier.size(22.dp),
			)
		}

		Text(
			text = selectedCount.toString(),
			style = MaterialTheme.typography.titleMedium,
			fontWeight = FontWeight.Bold,
			color = cs.onSurface,
			maxLines = 1,
			modifier = Modifier.padding(horizontal = 4.dp),
		)

		Spacer(modifier = Modifier.weight(1f))

		IconButton(onClick = onShare) {
			Icon(
				painter = painterResource(R.drawable.ic_share),
				contentDescription = stringResource(R.string.share),
				tint = cs.onSurface,
				modifier = Modifier.size(21.dp),
			)
		}

		IconButton(onClick = onRemove) {
			Icon(
				painter = painterResource(R.drawable.ic_delete),
				contentDescription = stringResource(R.string.remove),
				tint = cs.onSurface,
				modifier = Modifier.size(21.dp),
			)
		}

		Box {
			IconButton(onClick = { menuExpanded = true }) {
				Icon(
					painter = painterResource(R.drawable.ic_more_vert),
					contentDescription = stringResource(R.string.more),
					tint = cs.onSurface,
					modifier = Modifier.size(21.dp),
				)
			}

			DropdownMenu(
				expanded = menuExpanded,
				onDismissRequest = { menuExpanded = false },
				tonalElevation = 0.dp,
				shadowElevation = if (surfaceConfig.entireUi.isGlass) 2.dp else 4.dp,
				containerColor = surfaceConfig.detailsOverlayContainerColor(
					baseColor = if (darkTheme && cs.background == Color.Black) Color(0xFF16161B) else cs.surfaceContainer,
					darkTheme = darkTheme,
					accent = cs.primary,
					hasScrim = false,
				),
				border = surfaceConfig.detailsOverlayBorder(
					darkTheme = darkTheme,
					accent = cs.primary,
				),
			) {
				if (canSaveOrFix) {
					DropdownMenuItem(
						text = {
							Text(
								text = stringResource(R.string.save),
								color = cs.onSurface,
							)
						},
						leadingIcon = {
							Icon(
								painter = painterResource(R.drawable.ic_save),
								contentDescription = null,
								tint = cs.onSurface,
								modifier = Modifier.size(20.dp),
							)
						},
						onClick = {
							menuExpanded = false
							onSave()
						},
					)
				}

				DropdownMenuItem(
					text = {
						Text(
							text = stringResource(R.string.add_to_favourites),
							color = cs.onSurface,
						)
					},
					leadingIcon = {
						Icon(
							painter = painterResource(R.drawable.ic_heart_outline),
							contentDescription = null,
							tint = cs.onSurface,
							modifier = Modifier.size(20.dp),
						)
					},
					onClick = {
						menuExpanded = false
						onAddToFavorites()
					},
				)

				if (canSaveOrFix) {
					DropdownMenuItem(
						text = {
							Text(
								text = stringResource(R.string.fix),
								color = cs.onSurface,
							)
						},
						leadingIcon = {
							Icon(
								painter = painterResource(R.drawable.ic_auto_fix),
								contentDescription = null,
								tint = cs.onSurface,
								modifier = Modifier.size(20.dp),
							)
						},
						onClick = {
							menuExpanded = false
							onFix()
						},
					)
				}

				DropdownMenuItem(
					text = {
						Text(
							text = stringResource(R.string.mark_as_completed),
							color = cs.onSurface,
						)
					},
					leadingIcon = {
						Icon(
							painter = painterResource(R.drawable.ic_eye_check),
							contentDescription = null,
							tint = cs.onSurface,
							modifier = Modifier.size(20.dp),
						)
					},
					onClick = {
						menuExpanded = false
						onMarkCompleted()
					},
				)
			}
		}
	}
}

@Composable
private fun HomeSummarySubTabs(
	selected: HomeSummaryTab,
	onSelect: (HomeSummaryTab) -> Unit,
	modifier: Modifier = Modifier,
) {
	val cs = MaterialTheme.colorScheme
	Row(
		modifier = modifier
			.horizontalScroll(rememberScrollState())
			.padding(horizontal = 16.dp),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
	) {
		HomeSummaryTab.entries.forEach { tab ->
			val isSelected = tab == selected
			val shape = RoundedCornerShape(50)
			Box(
				modifier = Modifier
					.then(
						if (isSelected) {
							Modifier
								.clip(shape)
								.background(cs.primaryContainer, shape)
						} else {
							Modifier.hubSurface(shape = shape)
						},
					)
					.clickable { onSelect(tab) }
					.padding(horizontal = 14.dp, vertical = 8.dp),
				contentAlignment = Alignment.Center,
			) {
				Text(
					text = stringResource(tab.labelRes),
					style = MaterialTheme.typography.labelLarge,
					fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
					color = if (isSelected) cs.onPrimaryContainer else cs.onSurfaceVariant,
					maxLines = 1,
				)
			}
		}
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditLocalProfileSheet(
	profile: ReaderProfileSettings,
	imageLoader: ImageLoader,
	onDismiss: () -> Unit,
	onSaveName: (String) -> Unit,
	onPickBanner: (Uri?) -> Unit,
	onPickAvatar: (Uri?) -> Unit,
) {
	val context = LocalContext.current
	val density = LocalDensity.current
	val cs = MaterialTheme.colorScheme
	val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
	var nameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }

	val bannerPreviewWidthPx = context.resources.displayMetrics.widthPixels.coerceAtMost(960)
	val bannerPreviewHeightPx = with(density) { 92.dp.roundToPx() }
	val avatarPreviewSizePx = with(density) { 64.dp.roundToPx() }
	val bannerPreviewRequest = remember(context, profile.bannerUri, bannerPreviewWidthPx, bannerPreviewHeightPx) {
		profile.bannerUri?.takeIf { it.isNotBlank() }?.let { uri ->
			ImageRequest.Builder(context)
				.data(uri)
				.size(Size(bannerPreviewWidthPx, bannerPreviewHeightPx))
				.crossfade(true)
				.build()
		}
	}
	val avatarPreviewRequest = remember(context, profile.avatarUri, avatarPreviewSizePx) {
		profile.avatarUri?.takeIf { it.isNotBlank() }?.let { uri ->
			ImageRequest.Builder(context)
				.data(uri)
				.size(Size(avatarPreviewSizePx, avatarPreviewSizePx))
				.crossfade(true)
				.build()
		}
	}

	val bannerLauncher = rememberLauncherForActivityResult(
		contract = ActivityResultContracts.PickVisualMedia(),
	) { uri ->
		if (uri != null) onPickBanner(uri)
	}
	val avatarLauncher = rememberLauncherForActivityResult(
		contract = ActivityResultContracts.PickVisualMedia(),
	) { uri ->
		if (uri != null) onPickAvatar(uri)
	}

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		sheetState = sheetState,
		containerColor = Color.Transparent,
		contentColor = cs.onSurface,
		dragHandle = null,
	) {
		val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.hubSurface(shape = sheetShape)
				.padding(horizontal = 20.dp, vertical = 20.dp)
				.padding(bottom = 12.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Text(
				text = stringResource(R.string.home_hub_edit_profile),
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = cs.onSurface,
			)

			// Banner preview & picker
			Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Text(
					text = stringResource(R.string.home_hub_banner_image),
					style = MaterialTheme.typography.labelLarge,
					color = cs.onSurfaceVariant,
				)
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.height(92.dp)
						.hubSurface(shape = RoundedCornerShape(16.dp))
						.clickable {
							bannerLauncher.launch(
								PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
							)
						},
					contentAlignment = Alignment.Center,
				) {
					if (bannerPreviewRequest != null) {
						AsyncImage(
							model = bannerPreviewRequest,
							imageLoader = imageLoader,
							contentDescription = stringResource(R.string.home_hub_banner_preview_cd),
							contentScale = ContentScale.Crop,
							modifier = Modifier.fillMaxSize(),
						)
					} else {
						Text(
							text = stringResource(R.string.home_hub_tap_choose_banner),
							style = MaterialTheme.typography.bodyMedium,
							color = cs.onSurfaceVariant,
						)
					}
				}
				if (!profile.bannerUri.isNullOrBlank()) {
					TextButton(onClick = { onPickBanner(null) }) {
						Text(stringResource(R.string.home_hub_remove_banner), color = cs.onSurface)
					}
				}
			}

			// Avatar preview & picker
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(14.dp),
			) {
				Box(
					modifier = Modifier
						.size(64.dp)
						.clip(CircleShape)
						.background(cs.surfaceContainerHigh)
						.clickable {
							avatarLauncher.launch(
								PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
							)
						},
					contentAlignment = Alignment.Center,
				) {
					if (avatarPreviewRequest != null) {
						AsyncImage(
							model = avatarPreviewRequest,
							imageLoader = imageLoader,
							contentDescription = stringResource(R.string.home_hub_avatar_preview_cd),
							contentScale = ContentScale.Crop,
							modifier = Modifier.fillMaxSize().clip(CircleShape),
						)
					} else {
						Text(
							text = profile.initial,
							style = MaterialTheme.typography.titleLarge,
							fontWeight = FontWeight.Bold,
							color = cs.onSurface,
						)
					}
				}
				Column(modifier = Modifier.weight(1f)) {
					TextButton(
						onClick = {
							avatarLauncher.launch(
								PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
							)
						},
					) {
						Text(stringResource(R.string.home_hub_change_avatar), color = cs.onSurface)
					}
					if (!profile.avatarUri.isNullOrBlank()) {
						TextButton(onClick = { onPickAvatar(null) }) {
							Text(stringResource(R.string.home_hub_remove_avatar), color = cs.onSurface)
						}
					}
				}
			}

			// Display Name
			OutlinedTextField(
				value = nameInput,
				onValueChange = { nameInput = it.take(40) },
				label = { Text(stringResource(R.string.home_hub_display_name), color = cs.onSurfaceVariant) },
				placeholder = { Text(stringResource(R.string.home_hub_default_reader_name), color = cs.onSurfaceVariant) },
				singleLine = true,
				modifier = Modifier.fillMaxWidth(),
			)

			// Actions
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.End,
				verticalAlignment = Alignment.CenterVertically,
			) {
				TextButton(
					onClick = onDismiss,
					modifier = Modifier.heightIn(min = 48.dp),
				) {
					Text(stringResource(R.string.home_hub_cancel), color = cs.onSurfaceVariant)
				}
				Spacer(modifier = Modifier.width(8.dp))
				Button(
					onClick = { onSaveName(nameInput) },
					modifier = Modifier.heightIn(min = 48.dp),
				) {
					Text(stringResource(R.string.save), color = cs.onPrimary)
				}
			}
		}
	}
}
