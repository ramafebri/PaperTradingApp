package org.trading.project.ui.market

import com.patrykandpatrick.vico.compose.common.data.MutableExtraStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaddedPriceRangeTest {

    @Test
    fun thePaddingIsSymmetricSoTheBandStaysCentered() {
        val minY = 84_000.0
        val maxY = 86_000.0
        val extraStore = MutableExtraStore()

        val paddedMin = PaddedPriceRange.getMinY(minY, maxY, extraStore)
        val paddedMax = PaddedPriceRange.getMaxY(minY, maxY, extraStore)

        assertEquals((minY + maxY) / 2, (paddedMin + paddedMax) / 2, 1e-9)
    }

    @Test
    fun thePaddingIsAFractionOfTheVisibleSpan() {
        val extraStore = MutableExtraStore()

        val paddedMin = PaddedPriceRange.getMinY(84_000.0, 86_000.0, extraStore)
        val paddedMax = PaddedPriceRange.getMaxY(84_000.0, 86_000.0, extraStore)

        assertTrue(84_000.0 - paddedMin >= 79.9)
        assertTrue(paddedMax - 86_000.0 >= 79.9)
    }

    @Test
    fun aFlatRangeStillGetsPadding() {
        val extraStore = MutableExtraStore()

        val paddedMin = PaddedPriceRange.getMinY(80_000.0, 80_000.0, extraStore)
        val paddedMax = PaddedPriceRange.getMaxY(80_000.0, 80_000.0, extraStore)

        assertTrue(paddedMax > paddedMin)
    }
}
