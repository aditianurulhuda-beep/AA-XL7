package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import android.content.res.Configuration
import androidx.compose.ui.unit.dp
import dev.caraalink.settings.HeadUnitDisplaySettings
import dev.caraalink.ui.theme.Dash
import dev.caraalink.video.HeadUnitDisplayPresentation

/**
 * Experimental remote-control page for the mirror WebView session. It is a
 * primary page (same level as Home, Dashboard and Qibla) so the phone can
 * drive the page running on the car's virtual display: send text, press
 * Enter, reload, and go back/forward.
 */
@Composable
fun HeadUnitDisplayScreen(
    onSelectPage: (PrimaryPage) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean = true,
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var url by remember { mutableStateOf(HeadUnitDisplaySettings.mirrorUrl(context)) }
    var text by remember { mutableStateOf("") }

    PrimaryPageScaffold(
        activePage = PrimaryPage.MIRROR,
        qiblaEnabled = qiblaEnabled,
        mirrorEnabled = mirrorEnabled,
        onOpenSettings = onOpenSettings,
        onSelectPage = { page ->
            when (page) {
                PrimaryPage.HOME -> onBack()
                PrimaryPage.DASHBOARD -> onSelectPage(PrimaryPage.DASHBOARD)
                PrimaryPage.QIBLA -> onSelectPage(PrimaryPage.QIBLA)
                PrimaryPage.MIRROR -> Unit
            }
        },
    ) {
        if (isLandscape) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .testTag(UiTags.HEAD_UNIT_DISPLAY_SCREEN),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectionHeader("Head unit display remote")
                    Text(
                        text = if (HeadUnitDisplayPresentation.current != null) {
                            "Connected to the car page."
                        } else {
                            "No mirror page is running. Connect to the car with mirror mode on."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Dash.muted,
                    )
                    DashGroup {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("URL", style = MaterialTheme.typography.bodyLarge) },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextField(
                                        value = url,
                                        onValueChange = { url = it },
                                        placeholder = { Text("https://...") },
                                        singleLine = true,
                                        modifier = Modifier.testTag(UiTags.HEAD_UNIT_DISPLAY_SCREEN + "_url"),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            HeadUnitDisplaySettings.setMirrorUrl(context, url.trim())
                                            HeadUnitDisplayPresentation.current?.loadUrl(url.trim())
                                        }) { Text("Load") }
                                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.reload() }) {
                                            Text("Reload")
                                        }
                                    }
                                }
                            },
                        )
                    }
                    DashGroup {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("Send text to car", style = MaterialTheme.typography.bodyLarge) },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextField(
                                        value = text,
                                        onValueChange = { text = it },
                                        placeholder = { Text("Type here, then Send") },
                                        singleLine = true,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            HeadUnitDisplayPresentation.current?.typeText(text)
                                            text = ""
                                        }) { Text("Send") }
                                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.clearFocused() }) {
                                            Text("Clear")
                                        }
                                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.sendEnter() }) {
                                            Text("Enter")
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MirrorNavigationSection()
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .testTag(UiTags.HEAD_UNIT_DISPLAY_SCREEN),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(8.dp))

                SectionHeader("Head unit display remote")
                Text(
                    text = if (HeadUnitDisplayPresentation.current != null) {
                        "Connected to the car page."
                    } else {
                        "No mirror page is running. Connect to the car with mirror mode on."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Dash.muted,
                )

                DashGroup {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text("URL", style = MaterialTheme.typography.bodyLarge)
                        },
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextField(
                                    value = url,
                                    onValueChange = { url = it },
                                    placeholder = { Text("https://...") },
                                    singleLine = true,
                                    modifier = Modifier.testTag(UiTags.HEAD_UNIT_DISPLAY_SCREEN + "_url"),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        HeadUnitDisplaySettings.setMirrorUrl(context, url.trim())
                                        HeadUnitDisplayPresentation.current?.loadUrl(url.trim())
                                    }) { Text("Load") }
                                    OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.reload() }) {
                                        Text("Reload")
                                    }
                                }
                            }
                        },
                    )
                }

                DashGroup {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text("Send text to car", style = MaterialTheme.typography.bodyLarge)
                        },
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextField(
                                    value = text,
                                    onValueChange = { text = it },
                                    placeholder = { Text("Type here, then Send") },
                                    singleLine = true,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        HeadUnitDisplayPresentation.current?.typeText(text)
                                        text = ""
                                    }) { Text("Send") }
                                    OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.clearFocused() }) {
                                        Text("Clear")
                                    }
                                    OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.sendEnter() }) {
                                        Text("Enter")
                                    }
                                }
                            }
                        },
                    )
                }

                MirrorNavigationSection()

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MirrorNavigationSection() {
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text("Navigation", style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.goBack() }) {
                            Text("Back")
                        }
                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.goForward() }) {
                            Text("Forward")
                        }
                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.tab() }) {
                            Text("Tab")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.arrowUp() }) {
                            Text("Up")
                        }
                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.arrowDown() }) {
                            Text("Down")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.arrowLeft() }) {
                            Text("Left")
                        }
                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.arrowRight() }) {
                            Text("Right")
                        }
                    }
                }
            },
        )
    }
}
