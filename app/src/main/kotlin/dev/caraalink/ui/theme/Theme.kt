package dev.caraalink.ui.theme


import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.PreferenceKeys
import dev.caraalink.settings.prefs

private const val COLOR_FF001F1E = 0xFF001F1EL
private const val COLOR_FF001F24 = 0xFF001F24L
private const val COLOR_FF121518 = 0xFF121518L
private const val COLOR_FF1A1D21 = 0xFF1A1D21L
private const val COLOR_FF2C3038 = 0xFF2C3038L
private const val COLOR_FF2E1A00 = 0xFF2E1A00L
private const val COLOR_FF3A2408 = 0xFF3A2408L
private const val COLOR_FF3A2F1F = 0xFF3A2F1FL
private const val COLOR_FF3A3F47 = 0xFF3A3F47L
private const val COLOR_FF690005 = 0xFF690005L
private const val COLOR_FFA7F3EE = 0xFFA7F3EEL
private const val COLOR_FFE0D6BC = 0xFFE0D6BCL
private const val COLOR_FFE8DFC8 = 0xFFE8DFC8L
private const val COLOR_FFF5EDD8 = 0xFFF5EDD8L
private const val COLOR_FFF8F2E4 = 0xFFF8F2E4L
private const val COLOR_FFFFDFAA = 0xFFFFDFAAL
private const val COLOR_FFFFFFFF = 0xFFFFFFFFL

private val LightScheme = lightColorScheme(
    primary = SavannaIvory.teal, onPrimary = Color(COLOR_FFFFFFFF),
    primaryContainer = SavannaIvory.glowTeal, onPrimaryContainer = Color(COLOR_FF3A2F1F),
    secondary = SavannaIvory.cyan, onSecondary = Color(COLOR_FFFFFFFF),
    tertiary = SavannaIvory.amber, onTertiary = Color(COLOR_FFFFFFFF),
    tertiaryContainer = SavannaIvory.glowAmber, onTertiaryContainer = Color(COLOR_FF3A2408),
    error = SavannaIvory.amber, onError = Color(COLOR_FFFFFFFF),
    background = SavannaIvory.background, onBackground = SavannaIvory.text,
    surface = SavannaIvory.background, onSurface = SavannaIvory.text,
    surfaceVariant = SavannaIvory.track, onSurfaceVariant = SavannaIvory.muted,
    surfaceContainerLowest = Color(COLOR_FFF8F2E4), surfaceContainerLow = Color(COLOR_FFF5EDD8),
    surfaceContainer = SavannaIvory.tile,
    surfaceContainerHigh = Color(COLOR_FFE8DFC8), surfaceContainerHighest = Color(COLOR_FFE0D6BC),
    outline = SavannaIvory.tileBorder, outlineVariant = SavannaIvory.track,
)

private val DarkScheme = darkColorScheme(
    primary = GoogleMapsNight.teal, onPrimary = Color(COLOR_FF001F1E),
    primaryContainer = GoogleMapsNight.glowTeal, onPrimaryContainer = Color(COLOR_FFA7F3EE),
    secondary = GoogleMapsNight.cyan, onSecondary = Color(COLOR_FF001F24),
    tertiary = GoogleMapsNight.amber, onTertiary = Color(COLOR_FF2E1A00),
    tertiaryContainer = GoogleMapsNight.glowAmber, onTertiaryContainer = Color(COLOR_FFFFDFAA),
    error = GoogleMapsNight.amber, onError = Color(COLOR_FF690005),
    background = GoogleMapsNight.background, onBackground = GoogleMapsNight.text,
    surface = GoogleMapsNight.background, onSurface = GoogleMapsNight.text,
    surfaceVariant = GoogleMapsNight.track, onSurfaceVariant = GoogleMapsNight.muted,
    surfaceContainerLowest = Color(COLOR_FF121518),
    surfaceContainerLow = Color(COLOR_FF1A1D21),
    surfaceContainer = GoogleMapsNight.tile,
    surfaceContainerHigh = Color(COLOR_FF2C3038),
    surfaceContainerHighest = Color(COLOR_FF3A3F47),
    outline = GoogleMapsNight.tileBorder, outlineVariant = GoogleMapsNight.track,
)

private val Base = Typography()
private val Type = Base.copy(
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.Bold),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.Bold),
)

/** Observes a SharedPreferences key and exposes its value as Compose state. */
@Composable
private fun <T> rememberSharedPreference(
    context: Context,
    key: String,
    read: (SharedPreferences) -> T
): T {
    val prefs = prefs(context)
    val state = remember { mutableStateOf(read(prefs)) }
    val readRef = rememberUpdatedState(read)

    // Observe preference changes via lifecycle-aware listener
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val observer = remember {
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // Re-read on resume in case prefs changed while backgrounded
                state.value = readRef.value(prefs)
            }
        }
    }
    // Also listen for direct preference changes while in foreground
    val listener = remember {
        SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == key) {
                state.value = readRef.value(prefs)
            }
        }
    }

    androidx.compose.runtime.DisposableEffect(lifecycle) {
        lifecycle.addObserver(observer)
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            lifecycle.removeObserver(observer)
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    return state.value
}

/** Whether [this] mode resolves to the dark palette under [configuration]. */
fun AppSettings.ThemeMode.isDarkTheme(configuration: Configuration): Boolean = when (this) {
    AppSettings.ThemeMode.DARK -> true
    AppSettings.ThemeMode.LIGHT -> false
    AppSettings.ThemeMode.SYSTEM ->
        configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
}

/**
 * The dark/light choice currently in effect, for callers outside composition
 * (for example the activity's system bar style).
 */
fun isDarkTheme(context: Context, configuration: Configuration): Boolean =
    AppSettings.themeMode(context).isDarkTheme(configuration)

@Composable
fun AaBridgeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    // LocalConfiguration updates on onConfigurationChanged (the activity is not
    // recreated for uiMode), so SYSTEM mode follows a live day/night switch.
    val configuration = LocalConfiguration.current
    val themeMode = rememberSharedPreference(
        context = context,
        key = PreferenceKeys.THEME_MODE,
        read = { prefs -> AppSettings.themeMode(prefs) }
    )
    val useDark = themeMode.isDarkTheme(configuration)
    val scheme = if (useDark) DarkScheme else LightScheme
    // Screens read colours through the composable `Dash` accessor, so which
    // palette we install here decides the whole dashboard's look.
    val dash = if (useDark) GoogleMapsNight else SavannaIvory
    CompositionLocalProvider(LocalDashColors provides dash) {
        MaterialTheme(colorScheme = scheme, typography = Type, content = content)
    }
}
