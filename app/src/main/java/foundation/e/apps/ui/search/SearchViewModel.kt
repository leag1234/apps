/*
 * Copyright (C) 2021-2025 e Foundation
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 */

package foundation.e.apps.ui.search

import androidx.annotation.GuardedBy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import foundation.e.apps.data.ResultSupreme
import foundation.e.apps.data.application.ApplicationRepository
import foundation.e.apps.data.application.data.Application
import foundation.e.apps.data.application.search.SearchRepository
import foundation.e.apps.data.application.search.SearchResult
import foundation.e.apps.data.application.search.SearchSuggestion
import foundation.e.apps.data.enums.Source
import foundation.e.apps.data.exodus.repositories.IAppPrivacyInfoRepository
import foundation.e.apps.data.exodus.repositories.PrivacyScoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val applicationRepository: ApplicationRepository,
    private val searchRepository: SearchRepository,
    private val privacyScoreRepository: PrivacyScoreRepository,
    private val appPrivacyInfoRepository: IAppPrivacyInfoRepository
) : ViewModel() {

    companion object {
        private const val SEARCH_DEBOUNCE_DELAY_MILLIS = 500L
    }

    private val _searchUiState: MutableStateFlow<SearchResultsUiState> =
        MutableStateFlow(SearchResultsUiState.Loading)
    val searchUiState: StateFlow<SearchResultsUiState> = _searchUiState.asStateFlow()

    private var isLoading: Boolean = false

    @GuardedBy("mutex")
    private val accumulatedList = mutableListOf<Application>()
    private val mutex = Mutex()

    private var flagNoTrackers: Boolean = false
    private var flagOpenSource: Boolean = false
    private var flagPWA: Boolean = false

    val query = MutableStateFlow("")

    fun onQueryChanged(value: String) {
        query.value = value
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val searchSuggestions: StateFlow<List<SearchSuggestion>> = query
        .debounce(SEARCH_DEBOUNCE_DELAY_MILLIS)
        .mapLatest {
            if (it.isBlank()) emptyList()
            else searchRepository.getSearchSuggestions(it)
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    fun setFilterFlags(
        flagNoTrackers: Boolean = false,
        flagOpenSource: Boolean = false,
        flagPWA: Boolean = false,
    ) {
        this.flagNoTrackers = flagNoTrackers
        this.flagOpenSource = flagOpenSource
        this.flagPWA = flagPWA

        viewModelScope.launch(Dispatchers.IO) {
            emitFilteredResults(null)
        }
    }

    fun loadData(query: String) {
        _searchUiState.value = SearchResultsUiState.Loading

        viewModelScope.launch {
            mutex.withLock {
                accumulatedList.clear()
            }

            fetchCleanApkData(query)
            fetchPlayStoreData(query)
        }
    }

    private fun fetchCleanApkData(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val searchResults = searchRepository.getOpenSourceSearchResults(query)
            emitFilteredResults(searchResults)
        }
    }

    fun loadMore(query: String) {
        viewModelScope.launch(Dispatchers.Main) {
            if (isLoading) {
                Timber.d("Search result is loading....")
                return@launch
            }
            fetchPlayStoreData(query)
        }
    }

    fun sortApps(apps: List<Application>): List<Application> {
        return apps.filter { it.name.isNotBlank() }.sortedBy { it.source }.distinctBy { it.package_name }
    }

    private fun fetchPlayStoreData(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            isLoading = true

            val playStoreSearchResults = searchRepository.getPlayStoreSearchResults(query)

            val currentAppList = updateCurrentAppList(playStoreSearchResults)

            val finalResult = ResultSupreme.Success(
                Pair(currentAppList.toList(), false)
            )

            emitFilteredResults(finalResult)

            isLoading = false
        }
    }

    private suspend fun updateCurrentAppList(searchResult: SearchResult): List<Application> {
        val currentAppList = mutex.withLock {
            accumulatedList
        }

        currentAppList.removeIf { item -> item.isPlaceHolder }
        currentAppList.addAll(searchResult.data?.first ?: emptyList())
        return currentAppList.distinctBy { it.package_name }
    }

    /**
     * @return returns true if there is changes in data, otherwise false
     */
    fun isAnyAppUpdated(
        newApplications: List<Application>,
        oldApplications: List<Application>
    ) = applicationRepository.isAnyFusedAppUpdated(newApplications, oldApplications)

    private fun hasTrackers(app: Application): Boolean {
        return when {
            app.privacyScore == 0 -> true               // Manually blocked apps (Facebook etc.)
            else -> false
        }
    }

    private suspend fun fetchTrackersForApp(app: Application) {
        if (app.isPlaceHolder) return
        appPrivacyInfoRepository.getAppPrivacyInfo(app, app.package_name).let {
            val calculatedScore = privacyScoreRepository.calculatePrivacyScore(app)
            app.privacyScore = calculatedScore
        }
    }

    private suspend fun getFilteredList(): List<Application> = withContext(Dispatchers.IO) {
        if (flagNoTrackers) {
            mutex.withLock {
                val deferredCheck = accumulatedList.map {
                    async {
                        if (it.privacyScore == -1) {
                            fetchTrackersForApp(it)
                        }
                        it
                    }
                }
                deferredCheck.awaitAll()
            }
        }

        mutex.withLock {
            accumulatedList.filter {
                if (!flagNoTrackers && !flagOpenSource && !flagPWA) return@filter true
                if (flagNoTrackers && !hasTrackers(it)) return@filter true
                if (flagOpenSource && !it.is_pwa && it.source == Source.OPEN_SOURCE) return@filter true
                if (flagPWA && it.is_pwa) return@filter true
                false
            }
        }
    }

    /**
     * Pass [result] as null to re-emit already loaded search results with new filters.
     */
    private suspend fun emitFilteredResults(result: SearchResult? = null) {
        if (result != null && !result.isSuccess()) {
            _searchUiState.value = SearchResultsUiState.Error(result.message, result.exception)
            return
        }

        if (result != null) {
            result.data?.first?.let { newItems ->
                mutex.withLock { accumulatedList.addAll(newItems) }
            }
        }

        val filteredList = getFilteredList()

        _searchUiState.value = if (filteredList.isEmpty()) {
            SearchResultsUiState.Empty
        } else {
            SearchResultsUiState.Success(filteredList.toList())
        }
    }
}
