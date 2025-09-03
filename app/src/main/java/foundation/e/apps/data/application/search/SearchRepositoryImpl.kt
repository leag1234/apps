/*
 * Copyright (C) 2024-2025 e Foundation
 * Copyright (C) 2024 MURENA SAS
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

package foundation.e.apps.data.application.search

import android.content.Context
import com.aurora.gplayapi.data.models.SearchBundle
import dagger.hilt.android.qualifiers.ApplicationContext
import foundation.e.apps.data.ResultSupreme
import foundation.e.apps.data.Stores
import foundation.e.apps.data.application.ApplicationDataManager
import foundation.e.apps.data.application.data.Application
import foundation.e.apps.data.cleanapk.repositories.CleanApkRepository
import foundation.e.apps.data.enums.ResultStatus
import foundation.e.apps.data.enums.Source
import foundation.e.apps.data.handleNetworkResult
import foundation.e.apps.data.login.exceptions.GPlayIOException
import foundation.e.apps.data.playstore.PlayStoreRepository
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SearchRepositoryImpl @Inject constructor(
    private val stores: Stores,
    private val applicationDataManager: ApplicationDataManager
) : SearchRepository {

    @Inject
    @ApplicationContext
    lateinit var context: Context

    override suspend fun getOpenSourceSearchResults(query: String): SearchResult {
        val searchResultsByPackageName = if (isPackageName(query)) {
            searchAppsByPackageName(query).data?.first.orEmpty()
        } else {
            emptyList()
        }

        val searchResultsByKeyword = buildList {
            if (stores.isStoreEnabled(Source.OPEN_SOURCE)) {
                addAll(fetchOpenSourceSearchResult(query, searchResultsByPackageName))
            }
            if (stores.isStoreEnabled(Source.PWA)) {
                addAll(fetchPwaSearchResult(query, searchResultsByPackageName))
            }
        }

        return buildFinalSearchResult(searchResultsByKeyword, searchResultsByPackageName)
    }

    /**
     * Builds the final search result, combining keyword and package-specific results.
     */
    private fun buildFinalSearchResult(
        keywordSpecificResults: List<Application>,
        packageSpecificResults: List<Application>,
    ): SearchResult {
        return ResultSupreme.Success(
            Pair(
                filterWithKeywordSearch(keywordSpecificResults, packageSpecificResults),
                stores.isStoreEnabled(Source.PLAY_STORE) // Add loading indication for Play Store if enabled
            )
        )
    }

    private fun isPackageName(keyword: String): Boolean {
        val packageNameRegex = ".*\\..*".toRegex() // com.example
        return packageNameRegex.matches(keyword)
    }

    private suspend fun fetchPwaSearchResult(
        query: String,
        packageSpecificResults: List<Application>,
    ): List<Application> {
        val result = handleNetworkResult {
            stores.getStore(Source.PWA)?.getSearchResults(query).orEmpty()
        }

        return if (result.isSuccess()) {
            result.data.orEmpty().map { updatePwa(it) }
                .apply { filterWithKeywordSearch(this, packageSpecificResults) }
        } else {
            emptyList()
        }
    }

    private fun updatePwa(app: Application): Application {
        applicationDataManager.updateStatus(app)
        return app.apply {
            this.source = Source.PWA
            this.updateType()
        }
    }

    private suspend fun fetchOpenSourceSearchResult(
        query: String,
        packageSpecificResults: List<Application>,
    ): List<Application> {
        val result = handleNetworkResult {
            stores.getStore(Source.OPEN_SOURCE)?.getSearchResults(query).orEmpty().map {
                applicationDataManager.updateStatus(it)
                it.updateType()
                it
            }
        }

        return if (result.isSuccess()) {
            result.data.orEmpty().apply {
                filterWithKeywordSearch(this, packageSpecificResults)
            }
        } else {
            emptyList()
        }
    }

    private suspend fun searchAppsByPackageName(query: String): SearchResult {
        val apps = mutableListOf<Application?>()

        var playStoreApp: Application? = null
        var cleanApkApp: Application? = null

        val result = handleNetworkResult {
            if (stores.isStoreEnabled(Source.PLAY_STORE)) {
                playStoreApp = getPlayStoreApp(query)
            }

            if (stores.isStoreEnabled(Source.OPEN_SOURCE)) {
                cleanApkApp = getCleanApkApp(query)
            }
        }

        val resultStatus = result.getResultStatus()
        if (resultStatus != ResultStatus.OK) {
            return ResultSupreme.create(resultStatus, Pair(emptyList(), false))
        }

        // Choose only open source app if it exists both in F-Droid and Play Store.
        // Example: com.fsck.k9
        when {
            cleanApkApp != null -> apps.add(cleanApkApp)
            playStoreApp != null -> apps.add(playStoreApp)
        }

        if (stores.isStoreEnabled(Source.PLAY_STORE)) {
            apps.add(Application(isPlaceHolder = true))
        }

        return ResultSupreme.create(resultStatus, Pair(apps.mapNotNull { it }, true))
    }

    /**
     * Filters and combines search results to prevent duplicates while preserving package-specific matches.
     *
     * Package-specific results may contain multiple variants from different sources.
     * These are displayed at the top as-is.
     *
     * Keyword search results are deduplicated by package name and exclude any apps
     * already present in package-specific results.
     */
    private fun filterWithKeywordSearch(
        list: List<Application>,
        packageSpecificResults: List<Application>,
    ): List<Application> {
        val packageNames = packageSpecificResults.map { it.package_name }.toSet()

        val filteredResults = list.distinctBy { it.package_name }
            .filter { it.package_name !in packageNames }

        val apps = (packageSpecificResults + filteredResults).toMutableList()
        apps.removeIf { it.isPlaceHolder }

        if (stores.isStoreEnabled(Source.PLAY_STORE)) {
            apps.add(Application(isPlaceHolder = true))
        }

        return apps.toList()
    }

    private suspend fun getCleanApkApp(query: String): Application? {
        getCleanApkSearchResult(query).let {
            if (it.isSuccess() && it.data!!.package_name.isNotBlank()) {
                return it.data!!
            }
        }

        return null
    }

    private suspend fun getPlayStoreApp(query: String): Application? {
        val storeRepository = stores.getStore(Source.PLAY_STORE) as? PlayStoreRepository
        return storeRepository?.getAppDetailsWeb(query)
    }

    /*
     * Method to search cleanapk based on package name.
     * This is to be only used for showing an entry in search results list.
     * DO NOT use this to show info on ApplicationFragment as it will not have all the required
     * information to show for an app.
     *
     */
    private suspend fun getCleanApkSearchResult(packageName: String): ResultSupreme<Application> {
        var application = Application()
        val result = handleNetworkResult {
            val results =
                stores.getStore(Source.OPEN_SOURCE)?.getSearchResults(packageName).orEmpty()

            if (results.isNotEmpty() && results.size == 1) {
                application = results[0]
            }
        }

        return ResultSupreme.create(result.getResultStatus(), application)
    }

    override suspend fun getSearchSuggestions(query: String): List<SearchSuggestion> {
        var searchSuggestions = listOf<SearchSuggestion>()
        handleNetworkResult {
            searchSuggestions = stores.getStores()
                .map { it.value }
                .flatMap { storeRepository ->
                    storeRepository.getSearchSuggestions(query)
                }
        }

        return searchSuggestions
    }

    override suspend fun getPlayStoreSearchResults(query: String): SearchResult {
        val source = Source.PLAY_STORE

        val result = handleNetworkResult {
            if (!stores.isStoreEnabled(source)) {
                return@handleNetworkResult Pair(
                    listOf<Application>(),
                    setOf<SearchBundle.SubBundle>()
                )
            }

            val searchResults = stores.getStore(source)?.getSearchResults(query)
                    ?: throw IllegalStateException("Could not get store")

            val apps = replaceWithFDroid(searchResults).toMutableList()
            if (searchResults.isNotEmpty()) {
                apps.add(Application(isPlaceHolder = true))
            }

            return@handleNetworkResult Pair(apps.toList(), true)
        }

        return if (result.isSuccess()) {
            ResultSupreme.Success(result.data as Pair<List<Application>, Boolean>)
        } else ResultSupreme.Error(
            message = "",
            exception = GPlayIOException("Unable to reach Google Play API")
        )
    }

    /*
     * Replaces Play Store apps with their F-Droid counterpart if exist,
     * otherwise returns the Play Store apps as-is.
     */
    private suspend fun replaceWithFDroid(playStoreApps: List<Application>): List<Application> {
        if (playStoreApps.isEmpty()) {
            return emptyList()
        }

        val replacedApps = try {
            when (val storeRepository = stores.getStore(Source.OPEN_SOURCE)) {
                is CleanApkRepository -> {
                    val packageNames = playStoreApps.map { it.package_name }
                    val response = storeRepository.checkAvailablePackages(packageNames)

                    if (response.isSuccessful) {
                        val availableApps = response.body()?.apps ?: emptyList()
                        playStoreApps.map { playStoreApp ->
                            availableApps.find { it.package_name == playStoreApp.package_name }
                                ?.apply {
                                    isGplayReplaced = true
                                    source = Source.OPEN_SOURCE
                                } ?: playStoreApp
                        }
                    } else {
                        playStoreApps
                    }
                }

                else -> playStoreApps
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to replace Play Store apps with their F-Droid counterparts.")
            playStoreApps
        }

        return replacedApps
    }
}
