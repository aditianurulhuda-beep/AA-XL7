package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import android.content.res.Configuration
import androidx.compose.ui.unit.dp
import dev.caraalink.ui.theme.Dash
import dev.caraalink.video.HeadUnitDisplayPresentation

/**
 * Remote-control page for the head unit display WebView session. It is a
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
    mirrorEnabled: Boolean = false,
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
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
            HeadUnitDisplayLandscape(
                text = text,
                onTextChange = { text = it },
            )
        } else {
            HeadUnitDisplayPortrait(
                text = text,
                onTextChange = { text = it },
            )
        }
    }
}

@Composable
private fun HeadUnitDisplayLandscape(
    text: String,
    onTextChange: (String) -> Unit,
) {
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
            SectionHeader(stringResource(R.string.head_unit_display_remote))
            val presentation by HeadUnitDisplayPresentation.currentFlow.collectAsState()
            Text(
                text = if (presentation != null) {
                    stringResource(R.string.hud_connected)
                } else {
                    stringResource(R.string.hud_not_running)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
            )
            HeadUnitDisplayTextBlock(text, onTextChange)
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MirrorNavigationSection()
        }
    }
}

@Composable
private fun HeadUnitDisplayPortrait(
    text: String,
    onTextChange: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .testTag(UiTags.HEAD_UNIT_DISPLAY_SCREEN),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        SectionHeader(stringResource(R.string.head_unit_display_remote))
        val presentation by HeadUnitDisplayPresentation.currentFlow.collectAsState()
        Text(
            text = if (presentation != null) {
                stringResource(R.string.hud_connected)
            } else {
                stringResource(R.string.hud_not_running)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Dash.muted,
        )

        HeadUnitDisplayTextBlock(text, onTextChange)

        MirrorNavigationSection()

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HeadUnitDisplayTextBlock(
    text: String,
    onTextChange: (String) -> Unit,
) {
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(stringResource(R.string.hud_send_text), style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = text,
                        onValueChange = onTextChange,
                        placeholder = { Text(stringResource(R.string.hud_type_here)) },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            HeadUnitDisplayPresentation.current?.typeText(text)
                            onTextChange("")
                        }) { Text(stringResource(R.string.hud_send)) }
                        OutlinedButton(onClick = {
                            HeadUnitDisplayPresentation.current?.clearFocused()
                        }) {
                            Text(stringResource(R.string.hud_clear))
                        }
                        OutlinedButton(onClick = { HeadUnitDisplayPresentation.current?.sendEnter() }) {
                            Text(stringResource(R.string.hud_enter))
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun MirrorNavigationSection() {
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(stringResource(R.string.hud_navigation), style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedIconButton(
                            onClick = { HeadUnitDisplayPresentation.current?.goBack() },
                            shape = CircleShape,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        OutlinedIconButton(
                            onClick = { HeadUnitDisplayPresentation.current?.goForward() },
                            shape = CircleShape,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
                        }
                        OutlinedIconButton(
                            onClick = { HeadUnitDisplayPresentation.current?.tab() },
                            shape = CircleShape,
                        ) {
                            Icon(painterResource(R.drawable.ic_tab), contentDescription = "Tab")
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Spacer(Modifier.size(40.dp))
                            OutlinedIconButton(
                                onClick = { HeadUnitDisplayPresentation.current?.arrowUp() },
                                shape = CircleShape,
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up")
                            }
                            Spacer(Modifier.size(40.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedIconButton(
                                onClick = { HeadUnitDisplayPresentation.current?.arrowLeft() },
                                shape = CircleShape,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Left")
                            }
                            OutlinedIconButton(
                                onClick = { HeadUnitDisplayPresentation.current?.arrowDown() },
                                shape = CircleShape,
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down")
                            }
                            OutlinedIconButton(
                                onClick = { HeadUnitDisplayPresentation.current?.arrowRight() },
                                shape = CircleShape,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Right")
                            }
                        }
                    }
                }
            },
        )
    }
}
