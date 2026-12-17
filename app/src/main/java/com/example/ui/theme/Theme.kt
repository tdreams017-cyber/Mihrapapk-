package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.LocalStudioText
import com.example.core.StudioText

private val MihrabDarkColorScheme = darkColorScheme(
    primary = GoldAntique,
    onPrimary = ObsidianBlack,
    primaryContainer = EmeraldDeep,
    onPrimaryContainer = GoldBright,
    secondary = EmeraldBright,
    onSecondary = ObsidianBlack,
    secondaryContainer = StudioSurfaceElevated,
    onSecondaryContainer = IvoryText,
    tertiary = EmeraldGlow,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = IvoryText,
    surface = StudioCharcoal,
    onSurface = IvoryText,
    surfaceVariant = StudioSurface,
    onSurfaceVariant = SageMuted,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = StudioCharcoal,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceElevated,
    outline = StudioBorder,
    outlineVariant = GoldMuted,
    error = CrimsonAlert,
    onError = Color.White
)

private val MihrabLightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EDE4),
    onPrimaryContainer = EmeraldDeep,
    secondary = GoldAntique,
    onSecondary = ObsidianBlack,
    secondaryContainer = Color(0xFFF6EED4),
    onSecondaryContainer = ObsidianInk,
    background = ParchmentLight,
    onBackground = ObsidianInk,
    surface = ParchmentCard,
    onSurface = ObsidianInk,
    surfaceVariant = Color(0xFFE7ECE9),
    onSurfaceVariant = Color(0xFF42544D),
    outline = Color(0xFFC2CEC9),
    error = CrimsonAlert,
    onError = Color.White
)

val MihrabShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MihrabStudioTheme(
    language: AppLanguage = AppLanguage.ARABIC,
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MihrabDarkColorScheme else MihrabLightColorScheme
    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val studioText = StudioText(isArabic = language == AppLanguage.ARABIC)

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalStudioText provides studioText
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildStudioTypography(isArabic = language == AppLanguage.ARABIC),
            shapes = MihrabShapes,
            content = content
        )
    }
}
