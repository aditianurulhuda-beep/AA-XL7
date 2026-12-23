package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.aditixl7.R
import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.AppSettings.ThemeMode
import dev.caraalink.settings.MirrorSettings
import dev.caraalink.ui.theme.Dash
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import dev.caraalink.video.MirrorPresentation
import java.util.Locale

/** Toggle app language between Indonesian and English. */
@Composable
internal fun LanguageRow(onLanguageChange: (String) -> Unit) {
    val context = LocalContext.current
    // Re-evaluate when the stored language preference changes so the button
    // visual states stay in sync after a user switch.
    var isEnglish by remember(AppSettings.appLanguage(context)) {
        val stored = AppSettings.appLanguage(context)
        val resolved = if (stored.isNotBlank()) stored else {
            val sys = context.resources.configuration.locales[0].language
            if (sys.equals("id", ignoreCase = true) || sys.equals("in", ignoreCase = true)) "in" else "en"
        }
        mutableStateOf(resolved == "en")
    }
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(stringResource(R.string.language_label), style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Text(stringResource(if (isEnglish) R.string.language_english else R.string.language_indonesian))
            },
            trailingContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = {
                            isEnglish = true
                            AppSettings.setAppLanguage(context, "en")
                            onLanguageChange("en")
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isEnglish) Dash.teal.copy(alpha = 0.15f) else Color.Transparent,
                        ),
                    ) {
                        Text(
                            stringResource(R.string.language_short_en),
                            fontWeight = if (isEnglish) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            isEnglish = false
                            AppSettings.setAppLanguage(context, "in")
                            onLanguageChange("in")
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (!isEnglish) Dash.teal.copy(alpha = 0.15f) else Color.Transparent,
                        ),
                    ) {
                        Text(
                            stringResource(R.string.language_short_id),
                            fontWeight = if (!isEnglish) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            },
        )
    }
}

/** Theme mode: System / Light / Dark. */
@Composable
internal fun ThemeModeRow() {
    val context = LocalContext.current
    var mode by rememberPrefState { AppSettings.themeMode(context) }
    EnumSettingRow(
        titleRes = R.string.settings_theme_mode,
        value = mode,
        options = listOf(
            EnumOption(ThemeMode.SYSTEM, R.string.settings_theme_mode_system),
            EnumOption(ThemeMode.LIGHT, R.string.settings_theme_mode_light),
            EnumOption(ThemeMode.DARK, R.string.settings_theme_mode_dark),
        ),
        summary = { v ->
            stringResource(
                when (v) {
                    ThemeMode.SYSTEM -> R.string.settings_theme_mode_system_desc
                    ThemeMode.LIGHT -> R.string.settings_theme_mode_light_desc
                    ThemeMode.DARK -> R.string.settings_theme_mode_dark_desc
                },
            )
        },
        onSelect = { v ->
            mode = v
            AppSettings.setThemeMode(context, v)
        },
    )
}

/** Debug-only mock mode toggle. */
@Composable
internal fun MockModeRow() {
    val context = LocalContext.current
    var on by rememberPrefState { AppSettings.mockMode(context) }
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(stringResource(R.string.settings_mock_mode), style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Text(stringResource(if (on) R.string.settings_mock_mode_on else R.string.settings_mock_mode_off))
            },
            trailingContent = {
                Switch(checked = on, onCheckedChange = { v ->
                    on = v
                    AppSettings.setMockMode(context, v)
                })
            },
        )
    }
}

/** Debug-only experimental mirror mode toggle. */
@Composable
internal fun MirrorModeRow() {
    val context = LocalContext.current
    var on by rememberPrefState { MirrorSettings.mirrorMode(context) }
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(stringResource(R.string.settings_mirror_mode), style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Text(stringResource(if (on) R.string.settings_mirror_mode_on else R.string.settings_mirror_mode_off))
            },
            trailingContent = {
                Switch(checked = on, onCheckedChange = { v ->
                    on = v
                    MirrorSettings.setMirrorMode(context, v)
                })
            },
        )
    }
}

/** Debug-only helper to type text into the car WebView (for logins). */
@Composable
internal fun MirrorTextSenderRow() {
    val context = LocalContext.current
    if (!MirrorSettings.mirrorMode(context)) return
    var text by remember { mutableStateOf("") }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startVoiceRecognition(context) else
            Toast.makeText(context, "Microphone permission required", Toast.LENGTH_SHORT).show()
    }
    fun launchVoice() {
        val hasMic = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            startVoiceRecognition(context)
        } else {
            permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text("Send text to car", style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                androidx.compose.foundation.layout.Column {
                    TextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text("Type here, then Send") },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            MirrorPresentation.current?.typeText(text)
                            text = ""
                        }) { Text("Send") }
                        OutlinedButton(onClick = { MirrorPresentation.current?.clearFocused() }) { Text("Clear") }
                        OutlinedButton(onClick = { MirrorPresentation.current?.sendEnter() }) { Text("Enter") }
                        OutlinedButton(onClick = { launchVoice() }) { Text("Voice") }
                    }
                }
            },
        )
    }
}

/** Debug-only: set the URL shown in mirror mode. Takes effect on next connect. */
@Composable
internal fun MirrorUrlRow() {
    val context = LocalContext.current
    if (!MirrorSettings.mirrorMode(context)) return
    var text by remember { mutableStateOf(MirrorSettings.mirrorUrl(context)) }
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text("Mirror URL", style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Column {
                    TextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { MirrorSettings.setMirrorUrl(context, text) }) { Text("Save") }
                    }
                    Text("Takes effect on next connect to the car.", style = MaterialTheme.typography.bodySmall)
                }
            },
        )
    }
}

/** Runs Android speech recognition and types the result into the car WebView. */
internal fun startVoiceRecognition(context: android.content.Context) {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
        Toast.makeText(context, "Speech recognition not available", Toast.LENGTH_SHORT).show()
        return
    }
    val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
    recognizer.setRecognitionListener(object : RecognitionListener {
        override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onError(error: Int) {
            Toast.makeText(context, "Voice error: $error", Toast.LENGTH_SHORT).show()
            recognizer.destroy()
        }
        override fun onResults(results: android.os.Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()
            if (!text.isNullOrBlank()) MirrorPresentation.current?.typeText(text)
            recognizer.destroy()
        }
        override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
        override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
    })
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
    }
    recognizer.startListening(intent)
}
