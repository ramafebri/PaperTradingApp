package org.trading.project.data.market

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import org.trading.project.domain.port.WallClock

class BinanceLivePriceSource(
    private val client: HttpClient,
    private val parser: BinanceWebSocketParser,
    private val clock: WallClock,
    private val foreground: Flow<Boolean>,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun prices(): Flow<PriceUpdate> = foreground.transformLatest { isForeground ->
            if (!isForeground) {
                emit(PriceUpdate.Disconnected)
                return@transformLatest
            }
            var retryDelay = 1.seconds
            while (currentCoroutineContext().isActive) {
                val sessionId = parser.startSession()
                var connected = false
                try {
                    client.webSocket(STREAM_URL) {
                        connected = true
                        emit(PriceUpdate.Connected(sessionId))
                        for (frame in incoming) {
                            if (frame !is Frame.Text) continue
                            val snapshot = parser.parse(frame.readText(), clock.now()) ?: continue
                            emit(PriceUpdate.Tick(snapshot))
                        }
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    emit(PriceUpdate.Disconnected)
                }
                emit(PriceUpdate.Disconnected)
                delay(retryDelay)
                retryDelay = if (connected) 1.seconds else (retryDelay * 2).coerceAtMost(30.seconds)
            }
        }

    companion object {
        const val STREAM_URL = "wss://data-stream.binance.vision/ws/btcusdt@kline_1m"
    }
}

sealed interface PriceUpdate {
    data class Connected(val sessionId: Long) : PriceUpdate
    data class Tick(val snapshot: org.trading.project.domain.model.PriceSnapshot) : PriceUpdate
    data object Disconnected : PriceUpdate
}
