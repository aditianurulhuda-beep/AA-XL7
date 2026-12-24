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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.caraalink.settings.MirrorSettings
import dev.caraalink.ui.theme.Dash
import dev.caraalink.video.MirrorPresentation

/**
 * Experimental remote-control page for the mirror WebView session. It is a
 * primary page (same level as Home, Dashboard and Qibla) so the phone can
 * drive the page running on the car's virtual display: send text, press
 * Enter, reload, and go back/forward.
 */
@Composable
fun MirrorScreen(
    onSelectPage: (PrimaryPage) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean = true,
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf(MirrorSettings.mirrorUrl(context)) }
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
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .testTag(UiTags.MIRROR_SCREEN),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            SectionHeader("Head unit display remote")
            Text(
                text = if (MirrorPresentation.current != null) {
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
                                modifier = Modifier.testTag(UiTags.MIRROR_SCREEN + "_url"),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    MirrorSettings.setMirrorUrl(context, url.trim())
                                    MirrorPresentation.current?.loadUrl(url.trim())
                                }) { Text("Load") }
                                OutlinedButton(onClick = { MirrorPresentation.current?.reload() }) {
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
                                    MirrorPresentation.current?.typeText(text)
                                    text = ""
                                }) { Text("Send") }
                                OutlinedButton(onClick = { MirrorPresentation.current?.clearFocused() }) {
                                    Text("Clear")
                                }
                                OutlinedButton(onClick = { MirrorPresentation.current?.sendEnter() }) {
                                    Text("Enter")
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
                        Text("Navigation", style = MaterialTheme.typography.bodyLarge)
                    },
                    supportingContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { MirrorPresentation.current?.goBack() }) {
                                    Text("Back")
                                }
                                OutlinedButton(onClick = { MirrorPresentation.current?.goForward() }) {
                                    Text("Forward")
                                }
                                OutlinedButton(onClick = { MirrorPresentation.current?.tab() }) {
                                    Text("Tab")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { MirrorPresentation.current?.arrowUp() }) {
                                    Text("Up")
                                }
                                OutlinedButton(onClick = { MirrorPresentation.current?.arrowDown() }) {
                                    Text("Down")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { MirrorPresentation.current?.arrowLeft() }) {
                                    Text("Left")
                                }
                                OutlinedButton(onClick = { MirrorPresentation.current?.arrowRight() }) {
                                    Text("Right")
                                }
                            }
                        }
                    },
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
