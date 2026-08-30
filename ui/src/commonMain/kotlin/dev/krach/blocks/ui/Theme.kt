package dev.krach.blocks.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.krach.blocks.model.Category

/** Colours that are not part of the Material scheme: the canvas, the blocks and the console. */
object KrachColors {
    val canvasLight = Color(0xFFF3F4F6)
    val canvasDark = Color(0xFF1B1D22)
    val gridLight = Color(0x14000000)
    val gridDark = Color(0x18FFFFFF)
    val consoleBackground = Color(0xFF14161A)
    val consoleText = Color(0xFFE6E8EB)
    val consoleError = Color(0xFFFF8A80)
    val consolePrompt = Color(0xFF8AB4F8)
    val consoleIncoming = Color(0xFF81C784)
    val slotFill = Color(0xFFFFFFFF)
    val blockText = Color(0xFFFFFFFF)
    val fieldText = Color(0xFF1F2328)
    val highlight = Color(0xFFFFF176)
    val errorOutline = Color(0xFFD32F2F)

    fun forCategory(category: Category): Color = Color(category.colorArgb.toInt())

    /** A darker version of a block colour, used for its outline and for empty slots. */
    fun shade(color: Color, factor: Float = 0.78f): Color =
        Color(
            red = color.red * factor,
            green = color.green * factor,
            blue = color.blue * factor,
            alpha = color.alpha,
        )
}

/** Text styles used inside blocks. Kept here so layout and drawing cannot drift apart. */
object BlockTextStyles {
    val label = TextStyle(
        color = KrachColors.blockText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.SansSerif,
    )
    val field = TextStyle(
        color = KrachColors.fieldText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.SansSerif,
    )
}

private val LightScheme = lightColorScheme(
    primary = Color(0xFF4C6FFF),
    onPrimary = Color.White,
    secondary = Color(0xFF5B6472),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14161A),
    surfaceVariant = Color(0xFFE8EAEE),
    onSurfaceVariant = Color(0xFF3C4149),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF14161A),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8FA6FF),
    onPrimary = Color(0xFF10131A),
    secondary = Color(0xFFB4BCC9),
    surface = Color(0xFF23262C),
    onSurface = Color(0xFFE6E8EB),
    surfaceVariant = Color(0xFF2E3239),
    onSurfaceVariant = Color(0xFFC3C8D0),
    background = Color(0xFF16181C),
    onBackground = Color(0xFFE6E8EB),
)

@Composable
fun KrachTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = Typography(),
        content = content,
    )
}
