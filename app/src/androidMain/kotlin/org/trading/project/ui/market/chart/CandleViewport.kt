package org.trading.project.ui.market.chart

import androidx.compose.runtime.Stable
import com.patrykandpatrick.vico.compose.cartesian.VicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.VicoZoomState

/**
 * The one viewport both panes of the candle chart share.
 *
 * Vico lets a [VicoScrollState] and a [VicoZoomState] be passed to more than one chart, so the
 * price and volume panes scroll and zoom as one. The states are per interval: a new interval starts
 * at the latest candle at the default zoom rather than inheriting the previous one's position.
 */
@Stable
internal class CandleViewport(
    val scrollState: VicoScrollState,
    val zoomState: VicoZoomState,
)
