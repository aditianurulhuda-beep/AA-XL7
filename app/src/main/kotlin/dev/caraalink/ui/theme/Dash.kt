package dev.caraalink.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The colour set one dashboard palette provides.
 *
 * Screens never reference a palette directly: they read [Dash], which resolves
 * to whichever palette [AaBridgeTheme] currently installs. That keeps the two
 * palettes below the only place that knows about concrete colours, and makes a
 * theme switch repaint the whole UI without touching individual screens.
 *
 * Property names are PascalCase on purpose: they preserve the `Dash.background`
 * call-site style the whole UI already uses.
 */
private const val COLOR_FF00695C = 0xFF00695CL
private const val COLOR_FF121518 = 0xFF121518L
private const val COLOR_FF14171A = 0xFF14171AL
private const val COLOR_FF1A0F02 = 0xFF1A0F02L
private const val COLOR_FF1A1A1A = 0xFF1A1A1AL
private const val COLOR_FF1A1D21 = 0xFF1A1D21L
private const val COLOR_FF1F1F1F = 0xFF1F1F1FL
private const val COLOR_FF22262C = 0xFF22262CL
private const val COLOR_FF22C55E = 0xFF22C55EL
private const val COLOR_FF23272E = 0xFF23272EL
private const val COLOR_FF2B2B2B = 0xFF2B2B2BL
private const val COLOR_FF2C3038 = 0xFF2C3038L
private const val COLOR_FF33302A = 0xFF33302AL
private const val COLOR_FF34444A = 0xFF34444AL
private const val COLOR_FF3A3F47 = 0xFF3A3F47L
private const val COLOR_FF4A463C = 0xFF4A463CL
private const val COLOR_FF4A4A4A = 0xFF4A4A4AL
private const val COLOR_FF4DB6AC = 0xFF4DB6ACL
private const val COLOR_FF565C66 = 0xFF565C66L
private const val COLOR_FF56656B = 0xFF56656BL
private const val COLOR_FF5D4037 = 0xFF5D4037L
private const val COLOR_FF5F6368 = 0xFF5F6368L
private const val COLOR_FF66BB6A = 0xFF66BB6AL
private const val COLOR_FF6B6558 = 0xFF6B6558L
private const val COLOR_FF6E6A60 = 0xFF6E6A60L
private const val COLOR_FF80DEEA = 0xFF80DEEAL
private const val COLOR_FF8AB4F8 = 0xFF8AB4F8L
private const val COLOR_FF8B7355 = 0xFF8B7355L
private const val COLOR_FF8D887C = 0xFF8D887CL
private const val COLOR_FF9A9388 = 0xFF9A9388L
private const val COLOR_FF9AA0A6 = 0xFF9AA0A6L
private const val COLOR_FF9CA3AF = 0xFF9CA3AFL
private const val COLOR_FFA89060 = 0xFFA89060L
private const val COLOR_FFC97A1A = 0xFFC97A1AL
private const val COLOR_FFD96A10 = 0xFFD96A10L
private const val COLOR_FFD9CFB5 = 0xFFD9CFB5L
private const val COLOR_FFE1BEE7 = 0xFFE1BEE7L
private const val COLOR_FFE5D9B8 = 0xFFE5D9B8L
private const val COLOR_FFE8EAED = 0xFFE8EAEDL
private const val COLOR_FFEDE3CC = 0xFFEDE3CCL
private const val COLOR_FFEF4444 = 0xFFEF4444L
private const val COLOR_FFEF5350 = 0xFFEF5350L
private const val COLOR_FFF0E8D5 = 0xFFF0E8D5L
private const val COLOR_FFF5E6D0 = 0xFFF5E6D0L
private const val COLOR_FFF5EDD8 = 0xFFF5EDD8L
private const val COLOR_FFFF8A65 = 0xFFFF8A65L
private const val COLOR_FFFFB74D = 0xFFFFB74DL

internal interface DashColors {
    val background: Color
    val tile: Color
    val tileBorder: Color
    val track: Color
    val teal: Color
    val cyan: Color
    val amber: Color
    val orange: Color
    val purple: Color
    val success: Color
    val text: Color
    val muted: Color
    val alert: Color
    val tileOff: Color
    val lampOffIcon: Color
    val lampOffLabel: Color
    val amberButtonText: Color
    val glowTeal: Color
    val glowAmber: Color
    val glowIdle: Color
    // Status ring: the dashboard's metal bezel/disc plus the pulsing grey stop.
    val ringPulse: Color
    val ringBezel1: Color
    val ringBezel2: Color
    val ringBorder1: Color
    val ringBorder2: Color
    val ringDisc1: Color
    val ringDisc2: Color
    /**
     * Text drawn *on* the ring disc. The disc is dark metal in every palette,
     * so this must stay light regardless of the palette's overall light/dark
     * mode -- [Text] (near-black on the light palette) would vanish on it.
     * Note: the speedometer disc fill is now the (lighter) compass blue, so a
     * dark scrim is drawn behind the readout to keep contrast; this colour is
     * still used for the readout itself.
     */
    val ringReadout: Color
    /** Accent colour for the cruise-control icon. Deliberately distinct from
     *  every speed band colour so the icon never reads as "not available". */
    val cruiseAccent: Color
}

