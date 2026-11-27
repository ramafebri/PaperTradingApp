# PaperTradingApp

A BTC/USD paper-trading simulator with shared Kotlin Multiplatform business logic and native mobile presentation.

## Architecture

- `sharedLogic/src/commonMain`: domain models, exact-decimal trading, portfolio accounting, Binance clients, SQLDelight persistence, repositories, and application session state.
- `sharedLogic/src/androidMain` and `sharedLogic/src/iosMain`: platform database, networking, clock, and native adapters.
- `app/src/androidMain`: Android Compose UI, Koin wiring, and application entry point.
- `iosApp/iosApp`: SwiftUI views observing `SharedLogic` state and dispatching shared intents.

Trading rules, wallet mutations, market-data validation, and accounting must remain in `sharedLogic`; native UI layers must not duplicate them.

## Android

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## iOS

Open `iosApp/iosApp.xcodeproj` in Xcode on macOS. The existing `Compile Kotlin Framework` build phase runs `:sharedLogic:embedAndSignAppleFrameworkForXcode`, exporting the shared core as `SharedLogic` for SwiftUI.

To compile the shared iOS simulator target from Gradle:

```bash
./gradlew :sharedLogic:compileKotlinIosSimulatorArm64
```

iOS linking, simulator execution, and UI verification require macOS/Xcode.

## Shared tests

```bash
./gradlew :sharedLogic:testAndroidHostTest
./gradlew :app:testDebugUnitTest
```

`sharedLogic/src/androidHostTest` contains the integration suites. They use the real SQLDelight schema through the JVM SQLite driver, real stores, repository, executor, limit-order manager and session; only network feeds, the clock and foreground signals are test doubles.

The live Binance contract check is skipped by default. Run it explicitly when you need to verify the public endpoints still match:

```bash
LIVE_BINANCE_TEST=true ./gradlew :sharedLogic:testAndroidHostTest --tests "*LiveBinanceContractTest"
```

The iOS driver integration test lives in `sharedLogic/src/iosTest` and requires macOS/Xcode.

## Code quality reports (report-only)

These tasks collect findings but do not fail the build yet.

```bash
./gradlew detekt
./gradlew :app:lintDebug
./gradlew :sharedLogic:koverHtmlReport
./gradlew :app:koverHtmlReportDebug
./gradlew koverHtmlReport
```

- detekt: `<module>/build/reports/detekt/`
- Android Lint: `app/build/reports/lint-results-debug.*`
- Kover HTML: `sharedLogic/build/reports/kover/html/index.html`, `app/build/reports/kover/htmlDebug/index.html`, merged in `build/reports/kover/html/index.html`
- Kover XML: `sharedLogic/build/reports/kover/report.xml`, `app/build/reports/kover/reportDebug.xml`, merged in `build/reports/kover/report.xml`

The merged Kover report excludes generated SQLDelight classes. iOS/native code is not measured by Kover.

Current line coverage: `sharedLogic` 81.7%, `app` 4.7%, merged 47.8%. No coverage gate is enabled.

The app uses only public Binance market-data endpoints and never submits real orders or requires credentials.
