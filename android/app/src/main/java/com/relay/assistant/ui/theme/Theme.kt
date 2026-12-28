package com.relay.assistant.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.relay.assistant.data.model.IntentType

object RelayColors {
    val Indigo = Color(0xFF3B2FD9)
    val IndigoDark = Color(0xFF281FA6)
    val IndigoSoft = Color(0xFFECEBFC)
    val Mint = Color(0xFF2EE6A6)
    val MintDark = Color(0xFF0E9F6E)
    val MintSoft = Color(0xFFE3FBF2)
    val Background = Color(0xFFF6F7FB)
    val Surface = Color(0xFFFFFFFF)
    val Ink = Color(0xFF141624)
    val Muted = Color(0xFF6B7280)
    val Border = Color(0xFFE5E7EB)
    val Danger = Color(0xFFEF4444)
    val DangerSoft = Color(0xFFFEE2E2)
    val Warning = Color(0xFFF59E0B)
    val WarningSoft = Color(0xFFFEF3C7)
}

private val LightScheme = lightColorScheme(
    primary = RelayColors.Indigo,
    onPrimary = Color.White,
    primaryContainer = RelayColors.IndigoSoft,
    onPrimaryContainer = RelayColors.IndigoDark,
    secondary = RelayColors.Mint,
    onSecondary = RelayColors.Ink,
    secondaryContainer = RelayColors.MintSoft,
    onSecondaryContainer = RelayColors.MintDark,
    background = RelayColors.Background,
    onBackground = RelayColors.Ink,
    surface = RelayColors.Surface,
    onSurface = RelayColors.Ink,
    surfaceVariant = Color(0xFFF0F2F8),
    onSurfaceVariant = RelayColors.Muted,
    outline = RelayColors.Border,
    error = RelayColors.Danger
)

private val RelayShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

private val RelayTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = RelayColors.Ink),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = RelayColors.Ink),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = RelayColors.Ink),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = RelayColors.Ink),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = RelayColors.Muted),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
)

fun intentColors(intent: IntentType): Pair<Color, Color> = when (intent) {
    IntentType.DELIVERY -> Color(0xFFE0F2FE) to Color(0xFF0369A1)
    IntentType.SPAM -> RelayColors.DangerSoft to Color(0xFFB91C1C)
    IntentType.MARKETING -> Color(0xFFFEF3C7) to Color(0xFFD97706)
    IntentType.MEDICAL -> RelayColors.IndigoSoft to RelayColors.Indigo
    IntentType.BANK -> RelayColors.WarningSoft to Color(0xFFB45309)
    IntentType.PERSONAL -> RelayColors.MintSoft to RelayColors.MintDark
    IntentType.BUSINESS -> Color(0xFFF3E8FF) to Color(0xFF7E22CE)
    IntentType.UNKNOWN -> Color(0xFFF3F4F6) to RelayColors.Muted
}

@Composable
fun RelayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightScheme,
        shapes = RelayShapes,
        typography = RelayTypography,
        content = content
    )
}
