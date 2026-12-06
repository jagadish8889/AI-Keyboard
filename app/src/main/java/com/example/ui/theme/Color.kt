package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Brand Palette — Obsidian Slate, Electric Cyan & Luminous Indigo
val ObsidianBg = Color(0xFF0A0F1E)
val ObsidianSurface = Color(0xFF11182C)
val ObsidianSurfaceElevated = Color(0xFF18223A)
val ObsidianSurfaceHigh = Color(0xFF212E4B)
val ObsidianBorder = Color(0xFF2B3B5E)

val ElectricCyan = Color(0xFF38BDF8)
val ElectricCyanDim = Color(0xFF0284C7)
val LuminousIndigo = Color(0xFF818CF8)
val DeepIndigo = Color(0xFF4F46E5)
val MintSignal = Color(0xFF34D399)
val AmberSpark = Color(0xFFFBBF24)
val CoralAlert = Color(0xFFF87171)
val RoseAccent = Color(0xFFF472B6)

val InkPrimaryDark = Color(0xFFF1F5F9)
val InkSecondaryDark = Color(0xFF94A3B8)
val InkMutedDark = Color(0xFF64748B)

// Light Theme Palette — Crisp Frost Studio
val FrostBg = Color(0xFFF4F7FC)
val FrostSurface = Color(0xFFFFFFFF)
val FrostSurfaceElevated = Color(0xFFEAF0FA)
val FrostSurfaceHigh = Color(0xFFDEE7F5)
val FrostBorder = Color(0xFFCBD5E1)

val DeepCyanLight = Color(0xFF0284C7)
val DeepIndigoLight = Color(0xFF4338CA)
val InkPrimaryLight = Color(0xFF0F172A)
val InkSecondaryLight = Color(0xFF475569)

// Keyboard Theme Presets
enum class KeyboardThemePreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val boardBg: Color,
    val toolbarBg: Color,
    val keyBg: Color,
    val keySpecialBg: Color,
    val keyText: Color,
    val keyBorder: Color,
    val aiAccentStart: Color,
    val aiAccentEnd: Color,
    val isDark: Boolean
) {
    OBSIDIAN_CYAN(
        id = "obsidian_cyan",
        displayName = "Obsidian Cyan",
        subtitle = "Tactile midnight slate with electric cyan AI glow",
        boardBg = Color(0xFF0B1120),
        toolbarBg = Color(0xFF111A2E),
        keyBg = Color(0xFF1C2742),
        keySpecialBg = Color(0xFF141E35),
        keyText = Color(0xFFF8FAFC),
        keyBorder = Color(0xFF2A3B61),
        aiAccentStart = Color(0xFF0EA5E9),
        aiAccentEnd = Color(0xFF6366F1),
        isDark = true
    ),
    MIDNIGHT_INDIGO(
        id = "midnight_indigo",
        displayName = "Midnight Indigo",
        subtitle = "Deep violet-indigo deck with luminous orchid accents",
        boardBg = Color(0xFF100E24),
        toolbarBg = Color(0xFF171433),
        keyBg = Color(0xFF24204A),
        keySpecialBg = Color(0xFF1A173B),
        keyText = Color(0xFFF5F3FF),
        keyBorder = Color(0xFF3B3573),
        aiAccentStart = Color(0xFF818CF8),
        aiAccentEnd = Color(0xFFEC4899),
        isDark = true
    ),
    EMERALD_CARBON(
        id = "emerald_carbon",
        displayName = "Emerald Carbon",
        subtitle = "Graphite mechanical feel with neon mint highlights",
        boardBg = Color(0xFF0B1412),
        toolbarBg = Color(0xFF101F1C),
        keyBg = Color(0xFF1A2E2A),
        keySpecialBg = Color(0xFF132421),
        keyText = Color(0xFFECFDF5),
        keyBorder = Color(0xFF264740),
        aiAccentStart = Color(0xFF10B981),
        aiAccentEnd = Color(0xFF06B6D4),
        isDark = true
    ),
    FROST_STUDIO(
        id = "frost_studio",
        displayName = "Frost Studio",
        subtitle = "Clean daylight ceramic keycaps with cobalt spark",
        boardBg = Color(0xFFE6ECF5),
        toolbarBg = Color(0xFFF1F5FB),
        keyBg = Color(0xFFFFFFFF),
        keySpecialBg = Color(0xFFD5DFEE),
        keyText = Color(0xFF0F172A),
        keyBorder = Color(0xFFCBD5E1),
        aiAccentStart = Color(0xFF0284C7),
        aiAccentEnd = Color(0xFF4F46E5),
        isDark = false
    );

    companion object {
        fun fromId(id: String): KeyboardThemePreset =
            entries.firstOrNull { it.id == id } ?: OBSIDIAN_CYAN
    }
}
