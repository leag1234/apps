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
 */

package foundation.e.apps.ui.search

import foundation.e.apps.data.application.data.Application

/**
 * Represents UI state of search results.
 * - Loading: when fetching or applying filters
 * - Success: non-empty results
 * - Empty: no results
 * - Error: failure with optional message/throwable
 */
sealed interface SearchResultsUiState {
    data object Initial : SearchResultsUiState
    data object Loading : SearchResultsUiState
    data class Success(val apps: List<Application>) : SearchResultsUiState
    data object Empty : SearchResultsUiState
    data class Error(val message: String? = null, val throwable: Throwable? = null) :
        SearchResultsUiState
}
