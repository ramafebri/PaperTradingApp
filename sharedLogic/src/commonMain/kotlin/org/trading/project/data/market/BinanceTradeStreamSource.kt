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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.isActive
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.port.WallClock
import org.trading.project.session.BackgroundStreaming

class BinanceTradeStreamSource(
    private val client: HttpClient,
    private val parser: BinanceAggTradeParser,
    private val clock: WallClock,
    private val foreground: Flow<Boolean>,
    private val backgroundStreaming: BackgroundStreaming,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun trades(): Flow<TradeUpdate> = combine(foreground, backgroundStreaming.enabled) { fg, bg -> fg || bg }
        .transformLatest { streamingActive ->
            if (!streamingActive) {
                emit(TradeUpdate.Disconnected)
                return@transformLatest
            }
            var retryDelay = 1.seconds
            while (currentCoroutineContext().isActive) {
                val sessionId = parser.startSession()
                var connected = false
                try {
                    client.webSocket(STREAM_URL) {
                        connected = true
                        emit(TradeUpdate.Connected(sessionId))
                        for (frame in incoming) {
                            if (frame !is Frame.Text) continue
                            val tick = parser.parse(frame.readText(), clock.now()) ?: continue
                            emit(TradeUpdate.Tick(tick))
                        }
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    emit(TradeUpdate.Disconnected)
                }
                emit(TradeUpdate.Disconnected)
                delay(retryDelay)
                retryDelay = if (connected) 1.seconds else (retryDelay * 2).coerceAtMost(30.seconds)
            }
        }

    companion object {
        const val STREAM_URL = "wss://data-stream.binance.vision/ws/btcusdt@aggTrade"
    }
}

sealed interface TradeUpdate {
    data class Connected(val sessionId: Long) : TradeUpdate
    data class Tick(val tick: TradeTick) : TradeUpdate
    data object Disconnected : TradeUpdate
}
