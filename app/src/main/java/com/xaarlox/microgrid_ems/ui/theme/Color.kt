package com.xaarlox.microgrid_ems.ui.theme

import androidx.compose.ui.graphics.Color

// Light scheme palette
val GreenPrimaryLight = Color(0xFF2E7D32)
val GreenPrimaryContainerLight = Color(0xFFB8F0B4)
val GreenOnPrimaryContainerLight = Color(0xFF002204)
val AmberSecondaryLight = Color(0xFF8A6100)
val AmberSecondaryContainerLight = Color(0xFFFFDEA6)
val AmberOnSecondaryContainerLight = Color(0xFF2B1D00)
val BlueTertiaryLight = Color(0xFF00658E)
val BlueTertiaryContainerLight = Color(0xFFC7E7FF)
val BlueOnTertiaryContainerLight = Color(0xFF001E2E)
val BackgroundLight = Color(0xFFF7FBF2)
val SurfaceVariantLight = Color(0xFFDEE5D8)
val ErrorLight = Color(0xFFBA1A1A)

// Dark scheme palette
val GreenPrimaryDark = Color(0xFF9CD49A)
val GreenOnPrimaryDark = Color(0xFF00390C)
val GreenPrimaryContainerDark = Color(0xFF15531C)
val AmberSecondaryDark = Color(0xFFF7BD48)
val AmberOnSecondaryDark = Color(0xFF482F00)
val AmberSecondaryContainerDark = Color(0xFF684700)
val BlueTertiaryDark = Color(0xFF85CFFF)
val BlueOnTertiaryDark = Color(0xFF00344C)
val BlueTertiaryContainerDark = Color(0xFF004C6C)
val BackgroundDark = Color(0xFF101510)
val SurfaceVariantDark = Color(0xFF424940)
val ErrorDark = Color(0xFFFFB4AB)

// Semantic energy-flow colors (shared by both themes)
object EnergyColors {
    val Solar = Color(0xFFF9A825)
    val Wind = Color(0xFF0288D1)
    val Battery = Color(0xFF7B1FA2)
    val Load = Color(0xFFD84315)
    val Grid = Color(0xFF546E7A)
    val Ok = Color(0xFF2E7D32)
    val Warning = Color(0xFFEF6C00)
    val Critical = Color(0xFFC62828)
    val Info = Color(0xFF1565C0)
}