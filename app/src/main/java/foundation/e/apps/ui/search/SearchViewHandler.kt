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

import android.content.Context
import android.database.MatrixCursor
import android.provider.BaseColumns
import android.widget.ImageView
import androidx.appcompat.widget.SearchView
import androidx.cursoradapter.widget.CursorAdapter
import androidx.cursoradapter.widget.SimpleCursorAdapter
import foundation.e.apps.R
import foundation.e.apps.data.application.search.SearchSuggestion

class SearchViewHandler(
    private val searchView: SearchView,
    private val context: Context,
    private val listener: SearchViewListener,
) : SearchView.OnQueryTextListener, SearchView.OnSuggestionListener {

    interface SearchViewListener {
        fun onQuerySubmitted(query: String)
        fun onQueryChanged(newText: String)
        fun onSuggestionClicked(position: Int)
    }

    fun setup() {
        searchView.setOnQueryTextListener(this)
        searchView.setOnSuggestionListener(this)
        setupSuggestions()
        configureCloseButton()
    }

    private fun setupSuggestions() {
        val from = arrayOf(SUGGESTION_KEY)
        val to = intArrayOf(android.R.id.text1)
        searchView.suggestionsAdapter = SimpleCursorAdapter(
            context,
            R.layout.custom_simple_list_item, null, from, to,
            CursorAdapter.FLAG_REGISTER_CONTENT_OBSERVER
        )
    }

    internal fun populateSuggestionsAdapter(suggestions: List<SearchSuggestion>?) {
        val cursor = MatrixCursor(arrayOf(BaseColumns._ID, SUGGESTION_KEY))
        suggestions?.let {
            for (i in it.indices) {
                cursor.addRow(arrayOf(i, it[i].suggestion))
            }
        }
        searchView.suggestionsAdapter?.changeCursor(cursor)
    }

    private fun configureCloseButton() {
        val searchClose = searchView.javaClass.getDeclaredField("mCloseButton")
        searchClose.isAccessible = true
        val closeImage = searchClose.get(searchView) as ImageView
        closeImage.setImageResource(R.drawable.ic_close)
    }

    override fun onQueryTextSubmit(query: String?): Boolean {
        query?.let { text ->
            listener.onQuerySubmitted(text)
        }
        return false
    }

    override fun onQueryTextChange(newText: String?): Boolean {
        listener.onQueryChanged(newText.orEmpty())
        return true
    }

    override fun onSuggestionSelect(position: Int): Boolean {
        return true
    }

    override fun onSuggestionClick(position: Int): Boolean {
        listener.onSuggestionClicked(position)
        return true
    }

    companion object {
        private const val SUGGESTION_KEY = "suggestion"
    }
}
