package org.trading.project.session

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.trading.project.domain.math.WalletTransition
import org.trading.project.domain.model.OrderRequest
import org.trading.project.domain.model.Trade
import org.trading.project.domain.port.WallClock
import org.trading.project.domain.port.WalletStore

class OrderExecutor(
    private val walletStore: WalletStore,
    private val eligibility: ExecutionEligibility,
    private val clock: WallClock,
) {
    private val submissions = Mutex()

    suspend fun execute(request: OrderRequest): Result<Trade> = submissions.withLock {
        runCatching {
            val snapshot = eligibility.capture() ?: error("A fresh live price is required")
            val wallet = walletStore.wallet() ?: error("Wallet is unavailable")
            val transition = WalletTransition.create(wallet, request, snapshot, clock.now())
            walletStore.commit(transition)
        }
    }
}
