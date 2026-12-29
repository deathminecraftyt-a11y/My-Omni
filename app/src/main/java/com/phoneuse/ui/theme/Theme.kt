package com.phoneuse.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.phoneuse.app.ThemeMode

/** Design tokens for the light and dark themes. */
@Immutable
data class PuColors(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val line: Color,
    val lineSoft: Color,
    val inputBorder: Color,
    val text: Color,
    val textSub: Color,
    /** Secondary body text (step lines, card bodies). */
    val text2: Color,
    val bubble: Color,
    /** The user's own words in the conversation. */
    val userBubble: Color,
    val onUserBubble: Color,
    /** What the agent says, on [bg]. */
    val agentBubble: Color,
    /** Fill of primary buttons, send/stop and switches: the Quantum royal blue. */
    val primary: Color,
    val onPrimary: Color,
    /**
     * Highlights (selected states, links, the agent's orb). Quantum royal glass: royal blue accents on translucent
     * blue-tinted surfaces, with specular borders.
     */
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerBorder: Color,
    val money: Color,
    val moneySoft: Color,
    val moneyBorder: Color,
    val secure: Color,
    val secureSoft: Color,
    val secureBorder: Color,
    val success: Color,
    val successSoft: Color,
    /** Sunken boxes inside cards (file lists, quoted content). */
    val sunken: Color,
    val chip: Color,
    val segmentBg: Color,
    val segmentOn: Color,
    val switchOff: Color,
    val radioOff: Color,
    val scrim: Color,
    val glow: Color,
    val agentDot: Color,
    val liveBg: Color,
    val liveBorder: Color,
    val liveText: Color,
    /** Memory: used-memory chips, the "기억했어요" line. */
    val memory: Color,
    val memorySoft: Color,
    val memoryText: Color,
    /** Background of a memory the app is not sure about ("맞나요?"). */
    val guessBg: Color,
    /** The soft light behind the agent on the home and voice screens: the Quantum background tint. */
    val skyTop: Color,
    val skyMid: Color,
)

val LightPu = PuColors(
    dark = false,
    bg = Color(0xFFF1F5FC),
    surface = Color(0xB8FFFFFF),
    line = Color(0xB8DCE6F5),
    lineSoft = Color(0xB8E8EFFC),
    inputBorder = Color(0xB8C7D7F2),
    text = Color(0xFF0F172A),
    textSub = Color(0xFF475569),
    text2 = Color(0xFF334155),
    bubble = Color(0x99E8EFFC),
    userBubble = Color(0xFF1D4ED8),
    onUserBubble = Color(0xFFFFFFFF),
    agentBubble = Color(0x99E8EFFC),
    primary = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFF1D4ED8),
    onAccent = Color(0xFFFFFFFF),
    accentText = Color(0xFF1E40AF),
    accentSoft = Color(0x99E8EFFC),
    accentBorder = Color(0xB8C7D7F2),
    danger = Color(0xFFD6292F),
    dangerSoft = Color(0xFFFDECEC),
    dangerBorder = Color(0xFFF6CDCE),
    money = Color(0xFF0B7350),
    moneySoft = Color(0xFFE2F4EC),
    moneyBorder = Color(0xFFBFE4D3),
    secure = Color(0xFF1D4ED8),
    secureSoft = Color(0x99E8EFFC),
    secureBorder = Color(0xB8C7D7F2),
    success = Color(0xFF0B8457),
    successSoft = Color(0xFFE2F4EC),
    sunken = Color(0x8FEEF2FB),
    chip = Color(0x8FE8EFFC),
    segmentBg = Color(0x8FE2EAF8),
    segmentOn = Color(0xD9FFFFFF),
    switchOff = Color(0xFFA9BCDD),
    radioOff = Color(0xFF7C93BC),
    scrim = Color(0x5C0B1222),
    glow = Color(0xFF1D4ED8),
    agentDot = Color(0xFF1D4ED8),
    liveBg = Color(0x99E8EFFC),
    liveBorder = Color(0xB8C7D7F2),
    liveText = Color(0xFF1E40AF),
    memory = Color(0xFFA34617),
    memorySoft = Color(0xFFFFF1E7),
    memoryText = Color(0xFF4A3428),
    guessBg = Color(0xFFFFF6E3),
    skyTop = Color(0xFFF1F5FC),
    skyMid = Color(0xFFF1F5FC),
)

