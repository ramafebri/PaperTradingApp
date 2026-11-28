package org.trading.project.ui.market

import kotlin.test.Test
import kotlin.test.assertEquals

class CandleViewportTest {

    @Test
    fun atEndShowsTheNewestCandles() {
        val viewport = CandleViewport.atEnd(500)

        assertEquals(CandleViewport.DEFAULT_COUNT, viewport.visibleCount(500))
        assertEquals(470, viewport.startIndex(500))
    }

    @Test
    fun aShortHistoryIsFullyVisible() {
        val viewport = CandleViewport.atEnd(10)

        assertEquals(10, viewport.visibleCount(10))
        assertEquals(0, viewport.startIndex(10))
    }

    @Test
    fun startIndexSnapsAndClamps() {
        assertEquals(0, CandleViewport(first = -3f, count = 30).startIndex(500))
        assertEquals(470, CandleViewport(first = 999f, count = 30).startIndex(500))
        assertEquals(5, CandleViewport(first = 4.6f, count = 30).startIndex(500))
    }

    @Test
    fun draggingRightRevealsEarlierCandles() {
        val next =
            CandleViewport(first = 100f, count = 30)
                .transformed(dragCandles = 10f, zoom = 1f, anchorFraction = 0.5f, total = 500)

        assertEquals(90f, next.first, 0.001f)
        assertEquals(30, next.count)
    }

    @Test
    fun draggingLeftRevealsLaterCandles() {
        val next =
            CandleViewport(first = 100f, count = 30)
                .transformed(dragCandles = -10f, zoom = 1f, anchorFraction = 0.5f, total = 500)

        assertEquals(110f, next.first, 0.001f)
    }

    @Test
    fun zoomKeepsTheAnchorCandleInPlace() {
        val next =
            CandleViewport(first = 100f, count = 30)
                .transformed(dragCandles = 0f, zoom = 2f, anchorFraction = 0.5f, total = 500)

        assertEquals(15, next.count)
        assertEquals(107.5f, next.first, 0.001f)
    }

    @Test
    fun zoomIsClampedToTheCountLimits() {
        val zoomedOut =
            CandleViewport(first = 100f, count = 30)
                .transformed(dragCandles = 0f, zoom = 0.01f, anchorFraction = 0.5f, total = 500)
        assertEquals(CandleViewport.MAX_COUNT, zoomedOut.count)

        val zoomedIn =
            CandleViewport(first = 100f, count = 30)
                .transformed(dragCandles = 0f, zoom = 100f, anchorFraction = 0.5f, total = 500)
        assertEquals(CandleViewport.MIN_COUNT, zoomedIn.count)
    }

    @Test
    fun theWindowStaysInsideTheHistory() {
        val earliest =
            CandleViewport(first = 5f, count = 30)
                .transformed(dragCandles = 100f, zoom = 1f, anchorFraction = 0.5f, total = 500)
        assertEquals(0f, earliest.first, 0.001f)

        val latest =
            CandleViewport(first = 460f, count = 30)
                .transformed(dragCandles = -100f, zoom = 1f, anchorFraction = 0.5f, total = 500)
        assertEquals(470f, latest.first, 0.001f)
    }

    @Test
    fun aShortHistoryCannotZoomOutBeyondItsSize() {
        val next = CandleViewport.atEnd(10).transformed(0f, 0.5f, 0.5f, 10)

        assertEquals(10, next.visibleCount(10))
    }

    @Test
    fun zoomingInOnAShortHistoryStillReducesTheWindow() {
        val next = CandleViewport.atEnd(10).transformed(0f, 2f, 0.5f, 10)

        assertEquals(5, next.visibleCount(10))
    }
}
