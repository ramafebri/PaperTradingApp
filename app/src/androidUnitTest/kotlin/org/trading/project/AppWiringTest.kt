package org.trading.project

import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.trading.project.data.persistence.PaperTradingDatabase
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.data.persistence.createAndroidDriver
import org.trading.project.data.persistence.createDatabase
import org.trading.project.di.appModule
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.port.WalletStore
import org.trading.project.session.TradingSessionStore

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = PaperTradingApplication::class)
class AppWiringTest {

    private lateinit var application: PaperTradingApplication

    @Before
    fun setUp() {
        stopKoin()
        application = ApplicationProvider.getApplicationContext()
        startKoin {
            androidContext(application)
            modules(appModule(application))
        }
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun koinGraphResolvesAndAndroidDatabasePersistsAndEnforcesForeignKeys() = runBlocking {
        val koin = GlobalContext.get()
        val session = koin.get<TradingSessionStore>()
        assertNotNull(session)

        val walletStore = koin.get<WalletStore>()
        val database = koin.get<PaperTradingDatabase>()
        val now = Instant.fromEpochMilliseconds(1_700_000_000_000)
        walletStore.initialize(now)

        // A candle row has a foreign key to candle_cache, so orphan rows must fail.
        val foreignKeyFailure = runCatching {
            database.candleQueries.upsertCandle(
                symbol = "BTCUSDT",
                interval_code = "1m",
                open_time_epoch_ms = 60_000,
                close_time_epoch_ms = 119_999,
                open_price = Decimal.parse("50000"),
                high_price = Decimal.parse("50100"),
                low_price = Decimal.parse("49900"),
                close_price = Decimal.parse("50050"),
                base_asset_volume = Decimal.ONE,
            )
        }.exceptionOrNull()
        assertNotNull(foreignKeyFailure, "Foreign keys must be enabled on the Android driver")

        // Reopen the same file through a second real Android driver.
        val secondDriver = createAndroidDriver(application)
        try {
            val reopened = createDatabase(secondDriver)
            val wallet = SqlDelightWalletStore(reopened).wallet()
            assertNotNull(wallet)
            assertEquals(0, wallet.usdBalance.compareTo(Decimal.fromLong(10_000)))
        } finally {
            secondDriver.close()
        }
    }
}
