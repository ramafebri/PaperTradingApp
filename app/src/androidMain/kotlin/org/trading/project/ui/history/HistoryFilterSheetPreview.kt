package org.trading.project.ui.history

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.ui.preview.PreviewBottomSheet

@Preview(name = "History filter sheet", widthDp = 412, heightDp = 300, showBackground = true)
@Composable
private fun HistoryFilterSheetPreview() {
    PreviewBottomSheet {
        HistoryFilterSheetContent(filter = LedgerFilter.BUY, onSelect = {})
    }
}
