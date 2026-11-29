package org.trading.project.data.market

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.port.OrderBookSource
import org.trading.project.domain.port.OrderBookUpdate
import org.trading.project.domain.port.WallClock

/**
 * Streams Binance's partial book, where every frame is already a complete top-of-book snapshot.
 * No REST snapshot and no sequence reconciliation: each accepted frame replaces the book, so a
 * dropped or malformed frame self-heals one tick later.
 */
class BinanceOrderBookSource(
    private val client: HttpClient,
    private val parser: BinanceOrderBookParser,
    private val clock: WallClock,
    private val foreground: Flow<Boolean>,
) : OrderBookSource {

    override fun orderBook(): Flow<OrderBookUpdate> = flow {
        foreground.collect { isForeground ->
            if (isForeground) {
                streamWhileForeground()
            } else {
                emit(OrderBookUpdate.Disconnected)
            }
        }
    }

    private suspend fun FlowCollector<OrderBookUpdate>.streamWhileForeground() {
        var retryDelay = 1.seconds
        while (currentCoroutineContext().isActive) {
            val connected = runSession()
            emit(OrderBookUpdate.Disconnected)
            delay(retryDelay)
            retryDelay = nextRetryDelay(retryDelay, connected)
        }
    }

    private suspend fun FlowCollector<OrderBookUpdate>.runSession(): Boolean {
        var connected = false
        try {
            client.webSocket(STREAM_URL) {
                connected = true
                val gate = BookFrameGate()
                for (frame in incoming) {
                    if (frame !is Frame.Text) continue
                    val book = parser.parseBookFrame(frame.readText())
                    val accepted = gate.accept(book)
                    if (gate.shouldAbandonSession()) break
                    if (!accepted || book == null) continue
                    emit(
                        OrderBookUpdate.Snapshot(
                            OrderBook(
                                bids = book.bids,
                                asks = book.asks,
                                lastUpdateId = book.lastUpdateId,
                                receivedAt = clock.now(),
                            ),
                        ),
                    )
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            emit(OrderBookUpdate.Disconnected)
        }
        return connected
    }

    private fun nextRetryDelay(current: Duration, connected: Boolean): Duration =
        if (connected) 1.seconds else (current * 2).coerceAtMost(30.seconds)

    companion object {
        const val STREAM_URL = "wss://data-stream.binance.vision/ws/btcusdt@depth20@100ms"
    }
}
