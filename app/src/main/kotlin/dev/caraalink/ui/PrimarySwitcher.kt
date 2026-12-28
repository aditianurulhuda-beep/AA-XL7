package dev.caraalink.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Icon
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
import androidx.compose.foundation.shape.CircleShape
import dev.aditixl7.R
import dev.caraalink.ui.theme.Dash

/** Halaman utama yang bisa di-switch langsung dari top bar. */
enum class PrimaryPage { HOME, DASHBOARD, QIBLA, MIRROR }

/** Aksi switcher dari Home / Dasbor, termasuk akses opt-in ke halaman Qibla. */
data class PrimaryModeActions(
    val onOpenDashboard: () -> Unit = {},
    val qiblaEnabled: Boolean = false,
    val onOpenQibla: () -> Unit = {},
    val mirrorEnabled: Boolean = false,
    val onOpenMirror: () -> Unit = {},
)

/**
 * Satu tombol chevron yang berpindah antar mode utama: Home -> Dashboard ->
 * Qibla (hanya bila toggle Qibla aktif) -> Home. Qibla hanya muncul
 * di siklus bila [qiblaEnabled] true.
 */
@Composable
internal fun PrimaryModeSwitcher(
    activePage: PrimaryPage,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean = false,
    onSelectPage: (PrimaryPage) -> Unit,
) {
    val nextPage = nextPrimaryPage(activePage, qiblaEnabled, mirrorEnabled)
    val contentDescription = when (nextPage) {
        PrimaryPage.HOME -> stringResource(R.string.home_back_to_home)
        PrimaryPage.DASHBOARD -> stringResource(R.string.home_open_connected)
        PrimaryPage.QIBLA -> stringResource(R.string.switch_qibla)
        PrimaryPage.MIRROR -> stringResource(R.string.head_unit_display_remote)
    }
    OutlinedIconButton(
        onClick = { onSelectPage(nextPage) },
        modifier = Modifier.testTag(UiTags.HOME_OPEN_CONNECTED),
        border = BorderStroke(1.dp, Dash.teal),
        shape = CircleShape,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = contentDescription,
            tint = Dash.teal,
        )
    }
}

/** Returns the next primary page when cycling with the chevron. */
internal fun nextPrimaryPage(
    activePage: PrimaryPage,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean,
): PrimaryPage {
    val enabledPages = buildList {
        add(PrimaryPage.HOME)
        if (mirrorEnabled) add(PrimaryPage.MIRROR)
        add(PrimaryPage.DASHBOARD)
        if (qiblaEnabled) add(PrimaryPage.QIBLA)
    }
    val currentIndex = enabledPages.indexOf(activePage).coerceAtLeast(0)
    return enabledPages[(currentIndex + 1) % enabledPages.size]
}

/** Scaffold untuk halaman utama yang tidak punya shell sendiri (Qibla). */
@Composable
internal fun PrimaryPageScaffold(
    topBar: PrimaryPageTopBar,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(Modifier.fillMaxSize().dashGlow(), color = Color.Transparent, contentColor = Dash.text) {
        Column(Modifier.fillMaxSize().systemBarsPadding().testTag(UiTags.QIBLA_SCREEN)) {
            DashTopBar(
                activePage = topBar.activePage,
                modes = topBar.modes,
                onOpenSettings = topBar.onOpenSettings,
                onSelectPage = topBar.onSelectPage,
                connectDisconnect = if (topBar.connectDisconnectOnClick != null &&
                    topBar.connectDisconnectContentDescription != null
                ) {
                    ConnectDisconnectSlot(
                        onClick = topBar.connectDisconnectOnClick,
                        contentDescription = topBar.connectDisconnectContentDescription,
                        tag = topBar.connectDisconnectTag,
                    )
                } else null,
            )
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}
