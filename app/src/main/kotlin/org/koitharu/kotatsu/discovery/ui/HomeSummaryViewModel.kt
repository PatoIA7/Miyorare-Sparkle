package org.koitharu.kotatsu.discovery.ui

import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.details.domain.FavouriteReleasePredictionsUseCase
import org.koitharu.kotatsu.discovery.data.HomeShowcaseRepository
import org.koitharu.kotatsu.discovery.data.HomeShowcaseStore
import org.koitharu.kotatsu.discovery.data.HomeSummaryRepository
import org.koitharu.kotatsu.discovery.domain.HomeShowcaseState
import org.koitharu.kotatsu.discovery.domain.ShowcaseFormat
import org.koitharu.kotatsu.favourites.data.FavouriteSpace
import org.koitharu.kotatsu.favourites.domain.FavouritesRepository
import org.koitharu.kotatsu.readerjourney.domain.ReaderProfileStore
import org.koitharu.kotatsu.stats.data.StatsRepository
import javax.inject.Inject

@HiltViewModel
class HomeSummaryViewModel @Inject constructor(
	private val repository: HomeSummaryRepository,
	private val showcaseRepository: HomeShowcaseRepository,
	private val showcaseStore: HomeShowcaseStore,
	private val statsRepository: StatsRepository,
	private val settings: AppSettings,
	private val profileStore: ReaderProfileStore,
	favouritesRepository: FavouritesRepository,
	val predictionsUseCase: FavouriteReleasePredictionsUseCase,
) : BaseViewModel() {

	val timeframe = MutableStateFlow(HomeSummaryTimeframe.THIS_MONTH)
	private val _snapshot = MutableStateFlow(HomeSummarySnapshot())
	val snapshot = _snapshot.asStateFlow()

	private val _showcaseState = MutableStateFlow(HomeShowcaseState())
	val showcaseState = _showcaseState.asStateFlow()

	private val showcaseManualRefresh = MutableStateFlow(0)

	private val invalidations = merge(
		favouritesRepository.observeFavouritesChanges(FavouriteSpace.NORMAL).map { Unit },
		statsRepository.observeReaderJourneyChanges(),
		statsRepository.statsClearVersion.map { Unit },
		settings.observe(AppSettings.KEY_STATS_MATURE_MODE).map { Unit },
	).onStart { emit(Unit) }

	init {
		launchJob(Dispatchers.Default) {
			combine(timeframe, invalidations) { tf, _ -> tf }
				.collectLatest { tf ->
					_snapshot.value = repository.loadSnapshot(tf)
				}
		}
		launchJob(Dispatchers.Default) {
			combine(showcaseStore.overrides, invalidations, showcaseManualRefresh) { overrides, _, _ ->
				overrides
			}.collectLatest { overrides ->
				_showcaseState.value = showcaseRepository.loadShowcase(overrides)
			}
		}
	}

	fun setTimeframe(value: HomeSummaryTimeframe) {
		if (timeframe.value != value) {
			timeframe.value = value
		}
	}

	fun setAnnualGoal(goal: Int) {
		profileStore.updateAnnualGoal(goal)
	}

	fun toggleShowcasePinnedWork(mangaId: Long, format: ShowcaseFormat) {
		showcaseStore.togglePinnedWork(mangaId, format)
	}

	fun toggleShowcasePinnedAuthor(authorName: String) {
		showcaseStore.togglePinnedAuthor(authorName)
	}

	fun setShowcasePodiumSlot(rank: Int, mangaId: Long?, customTag: String?) {
		showcaseStore.setPodiumSlot(rank, mangaId, customTag)
	}

	fun resetShowcasePodium() {
		showcaseStore.resetPodium()
	}

	fun refreshShowcase() {
		showcaseManualRefresh.value += 1
	}
}
