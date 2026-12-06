package com.nazmiefearmutcu.flowmap.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** App appearance. [SYSTEM] follows the phone's dark-mode setting. */
enum class ThemeMode(private val labelEn: String) { SYSTEM("System"), DARK("Dark"), LIGHT("Light"), BLACK("OLED black");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { SYSTEM -> "Sistem"; DARK -> "Koyu"; LIGHT -> "Açık"; BLACK -> "OLED siyah" })
}

/** Accent colour used for selection, links and the live marker; each has a dark- and a light-theme shade. */
enum class Accent(private val labelEn: String, val onDark: Color, val onLight: Color) {
    CYAN("FlowMap cyan", Color(0xFF5AF5E3), Color(0xFF0B8F80)),
    GOLD("Gold", Color(0xFFF0B90B), Color(0xFFB7860B)),
    BLUE("Blue", Color(0xFF4C9AFF), Color(0xFF1D64D8)),
    PURPLE("Purple", Color(0xFFB57BFF), Color(0xFF7A3FD6));


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { CYAN -> "FlowMap camgöbeği"; GOLD -> "Altın"; BLUE -> "Mavi"; PURPLE -> "Mor" })
}

/** Candle and order-flow colours. [CVD] is a blue/orange pair for colour-vision deficiency. */
enum class ColorStyle(private val labelEn: String, val up: Color, val down: Color) {
    FRESH("Fresh", Color(0xFF2EBD85), Color(0xFFF6465D)),
    TRADITIONAL("Traditional", Color(0xFF26A69A), Color(0xFFEF5350)),
    CVD("Colour-blind safe", Color(0xFF3D8BFD), Color(0xFFF7931A)),
    MONO("Monochrome", Color(0xFFE6E9F0), Color(0xFF6B7385));


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { FRESH -> "Canlı"; TRADITIONAL -> "Geleneksel"; CVD -> "Renk körü dostu"; MONO -> "Tek renk" })
}

/** Every colour the app draws with. One instance per theme; [Fm] reads the active one. */
@Immutable
data class FmPalette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceTop: Color,
    val outline: Color,
    val text: Color,
    val textDim: Color,
    val textFaint: Color,
    val accent: Color,
    val teal: Color,
    val navy: Color,
    val frame: Color,
    val yellow: Color,
    val orange: Color,
    val red: Color,
    val green: Color,
    val tooltipBg: Color,
    val grid: Color,
    val crosshair: Color,
    /** Price line drawn over candles or a plain chart (white on dark, near-black on light). */
    val ink: Color,
)

object Palettes {
    fun dark(accent: Accent) = FmPalette(
        dark = true,
        bg = Color(0xFF05070D), surface = Color(0xFF0D1120), surfaceHigh = Color(0xFF151B2E), surfaceTop = Color(0xFF1D2540),
        outline = Color(0xFF252E48), text = Color(0xFFF2F4FA), textDim = Color(0xFF8A93AD), textFaint = Color(0xFF5A6380),
        accent = accent.onDark, teal = Color(0xFF1F8FA5), navy = Color(0xFF173E67), frame = Color(0xFF101731),
        yellow = Color(0xFFF2D04B), orange = Color(0xFFFF7A2F), red = Color(0xFFFE3B5B), green = Color(0xFF3DFF9F),
        tooltipBg = Color(0xF0101626), grid = Color.White.copy(alpha = 0.07f), crosshair = Color.White.copy(alpha = 0.75f), ink = Color.White,
    )

    fun black(accent: Accent) = dark(accent).copy(
        bg = Color.Black, surface = Color(0xFF0A0A0C), surfaceHigh = Color(0xFF131316), surfaceTop = Color(0xFF1C1C21),
        outline = Color(0xFF26262C), frame = Color(0xFF0A0A0C), tooltipBg = Color(0xF0111114),
    )

    fun light(accent: Accent) = FmPalette(
        dark = false,
        bg = Color(0xFFF7F8FA), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFF0F2F5), surfaceTop = Color(0xFFE4E8EF),
        outline = Color(0xFFD9DEE7), text = Color(0xFF13161F), textDim = Color(0xFF5E6678), textFaint = Color(0xFF8D94A5),
        accent = accent.onLight, teal = Color(0xFF15788B), navy = Color(0xFF173E67), frame = Color(0xFFEDEFF4),
        yellow = Color(0xFFB98A00), orange = Color(0xFFE0621B), red = Color(0xFFD9304C), green = Color(0xFF0E9F5E),
        tooltipBg = Color(0xF7FFFFFF), grid = Color.Black.copy(alpha = 0.07f), crosshair = Color.Black.copy(alpha = 0.6f), ink = Color(0xFF13161F),
    )

    fun build(mode: ThemeMode, accent: Accent, systemDark: Boolean, customAccent: Color? = null): FmPalette {
        val p = when (mode) {
            ThemeMode.DARK -> dark(accent)
            ThemeMode.LIGHT -> light(accent)
            ThemeMode.BLACK -> black(accent)
            ThemeMode.SYSTEM -> if (systemDark) dark(accent) else light(accent)
        }
        return if (customAccent != null) p.copy(accent = customAccent) else p
    }
}

