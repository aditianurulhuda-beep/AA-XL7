package dev.caraalink.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import dev.aditixl7.R
import dev.caraalink.connection.ConnectionSnapshot
import kotlinx.coroutines.flow.StateFlow
import dev.caraalink.ui.theme.Dash

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreenContent(
    layout: HomeLayoutParams,
    isLandscape: Boolean,
) {
    Column(
        Modifier
            .fillMaxSize()
            .testTag(UiTags.HOME_SCREEN)
            .dashGlow()
            .systemBarsPadding(),
    ) {
        DashTopBar(
            activePage = PrimaryPage.HOME,
            modes = TopBarModes(
                qiblaEnabled = layout.primaryModeActions.qiblaEnabled,
                mirrorEnabled = layout.primaryModeActions.mirrorEnabled,
            ),
            onOpenSettings = layout.onOpenSettings,
            onSelectPage = { page ->
                when (page) {
                    PrimaryPage.HOME -> Unit
                    PrimaryPage.DASHBOARD -> layout.primaryModeActions.onOpenDashboard()
                    PrimaryPage.QIBLA -> layout.primaryModeActions.onOpenQibla()
                    PrimaryPage.MIRROR -> layout.primaryModeActions.onOpenMirror()
                }
            },
        )
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(Modifier.fillMaxSize()) {
                if (isLandscape) {
                    HomeLandscapeLayout(layout)
                } else {
                    HomePortraitLayout(layout)
                }
            }
            Column(
                Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
            ) {
                OutlinedIconButton(
                    onClick = {
                        layout.onMirrorEnabledChange(!layout.primaryModeActions.mirrorEnabled)
                    },
                    modifier = Modifier
                        .padding(end = 12.dp, top = 4.dp, bottom = 4.dp)
                        .testTag(UiTags.HOME_MIRROR_TOGGLE),
                    border = BorderStroke(1.dp, Dash.teal),
                    shape = CircleShape,
                ) {
                    Icon(
                        painter = painterResource(
                            if (layout.primaryModeActions.mirrorEnabled) {
                                R.drawable.ic_head_unit
                            } else {
                                R.drawable.ic_car
                            },
                        ),
                        contentDescription = if (layout.primaryModeActions.mirrorEnabled) {
                            stringResource(R.string.settings_mirror_mode)
                        } else {
                            stringResource(R.string.home_open_connected)
                        },
                        tint = Dash.teal,
                    )
                }
            }
        }
    }
}

internal data class HomeLayoutParams(
    val modeTilesUi: ModeTilesUi,
    val displayState: HomeState,
    val missingText: String?,
    val hotspotHint: Boolean,
    val homeTitle: String,
    val onRingTap: (HomeState) -> Unit,
    val hintRes: Int?,
    val connection: ConnectionSnapshot,
    val onOpenSettings: () -> Unit,
    val speedKmhFlow: StateFlow<Float>?,
    val primaryModeActions: PrimaryModeActions,
    val onMirrorEnabledChange: (Boolean) -> Unit = {},
    val onOpenSelfDiagnosis: () -> Unit = {},
)

@Composable
private fun ColumnScope.HomeLandscapeLayout(p: HomeLayoutParams) {
    Row(
        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            HomeControls(
                ui = p.modeTilesUi,
                state = p.displayState,
                hintRes = null,
                portrait = false,
                onOpenSelfDiagnosis = p.onOpenSelfDiagnosis,
            )
        }
        Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            RingTitleBlock(
                p = p,
                hintRes = null,
            )
        }
    }
}

@Composable
private fun ColumnScope.HomePortraitLayout(p: HomeLayoutParams) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(20.dp))
        RingTitleBlock(p = p)
        Spacer(Modifier.height(24.dp))
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HomeControls(
            ui = p.modeTilesUi,
            state = p.displayState,
            hintRes = null,
            portrait = true,
            onOpenSelfDiagnosis = p.onOpenSelfDiagnosis,
        )
    }
}