val DarkPu = PuColors(
    dark = true,
    bg = Color(0xFF060A14),
    surface = Color(0xB80B1222),
    line = Color(0x9924365E),
    lineSoft = Color(0x991B2A4A),
    inputBorder = Color(0x992E4470),
    text = Color(0xFFF8FAFC),
    textSub = Color(0xFFA8B8D0),
    text2 = Color(0xFFCBD5E1),
    bubble = Color(0x9916233F),
    userBubble = Color(0xFF2563EB),
    onUserBubble = Color(0xFFFFFFFF),
    agentBubble = Color(0x9916233F),
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFF2563EB),
    onAccent = Color(0xFFFFFFFF),
    accentText = Color(0xFF93C5FD),
    accentSoft = Color(0x9916233F),
    accentBorder = Color(0x992E4470),
    danger = Color(0xFFFF8A86),
    dangerSoft = Color(0xFF3A1B1D),
    dangerBorder = Color(0xFF5E2A2D),
    money = Color(0xFF5FD3A5),
    moneySoft = Color(0xFF12312A),
    moneyBorder = Color(0xFF1F4F42),
    secure = Color(0xFF93C5FD),
    secureSoft = Color(0x9916233F),
    secureBorder = Color(0x992E4470),
    success = Color(0xFF4FD1A0),
    successSoft = Color(0xFF12312A),
    sunken = Color(0x85101B31),
    chip = Color(0x8F1B2A4A),
    segmentBg = Color(0x85101B31),
    segmentOn = Color(0xD924365E),
    switchOff = Color(0xFF334155),
    radioOff = Color(0xFF64748B),
    scrim = Color(0x99020617),
    glow = Color(0xFF60A5FA),
    agentDot = Color(0xFF60A5FA),
    liveBg = Color(0x9916233F),
    liveBorder = Color(0x992E4470),
    liveText = Color(0xFF93C5FD),
    memory = Color(0xFFFFB58A),
    memorySoft = Color(0xFF33241B),
    memoryText = Color(0xFFF3DDD0),
    guessBg = Color(0xFF2E2717),
    skyTop = Color(0xFF060A14),
    skyMid = Color(0xFF060A14),
)

val LocalPu = staticCompositionLocalOf { LightPu }

/** Shorthand for the current palette. */
val pu: PuColors
    @Composable get() = LocalPu.current

/** The phone's own sans-serif: it has the Hangul and Arabic of the device and shows at once, offline too. */
val PuSans: FontFamily = FontFamily.SansSerif

/** Code, file paths and sign-in codes. */
val PuMono: FontFamily = FontFamily.Monospace

/** Times, distances and counts: the text face with figures of one width. */
val MonoStyle = TextStyle(fontFamily = PuSans, fontFeatureSettings = "tnum")

private val BaseText = TextStyle(fontFamily = PuSans, fontSize = 15.sp, lineHeight = 23.sp, letterSpacing = (-0.1).sp)

private val PuTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = PuSans),
        displayMedium = t.displayMedium.copy(fontFamily = PuSans),
        displaySmall = t.displaySmall.copy(fontFamily = PuSans),
        headlineLarge = t.headlineLarge.copy(fontFamily = PuSans),
        headlineMedium = t.headlineMedium.copy(fontFamily = PuSans),
        headlineSmall = t.headlineSmall.copy(fontFamily = PuSans),
        titleLarge = t.titleLarge.copy(fontFamily = PuSans),
        titleMedium = t.titleMedium.copy(fontFamily = PuSans),
        titleSmall = t.titleSmall.copy(fontFamily = PuSans),
        bodyLarge = BaseText,
        bodyMedium = BaseText,
        bodySmall = t.bodySmall.copy(fontFamily = PuSans),
        labelLarge = t.labelLarge.copy(fontFamily = PuSans),
        labelMedium = t.labelMedium.copy(fontFamily = PuSans),
        labelSmall = t.labelSmall.copy(fontFamily = PuSans),
    )
}

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** [fontScale]: Settings "글자 크기", on top of the system font size. */
@Composable
fun PhoneUseTheme(dark: Boolean, fontScale: Float = 1f, content: @Composable () -> Unit) {
    val c = if (dark) DarkPu else LightPu
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text, onSurfaceVariant = c.textSub, outline = c.inputBorder,
            outlineVariant = c.line, error = c.danger, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface, scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text, onSurfaceVariant = c.textSub, outline = c.inputBorder,
            outlineVariant = c.line, error = c.danger, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface, scrim = Color.Black,
        )
    }
    val selection = TextSelectionColors(handleColor = c.accent, backgroundColor = c.accent.copy(alpha = 0.22f))
    MaterialTheme(colorScheme = scheme, typography = PuTypography) {
        CompositionLocalProvider(
            LocalPu provides c,
            androidx.compose.foundation.text.selection.LocalTextSelectionColors provides selection,
        ) {
            if (fontScale == 1f) {
                content()
            } else {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * fontScale), content = content)
            }
        }
    }
}
