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

package foundation.e.apps.data.application.utils

import java.util.Locale

@Suppress("MagicNumber")
fun convertBinaryToDecimal(input: String): String {
    val binaryToDecimalMap = mapOf(
        "KiB" to "KB",
        "MiB" to "MB",
        "GiB" to "GB"
    )

    val regex = Regex("(-?\\d+(?:\\.\\d+)?)\\s*([KMG]iB)")
    val matchResult = regex.find(input)

    return if (matchResult != null) {
        val value = matchResult.groupValues[1].toDouble()

        if (value < 0) {
            return ""
        }

        val binaryUnit = matchResult.groupValues[2]
        val decimalUnit = binaryToDecimalMap[binaryUnit]

        if (decimalUnit != null) {
            // Convert the value from binary to decimal using the correct factor
            val decimalValue = when (binaryUnit) {
                "KiB" -> value * 1.024
                "MiB" -> value * 1.048576
                "GiB" -> value * 1.073741824
                else -> value
            }
            String.format(Locale.getDefault(), "%.2f %s", decimalValue, decimalUnit)
        } else {
            "" // Unknown unit
        }
    } else {
        "" // Invalid input format
    }
}
