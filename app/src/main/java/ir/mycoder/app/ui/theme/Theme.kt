package ir.mycoder.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

private val Accent = Color(0xFFFF7A1A)
private val Bg = Color(0xFF0A0A0A)
private val Surface = Color(0xFF151515)
private val Text = Color(0xFFF2F2F2)
private val Muted = Color(0xFF9A9A9A)

private val dark = darkColorScheme(
    primary = Accent,
    onPrimary = Color.Black,
    secondary = Color(0xFF4FA3FF),
    background = Bg,
    onBackground = Text,
    surface = Surface,
    onSurface = Text,
    surfaceVariant = Color(0xFF1E1E1E),
    onSurfaceVariant = Muted,
)

private val light = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
)

private val mono = FontFamily.Monospace

private val typography = Typography(
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontSize = 11.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontSize = 16.sp),
)

@Composable
fun MyCoderTheme(useDark: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (useDark) dark else light,
        typography = typography,
        content = content,
    )
}

object Mono {
    val font = mono
}
