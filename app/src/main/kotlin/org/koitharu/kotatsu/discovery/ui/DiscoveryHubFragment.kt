package org.koitharu.kotatsu.discovery.ui

import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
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
import org.koitharu.kotatsu.core.model.MangaNovelSection
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.ui.util.reverseAsync
import org.koitharu.kotatsu.core.util.ShareHelper
import org.koitharu.kotatsu.core.util.ext.getDisplayMessage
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
						historyViewModel.selectSection(section)
						if (activeMode == HomeHubMode.HISTORY) {
							updateActiveSearchHint()
						}
					},
					onHistoryToggleFilter = historyViewModel::toggleFilterOption,
					onHistoryCycleStatus = { historyViewModel.toggleFilterOption(ListFilterOption.State(null)) },
					onHistoryClearFilters = historyViewModel::clearFilter,
					onHistorySortChange = historyViewModel::setSortOrder,
					onHistoryToggleIncognito = historyViewModel::toggleIncognitoMode,
					onHistoryClearAll = historyViewModel::clearHistory,
					onHistoryRemoveNotFavorite = historyViewModel::removeNotFavorite,
					onHistoryRemoveEntry = { mangaId -> historyViewModel.removeFromHistory(setOf(mangaId)) },
					onHistoryResumeClick = { manga -> router.openReader(manga) },
					onHistoryLoadMore = historyViewModel::requestMoreNativeItems,
					onModeChange = ::onHomeModeChanged,
				)
			}
		} }
	}

	private fun onHomeModeChanged(mode: HomeHubMode) {
		if (activeMode == mode) return
		activeMode = mode
		if (mode == HomeHubMode.SUMMARY) {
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
		viewLifecycleOwner.lifecycleScope.launch {
			viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
				historyViewModel.onActionDone.collect { action ->
					val snackbar = Snackbar.make(view, action.stringResId, Snackbar.LENGTH_LONG)
					val handle = action.handle
					if (handle != null) {
						snackbar.setAction(R.string.undo) {
							handle.reverseAsync()
						}
					}
					snackbar.show()
				}
			}
		}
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
			"Search novel history"
		} else {
			"Search manga history"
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
}
