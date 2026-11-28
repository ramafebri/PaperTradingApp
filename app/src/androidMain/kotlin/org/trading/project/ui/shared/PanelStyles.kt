package org.trading.project.ui.shared

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/**
 * Row metrics shared by the order-book and trade-tape panels. Both render the same number of
 * rows with the same text size and padding, so switching tabs cannot change the page height.
 */
internal const val QUANTITY_COLUMN_WEIGHT = 0.27f
internal const val PRICE_COLUMN_WEIGHT = 0.23f
internal val QUANTITY_STYLE = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum")
internal val PRICE_STYLE = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum")
internal val HEADER_STYLE = TextStyle(fontSize = 10.sp, fontFeatureSettings = "tnum")
