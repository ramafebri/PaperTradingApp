package org.trading.project.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val TradingBackground = Color(0xFF0B0E11)
val TradingSurface = Color(0xFF1E2329)
val BuyGreen = Color(0xFF0ECB81)
val SellRed = Color(0xFFF6465D)
val AccentYellow = Color(0xFFF0B90B)
val SecondaryText = Color(0xFF848E9C)

private val colors = darkColorScheme(
    primary = AccentYellow,
    background = TradingBackground,
    surface = TradingSurface,
    onBackground = Color.White,
    onSurface = Color.White,
    secondary = SecondaryText,
)

@Composable
fun PaperTradingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colors,
        typography = MaterialTheme.typography.copy(
            headlineLarge = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 32.sp),
            titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp),
            bodyLarge = TextStyle(fontSize = 16.sp),
        ),
        content = content,
    )
}