/** Colours for chart chrome drawn on a background that may differ from the theme (heatmaps stay dark). */
@Immutable
data class ChartInk(val text: Color, val textDim: Color, val grid: Color, val crosshair: Color, val tooltipBg: Color, val tooltipText: Color, val line: Color) {
    companion object {
        private val onDark = ChartInk(Color(0xFFF2F4FA), Color(0xFF8A93AD), Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.75f), Color(0xF0101626), Color(0xFFF2F4FA), Color.White)
        private val onLight = ChartInk(Color(0xFF13161F), Color(0xFF5E6678), Color.Black.copy(alpha = 0.07f), Color.Black.copy(alpha = 0.6f), Color(0xF7FFFFFF), Color(0xFF13161F), Color(0xFF13161F))

        fun forBackground(bg: Color): ChartInk = if (bg.luminance() < 0.4f) onDark else onLight
    }
}

/**
 * FlowMap palette. Every value reads the active theme, so changing the theme recomposes and redraws
 * everything that uses it — composables and canvases alike.
 */
object Fm {
    internal var palette by mutableStateOf(Palettes.dark(Accent.CYAN))
    internal var style by mutableStateOf(ColorStyle.FRESH)
    internal var redUp by mutableStateOf(false)
    /** User-picked candle colours; [Color.Unspecified] follows [style]. */
    internal var customUp by mutableStateOf(Color.Unspecified)
    internal var customDown by mutableStateOf(Color.Unspecified)

    val dark: Boolean get() = palette.dark
    val bg: Color get() = palette.bg
    val surface: Color get() = palette.surface
    val surfaceHigh: Color get() = palette.surfaceHigh
    val surfaceTop: Color get() = palette.surfaceTop
    val outline: Color get() = palette.outline
    val text: Color get() = palette.text
    val textDim: Color get() = palette.textDim
    val textFaint: Color get() = palette.textFaint
    /** The accent colour (named after FlowMap's default cyan). */
    val cyan: Color get() = palette.accent
    val teal: Color get() = palette.teal
    val navy: Color get() = palette.navy
    val frame: Color get() = palette.frame
    val yellow: Color get() = palette.yellow
    val orange: Color get() = palette.orange
    val red: Color get() = palette.red
    val green: Color get() = palette.green
    val tooltipBorder: Color get() = palette.yellow
    val tooltipBg: Color get() = palette.tooltipBg
    val grid: Color get() = palette.grid
    val crosshair: Color get() = palette.crosshair
    val ink: Color get() = palette.ink

    /** Rising price, bids, aggressive buys. Follows the colour-style and up-colour preferences. */
    val buy: Color get() = if (redUp) baseDown else baseUp
    /** Falling price, asks, aggressive sells. */
    val sell: Color get() = if (redUp) baseUp else baseDown
    private val baseUp: Color get() = customUp.takeOrElse { style.up }
    private val baseDown: Color get() = customDown.takeOrElse { style.down }
    val up: Color get() = buy
    val down: Color get() = sell

    val tierColors = listOf(Color(0xFF5AF5E3), Color(0xFF1F8FA5), Color(0xFFF2D04B), Color(0xFFFF7A2F), Color(0xFFFE3B5B), Color(0xFFB57BFF))

    val num = TextStyle(fontFeatureSettings = "tnum")

    /** Applies a theme without making the caller's composition depend on the previous one. */
    fun apply(p: FmPalette, s: ColorStyle, red: Boolean, up: Color = Color.Unspecified, down: Color = Color.Unspecified) {
        Snapshot.withoutReadObservation {
            if (palette != p) palette = p
            if (style != s) style = s
            if (redUp != red) redUp = red
            if (customUp != up) customUp = up
            if (customDown != down) customDown = down
        }
    }
}

private val base = Typography()
private val typography = Typography(
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyMedium = base.bodyMedium.copy(fontSize = 14.sp),
    labelSmall = base.labelSmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 0.4.sp),
)

@Composable
fun FlowMapTheme(palette: FmPalette, content: @Composable () -> Unit) {
    val scheme = remember(palette) {
        if (palette.dark) darkColorScheme(
            primary = palette.accent, onPrimary = palette.bg, secondary = palette.yellow, onSecondary = palette.bg, tertiary = palette.orange,
            background = palette.bg, onBackground = palette.text, surface = palette.surface, onSurface = palette.text,
            surfaceVariant = palette.surfaceHigh, onSurfaceVariant = palette.textDim, surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceHigh, surfaceContainerHighest = palette.surfaceTop, surfaceContainerLow = palette.surface,
            outline = palette.outline, outlineVariant = palette.outline, error = palette.red,
        ) else lightColorScheme(
            primary = palette.accent, onPrimary = Color.White, secondary = palette.yellow, onSecondary = Color.White, tertiary = palette.orange,
            background = palette.bg, onBackground = palette.text, surface = palette.surface, onSurface = palette.text,
            surfaceVariant = palette.surfaceHigh, onSurfaceVariant = palette.textDim, surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceHigh, surfaceContainerHighest = palette.surfaceTop, surfaceContainerLow = palette.surface,
            outline = palette.outline, outlineVariant = palette.outline, error = palette.red,
        )
    }
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
