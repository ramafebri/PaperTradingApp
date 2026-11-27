import SwiftUI
import SharedLogic

struct ContentView: View {
    @StateObject private var model = TradingSessionModel()
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 20) {
                Text("BTC/USD")
                    .font(.title.bold())
                Text(model.livePrice)
                    .font(.system(.largeTitle, design: .monospaced))
                Text(model.status)
                    .foregroundStyle(.secondary)
                VStack(alignment: .leading, spacing: 12) {
                    LabeledContent("USD balance", value: model.usdBalance)
                    LabeledContent("BTC balance", value: model.btcBalance)
                }
                .padding()
                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12))
                Spacer()
            }
            .padding()
            .navigationTitle("Paper Trading")
        }
        .onAppear { model.start() }
        .onChange(of: scenePhase) { _, phase in
            model.setForeground(phase == .active)
        }
    }
}

#Preview {
    ContentView()
}
