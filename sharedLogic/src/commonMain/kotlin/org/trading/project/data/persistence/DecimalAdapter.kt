package org.trading.project.data.persistence

import app.cash.sqldelight.ColumnAdapter
import org.trading.project.domain.model.Decimal

class DecimalAdapter : ColumnAdapter<Decimal, String> {
    override fun decode(databaseValue: String): Decimal = Decimal.parse(databaseValue)
    override fun encode(value: Decimal): String = value.toPlainString()
}
