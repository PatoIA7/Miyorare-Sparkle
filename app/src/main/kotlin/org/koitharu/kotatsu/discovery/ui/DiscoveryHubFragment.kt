package org.koitharu.kotatsu.discovery.ui

import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.MenuProvider
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil3.ImageLoader
import com.google.android.material.button.MaterialButton
import com.google.android.material.search.SearchBar
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.alternatives.ui.AutoFixService
import org.koitharu.kotatsu.core.model.MangaNovelSection
import org.koitharu.kotatsu.core.model.isLocal
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.core.ui.util.ReversibleActionObserver
import org.koitharu.kotatsu.core.util.ShareHelper
import org.koitharu.kotatsu.core.util.ext.getDisplayMessage
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.history.ui.HistoryListViewModel
import org.koitharu.kotatsu.list.domain.ListFilterOption
import org.koitharu.kotatsu.main.ui.MainActivity
import org.koitharu.kotatsu.main.ui.hasSharedSearchBar
import org.koitharu.kotatsu.main.ui.installSharedSearchBarOwner
import org.koitharu.kotatsu.main.ui.ownsSharedSearchBar
import org.koitharu.kotatsu.main.ui.releaseSharedSearchBarOwner
import org.koitharu.kotatsu.main.ui.updateSharedSearchBarHint
import org.koitharu.kotatsu.scrobbling.common.domain.model.ScrobblerService
import org.koitharu.kotatsu.scrobbling.common.ui.ScrobblerAuthHelper
import org.koitharu.kotatsu.settings.compose.MiyorareTheme
import org.koitharu.kotatsu.stats.domain.YearInReview
import org.koitharu.kotatsu.stats.share.YearInReviewShareCard
import org.koitharu.kotatsu.stats.ui.StatsViewModel
import javax.inject.Inject

@AndroidEntryPoint
class DiscoveryHubFragment : Fragment() {
	@Inject lateinit var imageLoader: ImageLoader
	@Inject lateinit var scrobblerAuthHelper: ScrobblerAuthHelper
	private val viewModel by viewModels<DiscoveryHubViewModel>()
	private val statsViewModel by viewModels<StatsViewModel>()
	private val homeSummaryViewModel by viewModels<HomeSummaryViewModel>()
	private val historyViewModel by viewModels<HistoryListViewModel>()
	private val scrollRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

	private var activeMode: HomeHubMode = HomeHubMode.SUMMARY
	private var inlineSearchEdit: AppCompatEditText? = null
	private var inlineSearchActive = false
	private var searchBackCallback: OnBackPressedCallback? = null
	private val historySortDialogRequest = mutableIntStateOf(0)
	private val historyClearDialogRequest = mutableIntStateOf(0)
	private val historyDisplayDialogRequest = mutableIntStateOf(0)
	private val selectedHistoryIds = mutableStateOf<Set<Long>>(emptySet())