/** "Savanna Ivory" palette: warm ivory background, khaki accent, charcoal text. */
internal object SavannaIvory : DashColors {
    override val background = Color(COLOR_FFF5EDD8)
    override val tile = Color(COLOR_FFEDE3CC)
    override val tileBorder = Color(COLOR_FFD9CFB5)
    override val track = Color(COLOR_FFE5D9B8)
    override val teal = Color(COLOR_FF8B7355)
    override val cyan = Color(COLOR_FFA89060)
    override val amber = Color(COLOR_FFC97A1A)
    override val orange = Color(COLOR_FFD96A10)
    override val purple = Color(COLOR_FFE1BEE7)
    override val success = Color(COLOR_FF22C55E)
    override val text = Color(COLOR_FF2B2B2B)
    override val muted = Color(COLOR_FF6B6558)
    override val alert = Color(COLOR_FFEF4444)
    override val tileOff = Color(COLOR_FF9A9388)
    override val lampOffIcon = Color(COLOR_FF34444A)
    override val lampOffLabel = Color(COLOR_FF56656B)
    override val amberButtonText = Color(COLOR_FF1A0F02)
    override val glowTeal = tile
    override val glowAmber = Color(COLOR_FFF5E6D0)
    override val glowIdle = Color(COLOR_FFF0E8D5)
    override val ringPulse = Color(COLOR_FF9CA3AF)
    override val ringBezel1 = Color(COLOR_FF6E6A60)
    override val ringBezel2 = Color(COLOR_FF4A463C)
    override val ringBorder1 = Color(COLOR_FF8D887C)
    override val ringBorder2 = Color(COLOR_FF33302A)
    override val ringDisc1 = Color(COLOR_FF4A4A4A)
    override val ringDisc2 = Color(COLOR_FF1F1F1F)
    // Near-white on the dark disc, matching the night palette's readout so the
    // speedometer looks the same in both themes.
    override val ringReadout = Color(COLOR_FFE8EAED)
    override val cruiseAccent = Color(COLOR_FF80DEEA)
}

/** "Google Maps Night" palette: deep blue-grey backgrounds, teal accents, warm highlights. */
internal object GoogleMapsNight : DashColors {
    override val background = Color(COLOR_FF1A1D21)
    override val tile = Color(COLOR_FF23272E)
    override val tileBorder = Color(COLOR_FF3A3F47)
    override val track = Color(COLOR_FF2C3038)
    override val teal = Color(COLOR_FF4DB6AC)
    override val cyan = Color(COLOR_FF80DEEA)
    override val amber = Color(COLOR_FFFFB74D)
    override val orange = Color(COLOR_FFFF8A65)
    override val purple = Color(COLOR_FFE1BEE7)
    override val success = Color(COLOR_FF66BB6A)
    override val text = Color(COLOR_FFE8EAED)
    override val muted = Color(COLOR_FF9AA0A6)
    override val alert = Color(COLOR_FFEF5350)
    override val tileOff = Color(COLOR_FF5F6368)
    override val lampOffIcon = Color(COLOR_FF8AB4F8)
    override val lampOffLabel = Color(COLOR_FF9AA0A6)
    override val amberButtonText = Color(COLOR_FF1A1A1A)
    override val glowTeal = Color(COLOR_FF00695C)
    override val glowAmber = Color(COLOR_FF5D4037)
    override val glowIdle = Color(COLOR_FF2C3038)
    // Cooler metal so the ring does not read as warm brass on the night palette.
    override val ringPulse = Color(COLOR_FF9AA0A6)
    override val ringBezel1 = Color(COLOR_FF3A3F47)
    override val ringBezel2 = Color(COLOR_FF22262C)
    override val ringBorder1 = Color(COLOR_FF565C66)
    override val ringBorder2 = Color(COLOR_FF14171A)
    override val ringDisc1 = Color(COLOR_FF2C3038)
    override val ringDisc2 = Color(COLOR_FF121518)
    override val ringReadout = Color(COLOR_FFE8EAED)
    override val cruiseAccent = Color(COLOR_FF80DEEA)
}

/** The palette [AaBridgeTheme] installs for the current theme mode. */
internal val LocalDashColors = staticCompositionLocalOf<DashColors> { SavannaIvory }

/**
 * The active dashboard palette.
 *
 * Readable only from composables because the palette follows the theme mode
 * (see [AaBridgeTheme]); use it as `Dash.background`, `Dash.teal`, ...
 */
internal val Dash: DashColors
    @Composable get() = LocalDashColors.current
