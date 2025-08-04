package foundation.e.apps.data.application.utils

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

import junit.framework.TestCase.assertEquals
import org.junit.Test


class BinaryToDecimalSizeConverterTest {

    @Test
    fun `test valid MiB to MB conversion`() {
        assertEquals("1.05 MB", convertBinaryToDecimal("1 MiB"))
        assertEquals("2.10 MB", convertBinaryToDecimal("2 MiB"))
    }

    @Test
    fun `test valid KiB to KB conversion`() {
        assertEquals("1.02 KB", convertBinaryToDecimal("1 KiB"))
        assertEquals("1048.58 KB", convertBinaryToDecimal("1024 KiB"))
    }

    @Test
    fun `test valid GiB to GB conversion`() {
        assertEquals("1.07 GB", convertBinaryToDecimal("1 GiB"))
        assertEquals("2.15 GB", convertBinaryToDecimal("2 GiB"))
    }

    @Test
    fun `test unknown unit`() {
        assertEquals("", convertBinaryToDecimal("1 TiB")) // Tebibyte
        assertEquals("", convertBinaryToDecimal("1 PiB")) // Pebibyte
    }

    @Test
    fun `test edge cases with zero and negative values`() {
        assertEquals("0.00 MB", convertBinaryToDecimal("0 MiB"))
        assertEquals("0.00 KB", convertBinaryToDecimal("0 KiB"))
        assertEquals("0.00 GB", convertBinaryToDecimal("0 GiB"))

        assertEquals("", convertBinaryToDecimal("-1 MiB")) // Negative value
        assertEquals("", convertBinaryToDecimal("-1024 KiB")) // Negative value
    }
}
