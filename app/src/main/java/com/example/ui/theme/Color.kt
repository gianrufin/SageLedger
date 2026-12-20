package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.data.model.AccentThemePalette

// Light Mode Palette (Matched to Reference Screenshot: Crisp Porcelain + Charcoal Hero Card)
val AppLightCanvas = Color(0xFFF5F6F8)
val AppLightSurface = Color(0xFFFFFFFF)
val AppLightIconWell = Color(0xFFF1F3F6)
val AppLightSurfaceTrack = Color(0xFFE5E7EB)
val AppLightInkPrimary = Color(0xFF111827)
val AppLightInkMuted = Color(0xFF6B7280)
val AppLightHairline = Color(0xFFE8EBEF)
val AppLightButtonBg = Color(0xFF181C20)

// Signature Hero Card Palette (Charcoal Slate from Reference Screenshot)
val HeroCharcoalBg = Color(0xFF1F2429)
val HeroCharcoalBgDark = Color(0xFF222830)
val HeroCharcoalChip = Color(0xFF2D333B)
val HeroCharcoalBorder = Color(0xFF2E353E)
val HeroCharcoalTrack = Color(0xFF333942)
val HeroCharcoalInk = Color(0xFFFFFFFF)
val HeroCharcoalMuted = Color(0xFF9CA3AF)

// Dark Mode Palette (Consistent Charcoal Companion)
val AppDarkCanvas = Color(0xFF111315)
val AppDarkSurface = Color(0xFF1B1F24)
val AppDarkIconWell = Color(0xFF252A31)
val AppDarkSurfaceTrack = Color(0xFF2C323B)
val AppDarkHighest = Color(0xFF363D48)
val AppDarkInkPrimary = Color(0xFFF9FAFB)
val AppDarkInkMuted = Color(0xFF9CA3AF)
val AppDarkHairline = Color(0xFF2A3038)

// Crisp Semantic Accents (Always preserved independently of decorative theme color)
val EmeraldAccent = Color(0xFF16A34A)
val EmeraldVibrant = Color(0xFF22C55E)
val EmeraldContainerLight = Color(0xFFDCFCE7)
val EmeraldOnContainerLight = Color(0xFF14532D)

val EmeraldContainerDark = Color(0xFF143524)
val EmeraldOnContainerDark = Color(0xFFBBF7D0)

val SkyCobaltLight = Color(0xFF0284C7)
val SkyContainerLight = Color(0xFFE0F2FE)
val SkyOnContainerLight = Color(0xFF0C4A6E)

val SkyCobaltDark = Color(0xFF38BDF8)
val SkyContainerDark = Color(0xFF112C3F)
val SkyOnContainerDark = Color(0xFFBAE6FD)

val CoralAlertLight = Color(0xFFE11D48)
val CoralContainerLight = Color(0xFFFFE4E6)
val CoralOnContainerLight = Color(0xFF881337)

val CoralAlertDark = Color(0xFFFB7185)
val CoralContainerDark = Color(0xFF3D1722)
val CoralOnContainerDark = Color(0xFFFFD6DD)

val GaugeEmerald = Color(0xFF22C55E)
val GaugeLime = Color(0xFF84CC16)
val GaugeAmber = Color(0xFFEAB308)

// Category Spectrum (Clean editorial tones)
val CatFoodColor = Color(0xFFF97316)          // Warm Orange
val CatGroceriesColor = Color(0xFF0EA5E9)     // Crisp Sky
val CatTransportColor = Color(0xFF22C55E)     // Signal Emerald
val CatConvenienceColor = Color(0xFF14B8A6)   // Clean Teal
val CatEntertainmentColor = Color(0xFF8B5CF6) // Vivid Violet
val CatPetsColor = Color(0xFF10B981)          // Meadow Mint
val CatHealthColor = Color(0xFFEF4444)        // Coral Red
val CatSubscriptionsColor = Color(0xFF3B82F6) // Cobalt Blue
val CatPersonalCareColor = Color(0xFFF43F5E)  // Blush Rose
val CatEducationColor = Color(0xFF06B6D4)     // Cyan Slate
val CatGiftsColor = Color(0xFFD946EF)         // Fuchsia Berry
val CatGadgetsColor = Color(0xFF6366F1)       // Slate Indigo
val CatUtilitiesColor = Color(0xFFEAB308)     // Warm Amber
val CatShoppingColor = Color(0xFFEC4899)      // Clean Rose
val CatOtherColor = Color(0xFF64748B)         // Neutral Slate

