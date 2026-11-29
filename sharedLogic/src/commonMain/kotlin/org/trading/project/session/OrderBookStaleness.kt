package org.trading.project.session

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.trading.project.domain.model.OrderBookState

/** 50 missed frames at 100 ms: long enough to ignore a hiccup, short enough to never show a dead book as live. */
internal val ORDER_BOOK_STALE_AFTER: Duration = 5.seconds

internal const val ORDER_BOOK_STALL_MESSAGE = "Order book is not updating"

/**
 * A ready book decays to an error once no frame has arrived for [ORDER_BOOK_STALE_AFTER]: a silent
 * socket must be visible in the panel, not presented as live prices.
 */
internal fun bookStateAfterSilence(idle: Duration, state: OrderBookState): OrderBookState =
    if (state is OrderBookState.Ready && idle > ORDER_BOOK_STALE_AFTER) {
        OrderBookState.Error(ORDER_BOOK_STALL_MESSAGE)
    } else {
        state
    }
