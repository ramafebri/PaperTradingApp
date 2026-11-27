package org.trading.project.ui.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.common.DrawingContext
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.Position
import com.patrykandpatrick.vico.compose.common.component.TextComponent

// Compose can only represent finite layout dimensions up to 8191 px when the other
// dimension also needs many bits. 8191 px is far wider/taller than any axis label.
private const val MAX_SAFE_TEXT_DIMENSION_PX = 8_191

/**
 * Applies Vico's `TextComponent` robustness fix at the call site.
 *
 * Vico 3.3.1's `TextComponent.getTextLayoutResult()` receives
 * `Constraints.Infinity` (`Int.MAX_VALUE`) from the axis when a label's maximum
 * width is effectively unbounded, then subtracts its horizontal padding. The
 * result is `Int.MAX_VALUE - padding`, which is neither infinity nor a valid
 * finite Compose constraint, so `Constraints(...)` throws:
 *
 * `Can't represent a width of 2147483623 and height of 60 in Constraints`
 *
 * The upstream fix is to preserve `Constraints.Infinity` (or clamp to a
 * representable dimension) before subtracting padding. Since Vico is consumed as
 * a binary dependency, this drop-in component enforces the same invariant for
 * every axis label we hand to Vico.
 */
@Immutable
private class ClampedTextComponent(
    style: TextStyle,
) : TextComponent(
    textStyle = style,
    lineCount = 1,
    textOverflow = TextOverflow.Ellipsis,
    margins = Insets.Zero,
    padding = Insets(4.dp, 4.dp),
) {
    override fun draw(
        context: DrawingContext,
        text: CharSequence,
        x: Float,
        y: Float,
        horizontalPosition: Position.Horizontal,
        verticalPosition: Position.Vertical,
        maxWidth: Int,
        maxHeight: Int,
        rotationDegrees: Float,
    ) {
        super.draw(
            context = context,
            text = text,
            x = x,
            y = y,
            horizontalPosition = horizontalPosition,
            verticalPosition = verticalPosition,
            maxWidth = maxWidth.coerceIn(0, MAX_SAFE_TEXT_DIMENSION_PX),
            maxHeight = maxHeight.coerceIn(0, MAX_SAFE_TEXT_DIMENSION_PX),
            rotationDegrees = rotationDegrees,
        )
    }
}

@Composable
internal fun rememberClampedAxisLabel(style: TextStyle): TextComponent =
    remember(style) { ClampedTextComponent(style) }
