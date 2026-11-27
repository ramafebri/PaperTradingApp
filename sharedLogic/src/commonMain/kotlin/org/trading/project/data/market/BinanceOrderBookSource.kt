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
import org.trading.project.domain.port.OrderBookSource
import org.trading.project.domain.port.OrderBookUpdate

class BinanceOrderBookSource(
    private val client: HttpClient,
    private val restSource: BinanceRestSource,
    private val parser: BinanceOrderBookParser,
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
            // Step 1: Fetch REST snapshot
            val snapshot = restSource.orderBookSnapshot(limit = 20)
            emit(OrderBookUpdate.Snapshot(snapshot))

            // Step 2: Connect WebSocket and reconcile sequence gaps.
            val synchronizer = OrderBookSynchronizer(snapshot)
            client.webSocket(STREAM_URL) {
                connected = true
                for (frame in incoming) {
                    if (frame !is Frame.Text) continue
                    val update = parser.parseDepthUpdate(frame.readText()) ?: continue

                    when (val result = synchronizer.onUpdate(update)) {
                        is OrderBookSyncResult.Updates -> result.updates.forEach { emit(it) }
                        OrderBookSyncResult.Gap -> {
                            emit(OrderBookUpdate.Disconnected)
                            break
                        }
                    }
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
