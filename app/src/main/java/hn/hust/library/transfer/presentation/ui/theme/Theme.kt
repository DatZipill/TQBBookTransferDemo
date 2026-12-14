package hn.hust.library.transfer.presentation.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val HustRed = Color(0xFFB71C1C)
val HustRedDark = Color(0xFF8E0000)
val HustRedSoft = Color(0xFFFFEBEE)
val LibrarianNavy = Color(0xFF1E293B)
val SurfaceGray = Color(0xFFF5F7FA)
val CardBorder = Color(0xFFE2E8F0)
val TextPrimary = Color(0xFF0F172A)
val TextSecondary = Color(0xFF475569)

val StatusPendingFg = Color(0xFFC2410C)
val StatusPendingBg = Color(0xFFFFF7ED)
val StatusCompletedFg = Color(0xFF15803D)
val StatusCompletedBg = Color(0xFFF0FDF4)
val StatusRejectedFg = Color(0xFFB91C1C)
val StatusRejectedBg = Color(0xFFFEF2F2)
val StatusExpiredFg = Color(0xFF475569)
val StatusExpiredBg = Color(0xFFF1F5F9)
val StatusCancelledFg = Color(0xFF334155)
val StatusCancelledBg = Color(0xFFE2E8F0)

private val TqbLightColorScheme = lightColorScheme(
    primary = HustRed,
    onPrimary = Color.White,
    primaryContainer = HustRedSoft,
    onPrimaryContainer = HustRedDark,
    secondary = LibrarianNavy,
    onSecondary = Color.White,
    background = SurfaceGray,
    onBackground = TextPrimary,
    surface = Color.White,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = TextSecondary,
    outline = CardBorder
)

private val TqbTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = TextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = TextSecondary),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun TqbTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TqbLightColorScheme,
        typography = TqbTypography,
        content = content
    )
}