	fun scrollToTop() { scrollRequests.tryEmit(Unit) }

	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = ComposeView(requireContext()).apply {
		id = R.id.discovery_hub_compose
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent { MiyorareTheme {
			CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
				val state by viewModel.state.collectAsState()
				val account by viewModel.account.collectAsState()
				val knownTracking by viewModel.knownTracking.collectAsState()
				val mangaBakaPersonal by viewModel.mangaBakaPersonal.collectAsState()
				val stats by statsViewModel.stats.collectAsState()
				val statsLoading by statsViewModel.isLoading.collectAsState()
				val period by statsViewModel.period.collectAsState()
				val scope by statsViewModel.scope.collectAsState()
				val matureMode by statsViewModel.matureMode.collectAsState()
				val selectedCategories by statsViewModel.selectedCategories.collectAsState()
				val categories by statsViewModel.favoriteCategories.collectAsState(emptyList())
				val readerProfile by statsViewModel.readerProfile.collectAsState()
				val yearInReview by statsViewModel.yearInReview.collectAsState()
				val summarySnapshot by homeSummaryViewModel.snapshot.collectAsState()
				val summaryTimeframe by homeSummaryViewModel.timeframe.collectAsState()
				val showcaseState by homeSummaryViewModel.showcaseState.collectAsState()
				val historyState by historyViewModel.nativeHistoryState.collectAsState()
				HomeHubScreen(
					discoveryState = state,
					services = viewModel.services,
					imageLoader = imageLoader,
					onProvider = viewModel::selectProvider,
					onFilter = viewModel::selectFilter,
					onRefresh = viewModel::refresh,
					onSearch = ::openTrackerSearch,
					onItem = { startActivity(TrackerCatalogActivity.detailsIntent(requireContext(), it)) },
					onSection = { startActivity(TrackerCatalogActivity.sectionIntent(requireContext(), it)) },
					onAttribution = { router.openExternalBrowser(providerHome(state.request.service)) },
					scrollRequests = scrollRequests,
					showLocalSearch = (activity as? MainActivity)?.hasSharedSearchBar() != true,
					account = account,
					knownTracking = knownTracking,
					mangaBakaPersonal = mangaBakaPersonal,
					onAccountLogin = { startAccountAuth(state.request.service) },
					onAccountProfile = { account.profileUrl?.let(router::openExternalBrowser) },
					onAccountMyList = { router.openScrobblerSettings(state.request.service) },
					onAccountManage = router::openSettings,
					onAccountLogout = viewModel::logoutAccount,
					onMangaBakaPersonalRetry = viewModel::retryMangaBakaPersonal,
					onMangaBakaReconnect = { startAccountAuth(ScrobblerService.MANGABAKA) },
					onMangaBakaLibrarySeeAll = {
						startActivity(TrackerCatalogActivity.mangaBakaLibraryIntent(requireContext(), state.request.filter))
					},
					onMangaBakaExploreType = viewModel::selectMangaBakaExploreType,
					onMangaBakaExploreSeeAll = { type ->
						startActivity(TrackerCatalogActivity.mangaBakaExploreIntent(requireContext(), type))
					},
					stats = stats,
					statsLoading = statsLoading,
					period = period,
					scope = scope,
					matureMode = matureMode,
					categories = categories,
					selectedCategories = selectedCategories,
					readerProfile = readerProfile,
					yearInReview = yearInReview,
					onPeriodChange = { statsViewModel.period.value = it },
					onScopeChange = { statsViewModel.scope.value = it },
					onMatureModeChange = statsViewModel::setMatureMode,
					onCategoryToggle = statsViewModel::toggleCategory,
					onCategoriesClear = statsViewModel::clearCategories,
					onProfileUpdate = statsViewModel::updateReaderProfile,
					onDisplayNameUpdate = statsViewModel::updateReaderDisplayName,
					onBannerUpdate = statsViewModel::updateReaderBanner,
					onAvatarUpdate = statsViewModel::updateReaderAvatar,
					onCosmeticsUpdate = statsViewModel::updateReaderCosmetics,
					onShareYearInReview = ::shareYearInReview,
					onMangaClick = { router.openDetails(it) },
					summarySnapshot = summarySnapshot,
					summaryTimeframe = summaryTimeframe,
					onSummaryTimeframeChange = homeSummaryViewModel::setTimeframe,
					onUpdateAnnualGoal = homeSummaryViewModel::setAnnualGoal,
					showcaseState = showcaseState,
					onToggleShowcasePinWork = homeSummaryViewModel::toggleShowcasePinnedWork,
					onToggleShowcasePinAuthor = homeSummaryViewModel::toggleShowcasePinnedAuthor,
					onSetShowcasePodiumSlot = homeSummaryViewModel::setShowcasePodiumSlot,
					onResetShowcasePodium = homeSummaryViewModel::resetShowcasePodium,
					predictionsUseCase = homeSummaryViewModel.predictionsUseCase,
					historyState = historyState,
					onHistorySectionChange = { section ->
						selectedHistoryIds.value = emptySet()
						historyViewModel.selectSection(section)
						if (activeMode == HomeHubMode.HISTORY) {
							updateActiveSearchHint()
						}
					},
					onHistoryToggleFilter = historyViewModel::toggleFilterOption,
					onHistoryCycleStatus = { historyViewModel.toggleFilterOption(ListFilterOption.State(null)) },
					onHistoryToggleDoujins = historyViewModel::toggleDoujinsOnly,
					onHistoryClearFilters = historyViewModel::clearAllNativeFilters,
					onHistorySortChange = historyViewModel::setSortOrder,
					onHistoryListModeChange = historyViewModel::setListMode,
					onHistoryClearAll = historyViewModel::clearHistory,
					onHistoryRemoveNotFavorite = historyViewModel::removeNotFavorite,
					onHistoryRemoveEntry = { mangaId -> historyViewModel.removeFromHistory(setOf(mangaId)) },
					onHistoryToggleFavorite = { manga -> router.showFavoriteDialog(manga) },
					onHistoryResumeClick = { manga -> router.openReader(manga) },
					onHistoryLoadMore = historyViewModel::requestMoreNativeItems,
					selectedHistoryIds = selectedHistoryIds.value,
					canSaveOrFixSelectedHistory = run {
						val ids = selectedHistoryIds.value
						val selected = historyState.entries.filter { it.manga.id in ids }.map { it.manga }
						selected.isNotEmpty() && selected.none { it.isLocal }
					},
					onHistoryToggleSelection = { mangaId ->
						val current = selectedHistoryIds.value
						selectedHistoryIds.value = if (mangaId in current) current - mangaId else current + mangaId
					},
					onHistoryStartSelection = { mangaId ->
						selectedHistoryIds.value = selectedHistoryIds.value + mangaId
					},
					onHistoryClearSelection = {
						selectedHistoryIds.value = emptySet()
					},
					onHistoryShareSelected = {
						val ids = selectedHistoryIds.value
						val items = historyState.entries.filter { it.manga.id in ids }.map { it.manga }.toSet()
						if (items.isNotEmpty()) {
							ShareHelper(requireContext()).shareMangaLinks(items)
						}
						selectedHistoryIds.value = emptySet()
					},
					onHistoryRemoveSelected = {
						val ids = selectedHistoryIds.value
						if (ids.isNotEmpty()) {
							historyViewModel.removeFromHistory(ids)
						}
						selectedHistoryIds.value = emptySet()
					},
					onHistorySaveSelected = {
						val ids = selectedHistoryIds.value
						val items = historyState.entries.filter { it.manga.id in ids }.map { it.manga }.toSet()
						if (items.isNotEmpty()) {
							router.showDownloadDialog(items, view)
						}
						selectedHistoryIds.value = emptySet()
					},
					onHistoryAddToFavoritesSelected = {
						val ids = selectedHistoryIds.value
						val items = historyState.entries.filter { it.manga.id in ids }.map { it.manga }.toSet()
						if (items.isNotEmpty()) {
							router.showFavoriteDialog(items)
						}
						selectedHistoryIds.value = emptySet()
					},
					onHistoryFixSelected = {
						val idsSnapshot = selectedHistoryIds.value
						if (idsSnapshot.isNotEmpty()) {
							val ctx = context ?: return@HomeHubScreen
							buildAlertDialog(ctx, isCentered = true) {
								setTitle(R.string.fix)
								setIcon(R.drawable.ic_auto_fix)
								setMessage(R.string.migration_fix_entry_prompt)
								setNegativeButton(android.R.string.cancel, null)
								setPositiveButton(R.string.fix) { _, _ ->
									AutoFixService.start(ctx, idsSnapshot)
									selectedHistoryIds.value = emptySet()
								}
							}.show()
						}
					},
					onHistoryMarkCompletedSelected = {
						val ids = selectedHistoryIds.value
						val itemsSnapshot = historyState.entries.filter { it.manga.id in ids }.map { it.manga }.toSet()
						if (itemsSnapshot.isNotEmpty()) {
							val ctx = context ?: return@HomeHubScreen
							buildAlertDialog(ctx, isCentered = true) {
								setTitle(R.string.mark_as_completed)
								setIcon(R.drawable.ic_eye_check)
								setMessage(R.string.mark_as_completed_prompt)
								setNegativeButton(android.R.string.cancel, null)
								setPositiveButton(android.R.string.ok) { _, _ ->
									historyViewModel.markAsRead(itemsSnapshot)
									selectedHistoryIds.value = emptySet()
								}
							}.show()
						}
					},
					historySortDialogRequest = historySortDialogRequest.intValue,
					historyClearDialogRequest = historyClearDialogRequest.intValue,
					historyDisplayDialogRequest = historyDisplayDialogRequest.intValue,
					onModeChange = ::onHomeModeChanged,
				)
			}
		} }
	}

	private fun onHomeModeChanged(mode: HomeHubMode) {
		if (activeMode == mode) return
		activeMode = mode
		if (mode == HomeHubMode.SUMMARY) {
			selectedHistoryIds.value = emptySet()
			exitInlineHistorySearch(clearQuery = false)
		}
		if (!isHidden && view != null) {
			installSearchHandlerForMode()
		}
	}

	private fun shareYearInReview(review: YearInReview) {
		viewLifecycleOwner.lifecycleScope.launch {
			val context = requireContext()
			val uri = withContext(Dispatchers.Default) {
				YearInReviewShareCard.renderToShareUri(context, review)
			}
			ShareHelper(context).shareImage(uri)
		}
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		searchBackCallback = object : OnBackPressedCallback(false) {
			override fun handleOnBackPressed() = exitInlineHistorySearch(clearQuery = true)
		}.also { requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, it) }

		requireActivity().addMenuProvider(
			object : MenuProvider {
				override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
					if (isHidden || activeMode != HomeHubMode.HISTORY) return
					menu.add(Menu.NONE, MENU_ID_HISTORY_INCOGNITO, 10, R.string.incognito_mode).apply {
						setIcon(R.drawable.ic_incognito)
						isCheckable = true
						isChecked = historyViewModel.isIncognitoEnabled.value
						setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
					}
					menu.add(Menu.NONE, MENU_ID_HISTORY_CLEAR, 20, R.string.clear_history).apply {
						setIcon(R.drawable.ic_delete_all)
						setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
					}
					menu.add(Menu.NONE, MENU_ID_HISTORY_SORT, 30, R.string.sort_order).apply {
						setIcon(R.drawable.ic_sort)
						setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
					}
					menu.add(Menu.NONE, MENU_ID_HISTORY_DISPLAY, 40, R.string.home_hub_display_options).apply {
						setIcon(R.drawable.ic_list)
						setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
					}
				}

				override fun onPrepareMenu(menu: Menu) {
					if (!isHidden && activeMode == HomeHubMode.HISTORY) {
						// Hide MainMenuProvider's duplicate item so only our 4 items appear.
						menu.findItem(R.id.action_incognito)?.isVisible = false
						menu.findItem(MENU_ID_HISTORY_INCOGNITO)?.isChecked =
							historyViewModel.isIncognitoEnabled.value
					}
				}

				override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
					if (isHidden || activeMode != HomeHubMode.HISTORY) return false
					return when (menuItem.itemId) {
						MENU_ID_HISTORY_INCOGNITO -> {
							historyViewModel.toggleIncognitoMode()
							true
						}
						MENU_ID_HISTORY_CLEAR -> {
							historyClearDialogRequest.intValue++
							true
						}
						MENU_ID_HISTORY_SORT -> {
							historySortDialogRequest.intValue++
							true
						}
						MENU_ID_HISTORY_DISPLAY -> {
							historyDisplayDialogRequest.intValue++
							true
						}
						else -> false
					}
				}
			},
			viewLifecycleOwner,
			Lifecycle.State.RESUMED,
		)

		viewLifecycleOwner.lifecycleScope.launch {
			viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
				viewModel.state.collect { state ->
					if (!isHidden && activeMode == HomeHubMode.SUMMARY) {
						(activity as? MainActivity)?.updateSharedSearchBarHint(
							this@DiscoveryHubFragment,
							searchHint(state.request.service),
						)
					}
				}
			}
		}
		historyViewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(view))
		if (!isHidden) installSearchHandlerForMode()
	}

	override fun onResume() {
		super.onResume()
		viewModel.refreshAccount()
		if (!isHidden) {
			viewModel.revalidateHome()
			homeSummaryViewModel.refreshShowcase()
			installSearchHandlerForMode()
		}
	}

	override fun onHiddenChanged(hidden: Boolean) {
		super.onHiddenChanged(hidden)
		if (hidden) {
			selectedHistoryIds.value = emptySet()
			exitInlineHistorySearch(clearQuery = false)
			releaseDiscoverySearchHandler()
		} else if (view != null) {
			viewModel.refreshAccount()
			viewModel.revalidateHome()
			homeSummaryViewModel.refreshShowcase()
			installSearchHandlerForMode()
		}
	}

	override fun onDestroyView() {
		exitInlineHistorySearch(clearQuery = false)
		releaseDiscoverySearchHandler()
		inlineSearchEdit?.let { (it.parent as? ViewGroup)?.removeView(it) }
		inlineSearchEdit = null
		searchBackCallback = null
		super.onDestroyView()
	}

	private fun startAccountAuth(service: ScrobblerService) {
		scrobblerAuthHelper.startAuth(requireContext(), service).onFailure {
			Snackbar.make(requireView(), it.getDisplayMessage(resources), Snackbar.LENGTH_LONG).show()
		}
	}

	private fun installSearchHandlerForMode() {
		val host = activity as? MainActivity ?: return
		if (activeMode == HomeHubMode.HISTORY) {
			host.installSharedSearchBarOwner(
				owner = this,
				hint = historySearchHint(),
				onClick = ::openInlineHistorySearch,
			)
		} else {
			val request = viewModel.state.value.request
			host.installSharedSearchBarOwner(
				owner = this,
				hint = searchHint(request.service),
				onClick = ::openTrackerSearch,
			)
		}
	}

	private fun updateActiveSearchHint() {
		val hint = if (activeMode == HomeHubMode.HISTORY) {
			historySearchHint()
		} else {
			searchHint(viewModel.state.value.request.service)
		}
		inlineSearchEdit?.hint = hint
		(activity as? MainActivity)?.updateSharedSearchBarHint(this, hint)
	}

	private fun openInlineHistorySearch() {
		if (inlineSearchActive || isHidden || activeMode != HomeHubMode.HISTORY) return
		val host = activity as? MainActivity ?: return
		val bar = host.findViewById<SearchBar>(R.id.search_bar) ?: return
		val edit = inlineSearchEdit ?: createInlineSearchEdit(bar) ?: return
		inlineSearchActive = true
		bar.isGone = true
		edit.hint = historySearchHint()
		edit.isVisible = true
		searchBackCallback?.isEnabled = true
		host.findViewById<MaterialButton>(R.id.button_settings)?.apply {
			setIconResource(R.drawable.ic_arrow_back)
			contentDescription = getString(R.string.close)
			setOnClickListener { exitInlineHistorySearch(clearQuery = true) }
		}
		edit.requestFocus()
		edit.setSelection(edit.text?.length ?: 0)
		edit.post {
			(context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
				?.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
		}
	}

	private fun exitInlineHistorySearch(clearQuery: Boolean) {
		val wasActive = inlineSearchActive
		inlineSearchActive = false
		searchBackCallback?.isEnabled = false
		if (clearQuery) {
			historyViewModel.setSearchQuery("")
		}
		val host = activity as? MainActivity ?: return
		val bar = host.findViewById<SearchBar>(R.id.search_bar) ?: return
		inlineSearchEdit?.apply {
			if (clearQuery) setText("")
			clearFocus()
			isGone = true
		}
		val ownsSearchBar = host.ownsSharedSearchBar(this)
		if (ownsSearchBar) bar.isVisible = true
		if (wasActive && ownsSearchBar) host.restoreMainUtilityButton()
		inlineSearchEdit?.let {
			(host.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
				?.hideSoftInputFromWindow(it.windowToken, 0)
		}
	}

	private fun createInlineSearchEdit(bar: SearchBar): AppCompatEditText? {
		val parent = bar.parent as? LinearLayout ?: return null
		val density = resources.displayMetrics.density
		val edit = AppCompatEditText(requireContext()).apply {
			layoutParams = LinearLayout.LayoutParams(bar.layoutParams as LinearLayout.LayoutParams)
			background = bar.background?.constantState?.newDrawable(resources)?.mutate()
			hint = historySearchHint()
			setTextColor(bar.textView.currentTextColor)
			setHintTextColor(bar.textView.currentHintTextColor)
			textSize = bar.textView.textSize / resources.displayMetrics.scaledDensity
			gravity = Gravity.CENTER_VERTICAL
			isSingleLine = true
			maxLines = 1
			minimumHeight = (56f * density).toInt()
			setPadding((20f * density).toInt(), 0, (20f * density).toInt(), 0)
			setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0)
			compoundDrawablePadding = resources.getDimensionPixelOffset(R.dimen.margin_small)
			isGone = true
			setText(historyViewModel.searchQuery.value)
			doAfterTextChanged { historyViewModel.setSearchQuery(it?.toString().orEmpty()) }
		}
		parent.addView(edit, parent.indexOfChild(bar) + 1)
		inlineSearchEdit = edit
		return edit
	}

	private fun releaseDiscoverySearchHandler() {
		(activity as? MainActivity)?.releaseSharedSearchBarOwner(this)
	}

	private fun historySearchHint(): String =
		if (historyViewModel.selectedSection.value == MangaNovelSection.NOVEL) {
			getString(R.string.home_hub_search_novel_history)
		} else {
			getString(R.string.home_hub_search_manga_history)
		}

	private fun searchHint(service: ScrobblerService): String =
		getString(R.string.hub_search_hint_provider, catalogProviderName(service))

	private fun providerHome(service: ScrobblerService): String = when (service) {
		ScrobblerService.ANILIST -> "https://anilist.co"
		ScrobblerService.MAL -> "https://myanimelist.net"
		ScrobblerService.KITSU -> "https://kitsu.app"
		ScrobblerService.MANGABAKA -> "https://mangabaka.org"
		else -> error("Unsupported Tracker Home provider $service")
	}

	private fun openTrackerSearch() {
		val request = viewModel.state.value.request
		startActivity(TrackerCatalogActivity.searchIntent(requireContext(), request.service, request.filter))
	}

	private companion object {
		const val MENU_ID_HISTORY_INCOGNITO = 0x6A420101
		const val MENU_ID_HISTORY_CLEAR = 0x6A420102
		const val MENU_ID_HISTORY_SORT = 0x6A420103
		const val MENU_ID_HISTORY_DISPLAY = 0x6A420104
	}
}
