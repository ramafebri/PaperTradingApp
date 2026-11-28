package org.trading.project.ui.shared

import com.patrykandpatrick.vico.compose.common.data.MutableExtraStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SnappedPriceRangeTest {

    @Test
    fun thePublishedScaleDefinesTheRange() {
        val extraStore = MutableExtraStore()
        extraStore.putChartPriceScale(
            VicoPriceScale(min = 59_560.0, max = 59_600.0, step = 10.0, decimals = 0),
        )

        assertEquals(59_560.0, SnappedPriceRange.getMinY(59_561.8, 59_598.3, extraStore))
        assertEquals(59_600.0, SnappedPriceRange.getMaxY(59_561.8, 59_598.3, extraStore))
    }

    @Test
    fun theFirstFrameFallsBackToPadding() {
        val extraStore = MutableExtraStore()

        assertTrue(SnappedPriceRange.getMinY(59_561.8, 59_598.3, extraStore) < 59_561.8)
        assertTrue(SnappedPriceRange.getMaxY(59_561.8, 59_598.3, extraStore) > 59_598.3)
    }

    @Test
    fun aFlatFirstFrameStillGetsARange() {
        val extraStore = MutableExtraStore()

        val min = SnappedPriceRange.getMinY(60_000.0, 60_000.0, extraStore)
        val max = SnappedPriceRange.getMaxY(60_000.0, 60_000.0, extraStore)

        assertTrue(max > min)
    }
}
