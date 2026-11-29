package org.trading.project.data.market

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import org.trading.project.domain.model.Decimal

class BinanceOrderBookParserTest {

    private val parser = BinanceOrderBookParser(Json { ignoreUnknownKeys = true })

    /**
     * Captured from `wss://data-stream.binance.vision/ws/btcusdt@depth20@100ms`: a partial-book
     * frame carries `lastUpdateId`, `bids` and `asks` only. There is no event type, symbol, event
     * time, `U`/`u` range, and the level keys are `bids`/`asks` rather than `b`/`a`.
     */
    private val capturedFrame = """
        {"lastUpdateId":103889333174,"bids":[["59419.82000000","5.70778000"],["59419.36000000","0.00600000"],["59419.08000000","0.00009000"]],"asks":[["59419.83000000","0.50000000"],["59419.84000000","2.00000000"],["59419.90000000","1.00000000"]]}
    """.trimIndent()

    @Test
    fun parsesThePartialBookSchemaThatHasNoEventFields() {
        val frame = assertNotNull(parser.parseBookFrame(capturedFrame))

        assertEquals(103_889_333_174L, frame.lastUpdateId)
        assertEquals(
            listOf("59419.82", "59419.36", "59419.08"),
            frame.bids.map { it.price.toPlainString() },
        )
        assertEquals(
            listOf("59419.83", "59419.84", "59419.9"),
            frame.asks.map { it.price.toPlainString() },
        )
        assertEquals(Decimal.parse("5.70778000"), frame.bids.first().quantity)
    }

    @Test
    fun rejectsADiffDepthFrameThatHasNoBookArrays() {
        val diffFrame = """{"e":"depthUpdate","E":1735,"s":"BTCUSDT","U":1,"u":2,"b":[],"a":[]}"""

        assertNull(parser.parseBookFrame(diffFrame))
    }

    @Test
    fun rejectsAFrameWithoutLastUpdateId() {
        assertNull(parser.parseBookFrame("""{"bids":[["50000","1"]],"asks":[]}"""))
    }

    @Test
    fun rejectsAFrameMissingASide() {
        assertNull(parser.parseBookFrame("""{"lastUpdateId":1,"bids":[["50000","1"]]}"""))
    }

    @Test
    fun rejectsUnparsableNumbers() {
        assertNull(
            parser.parseBookFrame("""{"lastUpdateId":1,"bids":[["abc","1"]],"asks":[["50001","1"]]}"""),
        )
        assertNull(
            parser.parseBookFrame("""{"lastUpdateId":1,"bids":[["50000","1"]],"asks":[["50001","x"]]}"""),
        )
    }

    @Test
    fun rejectsNonPositivePricesAndNegativeQuantities() {
        assertNull(
            parser.parseBookFrame("""{"lastUpdateId":1,"bids":[["0","1"]],"asks":[["50001","1"]]}"""),
        )
        assertNull(
            parser.parseBookFrame("""{"lastUpdateId":1,"bids":[["50000","-1"]],"asks":[["50001","1"]]}"""),
        )
    }

    @Test
    fun rejectsUnsortedAndDuplicateLevels() {
        assertNull(
            parser.parseBookFrame(
                """{"lastUpdateId":1,"bids":[["49999","1"],["50000","1"]],"asks":[["50001","1"]]}""",
            ),
        )
        assertNull(
            parser.parseBookFrame(
                """{"lastUpdateId":1,"bids":[["50000","1"],["50000","2"]],"asks":[["50001","1"]]}""",
            ),
        )
        assertNull(
            parser.parseBookFrame(
                """{"lastUpdateId":1,"bids":[["50000","1"]],"asks":[["50001","1"],["50000","1"]]}""",
            ),
        )
    }

    @Test
    fun dropsLevelsWithoutRestingSize() {
        val frame = assertNotNull(
            parser.parseBookFrame(
                """{"lastUpdateId":1,"bids":[["50000","0.00000000"],["49999","2"]],"asks":[["50001","1"]]}""",
            ),
        )

        assertEquals(listOf("49999"), frame.bids.map { it.price.toPlainString() })
    }

    @Test
    fun acceptsAOneSidedBookBecauseThePanelPadsTheMissingRows() {
        val frame = assertNotNull(
            parser.parseBookFrame("""{"lastUpdateId":1,"bids":[["50000","1"]],"asks":[]}"""),
        )

        assertEquals(1, frame.bids.size)
        assertEquals(emptyList(), frame.asks)
    }

    @Test
    fun rejectsABookThatIsEmptyOnBothSides() {
        assertNull(parser.parseBookFrame("""{"lastUpdateId":1,"bids":[],"asks":[]}"""))
    }

    @Test
    fun trimsEachSideToTheStreamDepth() {
        val bids = (0 until 25).joinToString(",") { index -> """["${50_000 - index}","1"]""" }
        val frame = assertNotNull(
            parser.parseBookFrame("""{"lastUpdateId":1,"bids":[$bids],"asks":[["50001","1"]]}"""),
        )

        assertEquals(BinanceOrderBookParser.MAX_LEVELS_PER_SIDE, frame.bids.size)
        assertEquals("50000", frame.bids.first().price.toPlainString())
        assertEquals("49981", frame.bids.last().price.toPlainString())
    }

    @Test
    fun rejectsMalformedJson() {
        assertNull(parser.parseBookFrame("not json"))
        assertNull(parser.parseBookFrame("[]"))
    }
}
