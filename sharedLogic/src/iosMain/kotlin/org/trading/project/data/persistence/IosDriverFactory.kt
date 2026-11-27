package org.trading.project.data.persistence

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver

fun createIosDriver(): SqlDriver = NativeSqliteDriver(
    schema = PaperTradingDatabase.Schema,
    name = "paper_trading.db",
)
