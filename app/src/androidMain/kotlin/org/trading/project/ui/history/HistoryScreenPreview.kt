package org.trading.project.ui.history

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewState

@Preview(name = "History populated", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun HistoryScreenPopulatedPreview() {
    PreviewScreen {
        HistoryScreen(state = previewState(), dispatch = {})
    }
}

@Preview(name = "History empty", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun HistoryScreenEmptyPreview() {
    PreviewScreen {
        HistoryScreen(state = previewState().copy(ledger = emptyList()), dispatch = {})
    }
}
