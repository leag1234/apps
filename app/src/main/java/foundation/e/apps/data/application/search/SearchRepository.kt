/*
 * Copyright (C) 2025 e Foundation
 * Copyright MURENA SAS 2023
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

import foundation.e.apps.data.ResultSupreme
import foundation.e.apps.data.application.data.Application

typealias SearchResult = ResultSupreme<Pair<List<Application>, Boolean>>

interface SearchRepository {

    /**
     * Fetches search results from CleanAPK.
     *
     * @return ResultSupreme containing a Pair<List<Application>, Boolean>,
     * where List<Application> contains search results and [Boolean] indicates more data to load or not.
     */
    suspend fun getOpenSourceSearchResults(query: String): SearchResult

    suspend fun getPlayStoreSearchResults(query: String): SearchResult

    suspend fun getSearchSuggestions(query: String): List<SearchSuggestion>
}
