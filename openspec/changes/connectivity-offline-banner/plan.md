# Plan: Application-Level Connectivity Observer with Offline Banner

## Overview

Implement a connectivity observer at the application level that displays a red "No Internet Connection" banner at the top of every screen when the device loses internet access. This will replace the existing offline indicators in MarketScreen and TradeScreen.

## Current State Analysis

### Existing Offline Indicators
1. **MarketScreen.kt:121** - Shows `"Offline: showing cached candles"` when `chartError` is present and `chartCached` is true
2. **TradeScreen.kt:74-82** - Shows `"Waiting for live price…"` when `priceAvailability != PriceAvailability.LIVE`

### Architecture
- **App Entry**: `PaperTradingApp.kt` - Main composable with Scaffold and bottom navigation
- **State Management**: `TradingSessionStore` exposes `AppUiState` with `connected: Boolean` field
- **Theme**: Dark theme with `SellRed` (0xFFF6465D) available for error states
- **DI**: Koin for dependency injection

## Implementation Plan

### Phase 1: Create Connectivity Observer Infrastructure

#### 1.1 Create ConnectivityObserver Interface
**File**: `sharedLogic/src/commonMain/kotlin/org/trading/project/domain/port/ConnectivityObserver.kt`

```kotlin
interface ConnectivityObserver {
    val isConnected: Flow<Boolean>
    fun startObserving()
    fun stopObserving()
}
```

#### 1.2 Create Android Implementation
**File**: `sharedLogic/src/androidMain/kotlin/org/trading/project/data/connectivity/AndroidConnectivityObserver.kt`

- Use `ConnectivityManager` with `NetworkCallback`
- Emit connectivity status via `StateFlow`
- Handle initial state and network changes
- Register/unregister callback in `startObserving()`/`stopObserving()`

#### 1.3 Create iOS Implementation (Stub)
**File**: `sharedLogic/src/iosMain/kotlin/org/trading/project/data/connectivity/IosConnectivityObserver.kt`

- Stub implementation for future iOS support
- Can use `NWPathMonitor` or similar

### Phase 2: Integrate with App State

#### 2.1 Update AppUiState
**File**: `sharedLogic/src/commonMain/kotlin/org/trading/project/session/AppUiState.kt`

- Add `hasInternetConnection: Boolean = true` field
- Keep existing `connected: Boolean` for WebSocket connection (separate concern)

#### 2.2 Update TradingSessionStore
**File**: `sharedLogic/src/commonMain/kotlin/org/trading/project/session/TradingSessionStore.kt`

- Inject `ConnectivityObserver`
- Start observing connectivity in `start()`
- Update `hasInternetConnection` state when connectivity changes
- Stop observing in appropriate lifecycle method

#### 2.3 Update DI Module
**File**: `app/src/androidMain/kotlin/org/trading/project/di/AppModule.kt`

- Add binding for `ConnectivityObserver` to `AndroidConnectivityObserver`

### Phase 3: Create Offline Banner UI Component

#### 3.1 Create OfflineBanner Composable
**File**: `app/src/androidMain/kotlin/org/trading/project/ui/shared/OfflineBanner.kt`

```kotlin
@Composable
fun OfflineBanner(isVisible: Boolean) {
    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically() + fadeIn(),
        exit = slideOutVertically() + fadeOut()
    ) {
        Surface(
            color = SellRed,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "No Internet Connection",
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
```

### Phase 4: Integrate Banner at App Level

#### 4.1 Update PaperTradingApp
**File**: `app/src/androidMain/kotlin/org/trading/project/PaperTradingApp.kt`

- Wrap the main content in a `Column`
- Add `OfflineBanner` at the top, above the `Scaffold`
- Observe `hasInternetConnection` from state
- Show banner when `!state.hasInternetConnection`

```kotlin
Column {
    OfflineBanner(isVisible = !state.hasInternetConnection)
    Scaffold(
        bottomBar = { /* existing */ }
    ) { padding ->
        // existing content
    }
}
```

### Phase 5: Remove Existing Offline Indicators

#### 5.1 Update MarketScreen
**File**: `app/src/androidMain/kotlin/org/trading/project/ui/market/MarketScreen.kt`

- Remove line 121: `state.chartError?.let { StatusBanner(if (state.chartCached) "Offline: showing cached candles" else it, SellRed) }`
- Keep other error handling for non-offline errors

#### 5.2 Update TradeScreen
**File**: `app/src/androidMain/kotlin/org/trading/project/ui/trade/TradeScreen.kt`

- Remove lines 74-82: The `"Waiting for live price…"` text block
- Keep the `canSubmitOrder` logic (button remains disabled)

### Phase 6: Add Required Permissions

#### 6.1 Update AndroidManifest
**File**: `app/src/androidMain/AndroidManifest.xml`

Add permission:
```xml
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```

## File Changes Summary

| File | Change Type | Description |
|------|-------------|-------------|
| `sharedLogic/src/commonMain/kotlin/org/trading/project/domain/port/ConnectivityObserver.kt` | Create | Interface for connectivity observation |
| `sharedLogic/src/androidMain/kotlin/org/trading/project/data/connectivity/AndroidConnectivityObserver.kt` | Create | Android implementation using ConnectivityManager |
| `sharedLogic/src/iosMain/kotlin/org/trading/project/data/connectivity/IosConnectivityObserver.kt` | Create | iOS stub implementation |
| `sharedLogic/src/commonMain/kotlin/org/trading/project/session/AppUiState.kt` | Modify | Add `hasInternetConnection` field |
| `sharedLogic/src/commonMain/kotlin/org/trading/project/session/TradingSessionStore.kt` | Modify | Integrate connectivity observer |
| `app/src/androidMain/kotlin/org/trading/project/di/AppModule.kt` | Modify | Add DI binding |
| `app/src/androidMain/kotlin/org/trading/project/ui/shared/OfflineBanner.kt` | Create | Offline banner composable |
| `app/src/androidMain/kotlin/org/trading/project/PaperTradingApp.kt` | Modify | Add banner at app level |
| `app/src/androidMain/kotlin/org/trading/project/ui/market/MarketScreen.kt` | Modify | Remove offline message |
| `app/src/androidMain/kotlin/org/trading/project/ui/trade/TradeScreen.kt` | Modify | Remove waiting message |
| `app/src/androidMain/AndroidManifest.xml` | Modify | Add ACCESS_NETWORK_STATE permission |

## Testing Considerations

1. **Manual Testing Scenarios**:
   - Enable airplane mode → banner appears on all screens
   - Disable airplane mode → banner disappears
   - Navigate between screens with no internet → banner persists
   - Background/foreground app with no internet → banner state maintained

2. **Edge Cases**:
   - Initial app launch with no internet
   - Network switching (WiFi ↔ Mobile data)
   - VPN connections

## Dependencies

- No new external dependencies required
- Uses Android's built-in `ConnectivityManager`
- Uses existing Compose animation APIs

## Notes

- The existing `connected` field in `AppUiState` tracks WebSocket connection status and should remain separate from internet connectivity
- The banner uses the existing `SellRed` color for consistency with error states
- Animation provides smooth show/hide transitions
- The banner is non-interactive (no tap action required)
