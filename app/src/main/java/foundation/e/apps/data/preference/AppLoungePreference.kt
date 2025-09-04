/*
 * Copyright (C) 2025 e Foundation
 * Copyright (C) 2021-2024 MURENA SAS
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

package foundation.e.apps.data.preference

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import foundation.e.apps.OpenForTesting
import foundation.e.apps.R
import foundation.e.apps.data.Constants.PREFERENCE_SHOW_FOSS
import foundation.e.apps.data.Constants.PREFERENCE_SHOW_GPLAY
import foundation.e.apps.data.Constants.PREFERENCE_SHOW_PWA
import foundation.e.apps.data.enums.User
import javax.inject.Inject
import javax.inject.Singleton

@Suppress("TooManyFunctions")
@Singleton
@OpenForTesting
class AppLoungePreference @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLoungeDataStore: AppLoungeDataStore
) {

    private val preferenceManager = PreferenceManager.getDefaultSharedPreferences(context)

    fun preferredApplicationType(): String {
        val showFOSSApplications = preferenceManager.getBoolean(PREFERENCE_SHOW_FOSS, false)
        val showPWAApplications = preferenceManager.getBoolean(PREFERENCE_SHOW_PWA, false)

        return when {
            showFOSSApplications -> "open"
            showPWAApplications -> "pwa"
            else -> "any"
        }
    }

    fun isOpenSourceSelected() = preferenceManager.getBoolean(PREFERENCE_SHOW_FOSS, true)
    fun isPWASelected() = preferenceManager.getBoolean(PREFERENCE_SHOW_PWA, true)
    fun isPlayStoreSelected() = preferenceManager.getBoolean(PREFERENCE_SHOW_GPLAY, true)

    fun disablePlayStore() = preferenceManager.edit { putBoolean(PREFERENCE_SHOW_GPLAY, false) }
    fun disableOpenSource() = preferenceManager.edit { putBoolean(PREFERENCE_SHOW_FOSS, false) }
    fun disablePwa() = preferenceManager.edit { putBoolean(PREFERENCE_SHOW_PWA, false) }

    fun enablePlayStore() = preferenceManager.edit { putBoolean(PREFERENCE_SHOW_GPLAY, true) }
    fun enableOpenSource() = preferenceManager.edit { putBoolean(PREFERENCE_SHOW_FOSS, true) }
    fun enablePwa() = preferenceManager.edit { putBoolean(PREFERENCE_SHOW_PWA, true) }

    fun getUpdateInterval(): Long {
        val currentUser = appLoungeDataStore.getUserType()
        return when (currentUser) {
            User.ANONYMOUS -> preferenceManager.getString(
                context.getString(R.string.update_check_intervals_anonymous),
                context.getString(R.string.preference_update_interval_default_anonymous)
            )!!.toLong()
            else -> preferenceManager.getString(
                context.getString(R.string.update_check_intervals),
                context.getString(R.string.preference_update_interval_default)
            )!!.toLong()
        }
    }

    fun shouldUpdateAppsFromOtherStores() = preferenceManager.getBoolean(
        context.getString(R.string.update_apps_from_other_stores),
        true
    )

    fun migrateAnonymousUserUpdateInterval() {
        val updateIntervals = context.resources.getStringArray(R.array.update_interval_values)
        val daily = updateIntervals[0]   // 24
        val weekly = updateIntervals[1]  // 168
        val monthly = updateIntervals[2] // 720
        val migrationCompleted = preferenceManager.getBoolean(
            context.getString(R.string.anonymous_update_migration_completed),
            false
        )

        if (migrationCompleted) return

        if (appLoungeDataStore.getUserType() == User.ANONYMOUS) {
            val currentInterval = preferenceManager.getString(
                context.getString(R.string.update_check_intervals),
                null
            )
            currentInterval?.let { interval ->
                val newVal = when (interval) {
                    daily -> weekly
                    weekly, monthly -> interval
                    else -> context.getString(R.string.preference_update_interval_default_anonymous)
                }
                preferenceManager.edit {
                    putString(
                        context.getString(R.string.update_check_intervals_anonymous),
                        newVal
                    )
                }
            }
        }

        preferenceManager.edit {
            putBoolean(context.getString(R.string.anonymous_update_migration_completed), true)
        }
    }
}
