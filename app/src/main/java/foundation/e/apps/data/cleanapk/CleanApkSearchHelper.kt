/*
 * Copyright (C) 2025 e Foundation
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

package foundation.e.apps.data.cleanapk

import foundation.e.apps.data.application.data.Application
import foundation.e.apps.data.cleanapk.repositories.NUMBER_OF_ITEMS
import foundation.e.apps.data.cleanapk.repositories.NUMBER_OF_PAGES
import foundation.e.apps.data.enums.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class CleanApkSearchHelper @Inject constructor(
    private val cleanApkRetrofit: CleanApkRetrofit,
) {
    suspend fun getSearchResults(
        keyword: String,
        appSource: String,
        appType: String
    ): List<Application> {
        return withContext(Dispatchers.IO) {
            val searchResult = cleanApkRetrofit.searchApps(
                keyword,
                appSource,
                appType,
                NUMBER_OF_ITEMS,
                NUMBER_OF_PAGES
            )

            searchResult.body()?.apps.orEmpty()
                .map { it.apply { source = mapSource(it) } }
        }
    }

    private fun mapSource(app: Application) = if (app.is_pwa) {
        Source.PWA
    } else {
        Source.OPEN_SOURCE
    }
}

