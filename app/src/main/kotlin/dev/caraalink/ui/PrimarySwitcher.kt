package dev.caraalink.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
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

/** Switcher 2 atau 3 mode di top bar: Qibla hanya muncul bila toggle aktif. */
@Composable
internal fun PrimaryModeSwitcher(
    activePage: PrimaryPage,
    qiblaEnabled: Boolean,
    onSelectPage: (PrimaryPage) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // HOME_OPEN_CONNECTED tetap menjadi tag tombol Home <-> Dasbor yang
        // dipakai tes alur existing: di Home ada di tombol Dasbor, di Dasbor
        // ada di tombol Home.
        val homeTag = if (activePage == PrimaryPage.DASHBOARD) {
            UiTags.HOME_OPEN_CONNECTED
        } else {
            UiTags.SWITCH_HOME
        }
        val homeDescription = stringResource(
            if (activePage == PrimaryPage.DASHBOARD) R.string.home_back_to_home else R.string.switch_home,
        )
        ModeIconButton(
            selected = activePage == PrimaryPage.HOME,
            tag = homeTag,
            contentDescription = homeDescription,
            onClick = { onSelectPage(PrimaryPage.HOME) },
        ) {
            Icon(Icons.Rounded.Home, contentDescription = it, tint = Dash.teal)
        }
        val dashboardTag = if (activePage == PrimaryPage.HOME) {
            UiTags.HOME_OPEN_CONNECTED
        } else {
            UiTags.SWITCH_DASHBOARD
        }
        val dashboardDescription = stringResource(
            if (activePage == PrimaryPage.HOME) R.string.home_open_connected else R.string.switch_dashboard,
        )
        ModeIconButton(
            selected = activePage == PrimaryPage.DASHBOARD,
            tag = dashboardTag,
            contentDescription = dashboardDescription,
            onClick = { onSelectPage(PrimaryPage.DASHBOARD) },
        ) {
            Icon(painterResource(R.drawable.ic_launcher_foreground), contentDescription = it, tint = Dash.teal)
        }
        if (qiblaEnabled) {
            val qiblaDescription = stringResource(R.string.switch_qibla)
            ModeIconButton(
                selected = activePage == PrimaryPage.QIBLA,
                tag = UiTags.SWITCH_QIBLA,
                contentDescription = qiblaDescription,
                onClick = { onSelectPage(PrimaryPage.QIBLA) },
            ) {
                Icon(painterResource(R.drawable.ic_qibla), contentDescription = it, tint = Dash.teal)
            }
        }
    }
}

@Composable
private fun ModeIconButton(
    selected: Boolean,
    tag: String,
    contentDescription: String,
    onClick: () -> Unit,
    icon: @Composable (String) -> Unit,
) {
    OutlinedIconButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        border = BorderStroke(1.dp, if (selected) Dash.teal else MaterialTheme.colorScheme.outlineVariant),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            containerColor = if (selected) Dash.teal.copy(alpha = 0.18f) else Color.Transparent,
        ),
    ) {
        icon(contentDescription)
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
