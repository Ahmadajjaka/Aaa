package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand & Daylight Hardware Store Palette (Navy + Emerald + Amber)
val IndigoPrimary = Color(0xFF1A334D)
val IndigoPrimaryDark = Color(0xFF93C5FD)
val IndigoContainerLight = Color(0xFFE1ECF4)
val IndigoContainerDark = Color(0xFF1E3A8A)

val IndustrialOrange = Color(0xFFF57C00)
val IndustrialOrangeDark = Color(0xFFFB923C)
val OrangeContainerLight = Color(0xFFFFF3E0)
val OrangeContainerDark = Color(0xFF7C2D12)

val SlateTeal = Color(0xFF2E9E5B)
val SlateTealDark = Color(0xFF5EEAD4)

val LimeActionGreen = Color(0xFF82C341)
val ForestActionGreen = Color(0xFF2B8A44)
val AmberActionOrange = Color(0xFFF59E0B)
val MintBannerBg = Color(0xFFE7F4EC)

val SurfaceLight = Color(0xFFF3F6F5)
val SurfaceContainerLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFE7EFEC)
val OnSurfaceLight = Color(0xFF142433)
val OnSurfaceVariantLight = Color(0xFF526373)
val OutlineLight = Color(0xFFD6E0DD)

val SurfaceDark = Color(0xFF0B1120)
val SurfaceContainerDark = Color(0xFF111827)
val SurfaceVariantDark = Color(0xFF1E293B)
val OnSurfaceDark = Color(0xFFF1F5F9)
val OnSurfaceVariantDark = Color(0xFF94A3B8)
val OutlineDark = Color(0xFF334155)

// Financial Semantic Colors
val ProfitGreenLight = Color(0xFF2E9E5B)
val ProfitGreenContainerLight = Color(0xFFE5F6EC)
val ProfitGreenDark = Color(0xFF4ADE80)
val ProfitGreenContainerDark = Color(0xFF14532D)

val LossRedLight = Color(0xFFC53030)
val LossRedContainerLight = Color(0xFFFDE8E8)
val LossRedDark = Color(0xFFF87171)
val LossRedContainerDark = Color(0xFF7F1D1D)

val WarningAmberLight = Color(0xFFD97706)
val WarningAmberContainerLight = Color(0xFFFEF3C7)
val WarningAmberDark = Color(0xFFFBBF24)
val WarningAmberContainerDark = Color(0xFF78350F)

@Immutable
data class MamoExtendedColors(
    val profit: Color,
    val profitContainer: Color,
    val loss: Color,
    val lossContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val brandIndigo: Color,
    val brandOrange: Color,
    val cardBorder: Color,
    val limeGreen: Color,
    val forestGreen: Color,
    val amberTile: Color,
    val mintBanner: Color
)

val LightExtendedColors = MamoExtendedColors(
    profit = ProfitGreenLight,
    profitContainer = ProfitGreenContainerLight,
    loss = LossRedLight,
    lossContainer = LossRedContainerLight,
    warning = WarningAmberLight,
    warningContainer = WarningAmberContainerLight,
    brandIndigo = IndigoPrimary,
    brandOrange = IndustrialOrange,
    cardBorder = OutlineLight,
    limeGreen = LimeActionGreen,
    forestGreen = ForestActionGreen,
    amberTile = AmberActionOrange,
    mintBanner = MintBannerBg
)

val DarkExtendedColors = MamoExtendedColors(
    profit = ProfitGreenDark,
    profitContainer = ProfitGreenContainerDark,
    loss = LossRedDark,
    lossContainer = LossRedContainerDark,
    warning = WarningAmberDark,
    warningContainer = WarningAmberContainerDark,
    brandIndigo = IndigoPrimaryDark,
    brandOrange = IndustrialOrangeDark,
    cardBorder = OutlineDark,
    limeGreen = Color(0xFF65A30D),
    forestGreen = Color(0xFF15803D),
    amberTile = Color(0xFFD97706),
    mintBanner = Color(0xFF132A1E)
)

val LocalMamoColors = staticCompositionLocalOf { LightExtendedColors }