val CustomCategoryColorPaletteHex: List<String> = listOf(
    "#F97316", // Warm Orange
    "#0EA5E9", // Crisp Sky
    "#22C55E", // Signal Emerald
    "#14B8A6", // Clean Teal
    "#8B5CF6", // Vivid Violet
    "#10B981", // Meadow Mint
    "#EF4444", // Coral Red
    "#3B82F6", // Cobalt Blue
    "#F43F5E", // Blush Rose
    "#06B6D4", // Cyan Slate
    "#D946EF", // Fuchsia Berry
    "#6366F1", // Slate Indigo
    "#EAB308", // Warm Amber
    "#EC4899", // Clean Rose
    "#64748B"  // Neutral Slate
)

data class AccentPaletteSpec(
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
    val heroGaugeGradient: List<Color>,
    val heroChipHighlight: Color
)

fun AccentThemePalette.spec(): AccentPaletteSpec = when (this) {
    AccentThemePalette.SAGE_EMERALD -> AccentPaletteSpec(
        lightPrimary = EmeraldAccent,
        lightOnPrimary = Color.White,
        lightContainer = EmeraldContainerLight,
        lightOnContainer = EmeraldOnContainerLight,
        darkPrimary = EmeraldVibrant,
        darkOnPrimary = Color(0xFF052E16),
        darkContainer = EmeraldContainerDark,
        darkOnContainer = EmeraldOnContainerDark,
        heroGaugeGradient = listOf(GaugeEmerald, GaugeLime, GaugeAmber, GaugeEmerald),
        heroChipHighlight = Color(0xFF86EFAC)
    )
    AccentThemePalette.OCEAN_COBALT -> AccentPaletteSpec(
        lightPrimary = SkyCobaltLight,
        lightOnPrimary = Color.White,
        lightContainer = SkyContainerLight,
        lightOnContainer = SkyOnContainerLight,
        darkPrimary = SkyCobaltDark,
        darkOnPrimary = Color(0xFF052033),
        darkContainer = SkyContainerDark,
        darkOnContainer = SkyOnContainerDark,
        heroGaugeGradient = listOf(Color(0xFF0EA5E9), Color(0xFF38BDF8), Color(0xFF2DD4BF), Color(0xFF0EA5E9)),
        heroChipHighlight = Color(0xFF7DD3FC)
    )
    AccentThemePalette.DEEP_TEAL -> AccentPaletteSpec(
        lightPrimary = Color(0xFF0D9488),
        lightOnPrimary = Color.White,
        lightContainer = Color(0xFFCCFBF1),
        lightOnContainer = Color(0xFF134E4A),
        darkPrimary = Color(0xFF2DD4BF),
        darkOnPrimary = Color(0xFF042F2E),
        darkContainer = Color(0xFF133633),
        darkOnContainer = Color(0xFF99F6E4),
        heroGaugeGradient = listOf(Color(0xFF14B8A6), Color(0xFF2DD4BF), Color(0xFF34D399), Color(0xFF14B8A6)),
        heroChipHighlight = Color(0xFF5EEAD4)
    )
    AccentThemePalette.SLATE_INDIGO -> AccentPaletteSpec(
        lightPrimary = Color(0xFF4F46E5),
        lightOnPrimary = Color.White,
        lightContainer = Color(0xFFE0E7FF),
        lightOnContainer = Color(0xFF312E81),
        darkPrimary = Color(0xFF818CF8),
        darkOnPrimary = Color(0xFF1E1B4B),
        darkContainer = Color(0xFF1E2144),
        darkOnContainer = Color(0xFFC7D2FE),
        heroGaugeGradient = listOf(Color(0xFF6366F1), Color(0xFF818CF8), Color(0xFF38BDF8), Color(0xFF6366F1)),
        heroChipHighlight = Color(0xFFA5B4FC)
    )
    AccentThemePalette.WARM_TERRACOTTA -> AccentPaletteSpec(
        lightPrimary = Color(0xFFC2410C),
        lightOnPrimary = Color.White,
        lightContainer = Color(0xFFFFEDD5),
        lightOnContainer = Color(0xFF7C2D12),
        darkPrimary = Color(0xFFFB923C),
        darkOnPrimary = Color(0xFF431407),
        darkContainer = Color(0xFF3D1F12),
        darkOnContainer = Color(0xFFFED7AA),
        heroGaugeGradient = listOf(Color(0xFFF97316), Color(0xFFFB923C), Color(0xFFFBBF24), Color(0xFFF97316)),
        heroChipHighlight = Color(0xFFFDBA74)
    )
}
