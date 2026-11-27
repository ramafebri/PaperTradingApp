package org.trading.project.data.persistence

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

fun createAndroidDriver(context: Context): SqlDriver = AndroidSqliteDriver(
    schema = PaperTradingDatabase.Schema,
    context = context,
    name = "paper_trading.db",
    callback = ForeignKeyCallback(PaperTradingDatabase.Schema),
)

private class ForeignKeyCallback(
    schema: SqlSchema<QueryResult.Value<Unit>>,
) : AndroidSqliteDriver.Callback(schema) {
    override fun onConfigure(db: SupportSQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }
}
