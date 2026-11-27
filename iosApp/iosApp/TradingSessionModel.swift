import Foundation
import SharedLogic

@MainActor
final class TradingSessionModel: ObservableObject {
    @Published private(set) var usdBalance = "—"
    @Published private(set) var btcBalance = "—"
    @Published private(set) var livePrice = "Waiting for live price"
    @Published private(set) var status = "Starting shared trading session"

    private let session = IosTradingSession()
    private var observation: StateObservation<AppUiState>?

    func start() {
        session.start()
        observation = session.observeState { [weak self] state in
            Task { @MainActor in
                self?.render(state)
            }
        }
        session.setForeground(active: true)
    }

    func setForeground(_ active: Bool) {
        session.setForeground(active: active)
    }

    private func render(_ state: AppUiState) {
        usdBalance = state.wallet?.usdBalance.toPlainString() ?? "—"
        btcBalance = state.wallet?.btcBalance.toPlainString() ?? "—"
        livePrice = state.latestPrice?.price.toPlainString() ?? "Price unavailable"
        status = state.connected ? "Shared live session connected" : "Live pricing unavailable"
    }

    deinit {
        observation?.cancel()
        session.setForeground(active: false)
    }
}
