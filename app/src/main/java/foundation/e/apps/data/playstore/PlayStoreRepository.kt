/*
 * Copyright (C) 2024-2025 e Foundation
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

package foundation.e.apps.data.playstore

import android.content.Context
import com.aurora.gplayapi.data.models.Category
import com.aurora.gplayapi.data.models.ContentRating
import com.aurora.gplayapi.data.models.PlayFile
import com.aurora.gplayapi.data.models.StreamCluster
import com.aurora.gplayapi.helpers.AppDetailsHelper
import com.aurora.gplayapi.helpers.ContentRatingHelper
import com.aurora.gplayapi.helpers.PurchaseHelper
import com.aurora.gplayapi.helpers.contracts.TopChartsContract.Chart
import com.aurora.gplayapi.helpers.contracts.TopChartsContract.Type
import com.aurora.gplayapi.helpers.web.WebAppDetailsHelper
import com.aurora.gplayapi.helpers.web.WebCategoryHelper
import com.aurora.gplayapi.helpers.web.WebCategoryStreamHelper
import com.aurora.gplayapi.helpers.web.WebTopChartsHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import foundation.e.apps.R
import foundation.e.apps.data.StoreRepository
import foundation.e.apps.data.application.ApplicationDataManager
import foundation.e.apps.data.application.data.Application
import foundation.e.apps.data.application.data.Home
import foundation.e.apps.data.application.search.SearchSuggestion
import foundation.e.apps.data.application.utils.CategoryType
import foundation.e.apps.data.application.utils.toApplication
import foundation.e.apps.data.enums.Source
import foundation.e.apps.data.handleNetworkResult
import foundation.e.apps.data.login.AuthenticatorRepository
import foundation.e.apps.data.login.PlayStoreAuthenticator
import foundation.e.apps.data.playstore.utils.GPlayHttpClient
import foundation.e.apps.data.playstore.utils.GplayHttpRequestException
import foundation.e.apps.utils.SystemInfoProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import com.aurora.gplayapi.data.models.App as GplayApp

@Suppress("TooManyFunctions")
class PlayStoreRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gPlayHttpClient: GPlayHttpClient,
    private val authenticatorRepository: AuthenticatorRepository,
    private val applicationDataManager: ApplicationDataManager,
    private val playStoreSearchHelper: PlayStoreSearchHelper
) : StoreRepository {

    override suspend fun getHomeScreenData(list: MutableList<Home>): List<Home> {
        val homeScreenData = mutableMapOf<String, List<Application>>()
        val homeElements = createTopChartElements()

        homeElements.forEach {
            if (it.value.isEmpty()) return@forEach

            val chart = it.value.keys.iterator().next()
            val type = it.value.values.iterator().next()
            val result = getTopApps(type, chart)
            homeScreenData[it.key] = result
        }

        homeScreenData.map {
            val fusedApps = it.value.map { app ->
                app.apply {
                    applicationDataManager.updateStatus(this)
                    applicationDataManager.updateFilterLevel(this)
                    source = Source.PLAY_STORE
                }
            }
            list.add(Home(it.key, fusedApps))
        }

        return list
    }

    private fun createTopChartElements() = mutableMapOf(
        context.getString(R.string.topselling_free_apps) to mapOf(Chart.TOP_SELLING_FREE to Type.APPLICATION),
        context.getString(R.string.topselling_free_games) to mapOf(Chart.TOP_SELLING_FREE to Type.GAME),
        context.getString(R.string.topgrossing_apps) to mapOf(Chart.TOP_GROSSING to Type.APPLICATION),
        context.getString(R.string.topgrossing_games) to mapOf(Chart.TOP_GROSSING to Type.GAME),
        context.getString(R.string.movers_shakers_apps) to mapOf(Chart.MOVERS_SHAKERS to Type.APPLICATION),
        context.getString(R.string.movers_shakers_games) to mapOf(Chart.MOVERS_SHAKERS to Type.GAME),
    )

    override suspend fun getSearchResults(pattern: String): List<Application> {
        val searchResult = try {
            playStoreSearchHelper.getSearchResults(pattern)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GplayHttpRequestException) {
            Timber.w("Couldn't fetch search results.", e)
            emptyList()
        }

        return searchResult.map { it.toApplication(context) }
    }

    override suspend fun getSearchSuggestions(pattern: String): List<SearchSuggestion> {
        return try {
            playStoreSearchHelper.getSearchSuggestions(pattern)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GplayHttpRequestException) {
            Timber.w("Couldn't fetch search suggestions.", e)
            emptyList()
        }
    }

    fun getAppsByCategory(category: String, pageUrl: String?): StreamCluster {
        val subCategoryHelper = WebCategoryStreamHelper().using(gPlayHttpClient)

        if (!pageUrl.isNullOrEmpty()) {
            return subCategoryHelper.nextStreamCluster(pageUrl)
        }

        val bundle = subCategoryHelper.fetch(upperCaseCategory(category))
        return bundle.streamClusters.entries.first().value
    }

    private fun upperCaseCategory(path: String): String {
        val lastPart = path.substringAfterLast("/").uppercase()
        val basePath = path.substringBeforeLast("/")
        return "$basePath/$lastPart"
     }

    suspend fun getCategories(type: CategoryType?): List<Category> {
        val categoryList = mutableListOf<Category>()
        if (type == null) {
            return categoryList
        }

        withContext(Dispatchers.IO) {
            val categoryHelper = WebCategoryHelper().using(gPlayHttpClient)
            categoryList.addAll(categoryHelper.getAllCategories(getCategoryType(type)))
        }
        return categoryList
    }

    override suspend fun getAppDetails(packageName: String): Application =
        withContext(Dispatchers.IO) {
            var appDetails: GplayApp
            appDetails = getAppDetailsHelper().getAppByPackageName(packageName)

            if (!isEmulator() && appDetails.versionCode == 0L
                && authenticatorRepository.getGPlayAuthOrThrow().isAnonymous) {
                // Google Play returns limited result ( i.e. version code being 0) with a stale token,
                // so we need to refresh authentication to get a new token.
                Timber.i("Version code is 0 for ${appDetails.packageName}.")

                refreshPlayStoreAuthentication()

                appDetails = getAppDetailsHelper().getAppByPackageName(packageName)

                if (appDetails.versionCode == 0L) {
                    Timber.w("After refreshing auth, version code is still 0. Giving up installation.")
                    throw IllegalStateException("App version code cannot be 0")
                }
            }

            appDetails.toApplication(context)
        }

    private fun getAppDetailsHelper(): AppDetailsHelper {
        val authData = authenticatorRepository.getGPlayAuthOrThrow()
        val appDetailsHelper = AppDetailsHelper(authData).using(gPlayHttpClient)

        return appDetailsHelper
    }

    private suspend fun refreshPlayStoreAuthentication() {
        Timber.i("Refreshing authentication.")
        authenticatorRepository.fetchAuthObjects(listOf(PlayStoreAuthenticator::class.java.simpleName))
    }

    suspend fun getAppDetailsWeb(packageName: String): Application? {
        val webAppDetailsHelper = WebAppDetailsHelper().using(gPlayHttpClient)

        return withContext(Dispatchers.IO) {
            val result =
                handleNetworkResult { webAppDetailsHelper.getAppByPackageName(packageName) }
            val app = result.data ?: return@withContext null

            app.toApplication(context)
        }
    }

    private fun isEmulator(): Boolean {
        return SystemInfoProvider.getSystemProperty("ro.boot.qemu").equals("1")
    }

    private fun getCategoryType(type: CategoryType): Category.Type {
        return if (type == CategoryType.APPLICATION) Category.Type.APPLICATION
        else Category.Type.GAME
    }

    private suspend fun getTopApps(
        type: Type,
        chart: Chart
    ): List<Application> {
        val topApps = mutableListOf<GplayApp>()
        withContext(Dispatchers.IO) {
            val topChartsHelper = WebTopChartsHelper().using(gPlayHttpClient)
            try {
                topApps.addAll(topChartsHelper.getCluster(type.value, chart.value).clusterAppList)
            } catch (exception: Exception) {
                Timber.w("Could not get top apps: $exception")
                topApps.addAll(emptyList())
            }
        }

        return topApps.map {
            it.toApplication(context)
        }
    }

    suspend fun getDownloadInfo(
        idOrPackageName: String,
        versionCode: Long,
        offerType: Int
    ): List<PlayFile> = withContext(Dispatchers.IO) {
        var version = versionCode
        var offer = offerType

        if (version == 0L) {
            val appDetailsHelper = getAppDetails(idOrPackageName)
            version = appDetailsHelper.latest_version_code
            offer = appDetailsHelper.offer_type
        }

        if (version == 0L) {
            throw IllegalStateException("Could not get download details for $idOrPackageName")
        }

        // Don't store auth data in a variable. Always get GPlay auth from repository,
        // because auth might get refreshed while fetching app details.
        val purchaseHelper = PurchaseHelper(authenticatorRepository.getGPlayAuthOrThrow())
            .using(gPlayHttpClient)

        buildList { addAll(purchaseHelper.purchase(idOrPackageName, version, offer)) }
    }

    suspend fun getOnDemandModule(
        packageName: String,
        moduleName: String,
        versionCode: Long,
        offerType: Int
    ): List<PlayFile> {
        val downloadData = mutableListOf<PlayFile>()
        val authData = authenticatorRepository.getGPlayAuthOrThrow()

        withContext(Dispatchers.IO) {
            val purchaseHelper = PurchaseHelper(authData).using(gPlayHttpClient)
            downloadData.addAll(
                purchaseHelper.purchase(packageName, versionCode, offerType, moduleName)
            )
        }
        return downloadData
    }

    suspend fun getContentRatingWithId(
        appPackage: String,
        contentRating: ContentRating
    ): ContentRating {
        val authData = authenticatorRepository.getGPlayAuthOrThrow()
        val contentRatingHelper = ContentRatingHelper(authData)

        return withContext(Dispatchers.IO) {
            contentRatingHelper.updateContentRatingWithId(
                appPackage,
                contentRating
            )
        }
    }

    suspend fun getEnglishContentRating(packageName: String): ContentRating {
        val authData = authenticatorRepository.getGPlayAuthOrThrow()
        val contentRatingHelper = ContentRatingHelper(authData)

        return withContext(Dispatchers.IO) {
            contentRatingHelper.getEnglishContentRating(packageName)
        }
    }
}
