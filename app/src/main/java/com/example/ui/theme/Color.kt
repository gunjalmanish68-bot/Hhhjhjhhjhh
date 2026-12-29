package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Deep Obsidian Studio Palette
val ObsidianBg = Color(0xFF070B14)
val ObsidianSurface = Color(0xFF0C1220)
val ObsidianSurfaceElevated = Color(0xFF121A2C)
val ObsidianSurfaceHigh = Color(0xFF1A243B)
val ObsidianOutline = Color(0xFF26334F)
val ObsidianOutlineSoft = Color(0xFF1B263D)

// Brand & Semantic Accents
val ElectricCyan = Color(0xFF38BDF8)
val ElectricCyanGlow = Color(0xFF0EA5E9)
val ElectricIndigo = Color(0xFF818CF8)
val DeepIndigo = Color(0xFF4F46E5)
val SoftCoral = Color(0xFFFB7185)
val EmeraldLive = Color(0xFF34D399)
val AmberWarn = Color(0xFFFBBF24)
val SoftViolet = Color(0xFFA78BFA)
val CallRed = Color(0xFFEF4444)

// Text Colors (WCAG AA+ on dark obsidian)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val TextTertiary = Color(0xFF64748B)
val DarkOnAccent = Color(0xFF04101D)

// Light fallback tokens (kept clean for Material 3 completeness)
val LightBg = Color(0xFFF8FAFC)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF0F172A)

fun accentColorForToken(token: String): Color = when (token.uppercase()) {
    "CYAN" -> ElectricCyan
    "INDIGO" -> ElectricIndigo
    "CORAL" -> SoftCoral
    "EMERALD" -> EmeraldLive
    "AMBER" -> AmberWarn
    "VIOLET" -> SoftViolet
    else -> ElectricCyan
}
