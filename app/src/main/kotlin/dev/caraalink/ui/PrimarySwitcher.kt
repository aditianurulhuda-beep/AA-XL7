package dev.caraalink.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.aditixl7.R
import dev.caraalink.ui.theme.Dash

/** Halaman utama yang bisa di-switch langsung dari top bar. */
enum class PrimaryPage { HOME, DASHBOARD, QIBLA }

/** Aksi switcher dari Home / Dasbor, termasuk akses opt-in ke halaman Qibla. */
data class PrimaryModeActions(
    val onOpenDashboard: () -> Unit = {},
    val qiblaEnabled: Boolean = false,
    val onOpenQibla: () -> Unit = {},
)

/**
 * Satu tombol chevron yang berputar antar mode utama: Home -> Dashboard ->
 * Qibla (hanya bila toggle Qibla aktif) -> Home. Qibla hanya muncul
 * di siklus bila [qiblaEnabled] true.
 */
@Composable
internal fun PrimaryModeSwitcher(
    activePage: PrimaryPage,
    qiblaEnabled: Boolean,
    onSelectPage: (PrimaryPage) -> Unit,
) {
    val nextPage = when (activePage) {
        PrimaryPage.HOME -> PrimaryPage.DASHBOARD
        PrimaryPage.DASHBOARD -> if (qiblaEnabled) PrimaryPage.QIBLA else PrimaryPage.HOME
        PrimaryPage.QIBLA -> PrimaryPage.HOME
    }
    val contentDescription = when (nextPage) {
        PrimaryPage.HOME -> stringResource(R.string.home_back_to_home)
        PrimaryPage.DASHBOARD -> stringResource(R.string.home_open_connected)
        PrimaryPage.QIBLA -> stringResource(R.string.switch_qibla)
    }
    OutlinedIconButton(
        onClick = { onSelectPage(nextPage) },
        modifier = Modifier.testTag(UiTags.HOME_OPEN_CONNECTED),
        border = BorderStroke(1.dp, Dash.teal),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = contentDescription,
            tint = Dash.teal,
        )
    }
}

/** Scaffold untuk halaman utama yang tidak punya shell sendiri (Qibla). */
@Composable
internal fun PrimaryPageScaffold(
    activePage: PrimaryPage,
    qiblaEnabled: Boolean,
    onOpenSettings: () -> Unit,
    onSelectPage: (PrimaryPage) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(Modifier.fillMaxSize().dashGlow(), color = Color.Transparent, contentColor = Dash.text) {
        Column(Modifier.fillMaxSize().systemBarsPadding().testTag(UiTags.QIBLA_SCREEN)) {
            DashTopBar(
                activePage = activePage,
                qiblaEnabled = qiblaEnabled,
                onOpenSettings = onOpenSettings,
                onSelectPage = onSelectPage,
            )
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}
