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
    val Navy = Color(0xFF0F172A)
    val NavyLight = Color(0xFF1E293B)
    val Indigo = Color(0xFF4F46E5)
    val IndigoDark = Color(0xFF3730A3)
    val IndigoSoft = Color(0xFFEEF2FF)
    val Mint = Color(0xFF10B981)
    val MintDark = Color(0xFF047857)
    val MintSoft = Color(0xFFECFDF5)
    val Background = Color(0xFFF8FAFC)
    val Surface = Color(0xFFFFFFFF)
    val Ink = Color(0xFF0F172A)
    val Muted = Color(0xFF64748B)
    val Border = Color(0xFFE2E8F0)
    val Danger = Color(0xFFDC2626)
    val DangerSoft = Color(0xFFFEF2F2)
    val Warning = Color(0xFFD97706)
    val WarningSoft = Color(0xFFFFFBEB)
}

private val LightScheme = lightColorScheme(
    primary = RelayColors.Indigo,
    onPrimary = Color.White,
    primaryContainer = RelayColors.IndigoSoft,
    onPrimaryContainer = RelayColors.IndigoDark,
    secondary = RelayColors.Mint,
    onSecondary = Color.White,
    secondaryContainer = RelayColors.MintSoft,
    onSecondaryContainer = RelayColors.MintDark,
    background = RelayColors.Background,
    onBackground = RelayColors.Ink,
    surface = RelayColors.Surface,
    onSurface = RelayColors.Ink,
    surfaceVariant = Color(0xFFF1F5F9),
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
    headlineMedium = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, color = RelayColors.Ink),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, color = RelayColors.Ink),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = RelayColors.Ink),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = RelayColors.Ink),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = RelayColors.Ink),
    bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp, color = RelayColors.Muted),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, color = RelayColors.Muted),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
)

fun intentColors(intent: IntentType): Pair<Color, Color> = when (intent) {
    IntentType.DELIVERY -> Color(0xFFEFF6FF) to Color(0xFF1D4ED8)
    IntentType.SPAM -> RelayColors.DangerSoft to Color(0xFFB91C1C)
    IntentType.MARKETING -> RelayColors.WarningSoft to Color(0xFFB45309)
    IntentType.MEDICAL -> RelayColors.IndigoSoft to RelayColors.IndigoDark
    IntentType.BANK -> Color(0xFFF5F3FF) to Color(0xFF6D28D9)
    IntentType.PERSONAL -> RelayColors.MintSoft to RelayColors.MintDark
    IntentType.BUSINESS -> Color(0xFFF1F5F9) to Color(0xFF334155)
    IntentType.UNKNOWN -> Color(0xFFF1F5F9) to RelayColors.Muted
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
