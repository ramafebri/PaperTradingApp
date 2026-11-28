package org.trading.project.ui.shared

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewTradeTicks

private const val PREVIEW_DEPTH = 20
private val PREVIEW_INSET = Modifier.fillMaxWidth().padding(16.dp)

@Preview(name = "Trade tape live", widthDp = 412, showBackground = true)
@Composable
private fun TradeTapeLivePreview() {
    PreviewScreen {
        TradeTapePanel(
            trades = previewTradeTicks(PREVIEW_DEPTH),
            connected = true,
            depth = PREVIEW_DEPTH,
            modifier = PREVIEW_INSET,
        )
    }
}

/** No prints yet: the tape must keep its full height with placeholders. */
@Preview(name = "Trade tape empty", widthDp = 412, showBackground = true)
@Composable
private fun TradeTapeEmptyPreview() {
    PreviewScreen {
        TradeTapePanel(
            trades = emptyList(),
            connected = true,
            depth = PREVIEW_DEPTH,
            modifier = PREVIEW_INSET,
        )
    }
}

@Preview(name = "Trade tape waiting", widthDp = 412, showBackground = true)
@Composable
private fun TradeTapeWaitingPreview() {
    PreviewScreen {
        TradeTapePanel(
            trades = emptyList(),
            connected = false,
            depth = PREVIEW_DEPTH,
            modifier = PREVIEW_INSET,
        )
    }
}

/** Narrow phone: three columns must still fit without wrapping or clipped amounts. */
@Preview(name = "Trade tape narrow", widthDp = 360, showBackground = true)
@Composable
private fun TradeTapeNarrowPreview() {
    PreviewScreen {
        TradeTapePanel(
            trades = previewTradeTicks(PREVIEW_DEPTH),
            connected = true,
            depth = PREVIEW_DEPTH,
            modifier = PREVIEW_INSET,
        )
    }
}
