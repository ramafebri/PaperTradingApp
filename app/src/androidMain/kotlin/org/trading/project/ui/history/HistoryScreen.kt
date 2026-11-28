package org.trading.project.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Trade
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.MetricRow
import org.trading.project.ui.shared.StatusBanner
import org.trading.project.ui.shared.TradingCard
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SellRed

private fun LedgerFilter.matches(trade: Trade): Boolean = this == LedgerFilter.ALL || trade.side.name == name

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(state: AppUiState, dispatch: (AppIntent) -> Unit) {
    val listState = rememberLazyListState()
    val currentState by rememberUpdatedState(state)
    var filterName by rememberSaveable { mutableStateOf(LedgerFilter.ALL.name) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val filter = LedgerFilter.valueOf(filterName)

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }.collect { index ->
            if (shouldLoadMoreLedger(index, currentState)) {
                dispatch(AppIntent.LoadMoreLedger)
            }
        }
    }

    HistoryContent(
        ledger = state.ledger,
        ledgerError = state.ledgerError,
        ledgerLoading = state.ledgerLoading,
        hasMore = state.ledgerNextBeforeId != null,
        filter = filter,
        listState = listState,
        dispatch = dispatch,
        onShowFilter = { showFilterSheet = true },
    )

    if (showFilterSheet) {
        HistoryFilterSheet(
            filter = filter,
            onSelect = {
                filterName = it.name
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }
}

private fun shouldLoadMoreLedger(index: Int?, state: AppUiState): Boolean {
    if (index == null || state.ledgerNextBeforeId == null || state.ledgerLoading) return false
    return index >= state.ledger.lastIndex - 3
}

@Composable
private fun HistoryContent(
    ledger: List<Trade>,
    ledgerError: String?,
    ledgerLoading: Boolean,
    hasMore: Boolean,
    filter: LedgerFilter,
    listState: LazyListState,
    dispatch: (AppIntent) -> Unit,
    onShowFilter: () -> Unit,
) {
    val visibleTrades = ledger.filter { filter.matches(it) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        state = listState,
    ) {
        item {
            HistoryHeader(filter = filter, onShowFilter = onShowFilter)
        }
        ledgerError?.let { item { StatusBanner(it, SellRed) } }
        if (visibleTrades.isEmpty() && !ledgerLoading) {
            item { Text(if (filter == LedgerFilter.ALL) "No trades yet" else "No ${filter.name} trades") }
        }
        items(visibleTrades, key = { it.ledgerId }) { trade ->
            TradingCard {
                MetricRow(
                    trade.side.name,
                    TradeMath.displayUsdAmount(trade.usdAmount),
                    if (trade.side.name == "BUY") BuyGreen else SellRed,
                )
                MetricRow("Quantity", "${TradeMath.displayBtc(trade.btcQuantity)} BTC")
                MetricRow("Price", TradeMath.displayUsdAmount(trade.executionPrice))
                Text(formatTradeTimestamp(trade.recordedAt), color = MaterialTheme.colorScheme.secondary)
            }
        }
        if (hasMore) {
            item {
                TextButton(onClick = { dispatch(AppIntent.LoadMoreLedger) }) {
                    Text(if (ledgerLoading) "Loading…" else "Load more")
                }
            }
        }
    }
}

@Composable
private fun HistoryHeader(filter: LedgerFilter, onShowFilter: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Trade History", style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = onShowFilter) {
            Icon(
                imageVector = Icons.Filled.FilterList,
                contentDescription = "Filter trades",
                tint = if (filter == LedgerFilter.ALL) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryFilterSheet(
    filter: LedgerFilter,
    onSelect: (LedgerFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
    ) {
        HistoryFilterSheetContent(filter = filter, onSelect = onSelect)
    }
}

@Composable
internal fun HistoryFilterSheetContent(filter: LedgerFilter, onSelect: (LedgerFilter) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Filter by type", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LedgerFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { onSelect(option) },
                    label = { Text(option.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = filterChipColor(option),
                    ),
                )
            }
        }
    }
}

@Composable
private fun filterChipColor(option: LedgerFilter): Color = when (option) {
    LedgerFilter.BUY -> BuyGreen
    LedgerFilter.SELL -> SellRed
    LedgerFilter.ALL -> MaterialTheme.colorScheme.primary
}

private fun formatTradeTimestamp(instant: Instant): String {
    val dateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    fun Int.twoDigits() = toString().padStart(2, '0')
    return "${dateTime.date} ${dateTime.hour.twoDigits()}:${dateTime.minute.twoDigits()}:${dateTime.second.twoDigits()}"
}
