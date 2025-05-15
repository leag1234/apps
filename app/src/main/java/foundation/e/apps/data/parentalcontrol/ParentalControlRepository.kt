/*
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

package foundation.e.apps.data.parentalcontrol

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.net.toUri

@Singleton
class ParentalControlRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        private const val URI_PARENTAL_CONTROL_PROVIDER =
            "content://foundation.e.parentalcontrol.provider/age"
        private const val URI_PARENTAL_CONTROL_INSTALL_TYPE_APP_MANAGEMENT =
            "content://foundation.e.parentalcontrol.provider/protectionmode"
        const val KEY_PARENTAL_GUIDANCE = "parental guidance"
    }

    fun getSelectedAgeGroup(): Age {
        val uri = URI_PARENTAL_CONTROL_PROVIDER.toUri()
        val cursor = context.contentResolver.query(uri, null, null, null, null)

        cursor?.use {
            if (it.moveToFirst()) {
                val ageOrdinal = it.getInt(it.getColumnIndexOrThrow("age"))
                return Age.entries[ageOrdinal]
            }
        }

        return Age.PARENTAL_CONTROL_DISABLED
    }

    fun getSelectedProtectionMode(): ProtectionMode {
        val uri = URI_PARENTAL_CONTROL_INSTALL_TYPE_APP_MANAGEMENT.toUri()
        val cursor = context.contentResolver.query(uri, null, null, null, null)

        cursor?.use {
            if (it.moveToFirst()) {
                val protectionMode = it.getInt(it.getColumnIndexOrThrow("protectionmode"))
                return ProtectionMode.entries[protectionMode]
            }
        }

        return ProtectionMode.DISABLED_MODE
    }
}

enum class Age {
    THREE,
    SIX,
    ELEVEN,
    FIFTEEN,
    SEVENTEEN,
    PARENTAL_CONTROL_DISABLED
}

enum class ProtectionMode {
    REGULAR_MODE,
    REQUEST_PIN_MODE,
    DISABLED_MODE
}
