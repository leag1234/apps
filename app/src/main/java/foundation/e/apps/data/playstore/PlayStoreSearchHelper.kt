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

package foundation.e.apps.data.playstore

import com.aurora.gplayapi.helpers.web.WebSearchHelper
import foundation.e.apps.data.application.search.SearchSuggestion
import foundation.e.apps.data.enums.Source
import foundation.e.apps.data.playstore.utils.GPlayHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class PlayStoreSearchHelper @Inject constructor(
    private val gPlayHttpClient: GPlayHttpClient,
) {
    private val source = Source.PLAY_STORE

    suspend fun getSearchResults(keyword: String) = withContext(Dispatchers.IO) {
        WebSearchHelper()
            .using(gPlayHttpClient)
            .searchResults(keyword).appList
    }

    suspend fun getSearchSuggestions(keyword: String) = withContext(Dispatchers.IO) {
        WebSearchHelper()
            .using(gPlayHttpClient)
            .searchSuggestions(keyword)
            .filter { it.title.isNotBlank() }
            .map { SearchSuggestion(it.title, source) }
    }
}

