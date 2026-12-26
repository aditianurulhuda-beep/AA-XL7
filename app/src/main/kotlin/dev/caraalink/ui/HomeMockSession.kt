package dev.caraalink.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

private const val MOCK_SEARCH_DELAY_MS = 2_000L
private const val MOCK_CONNECT_DELAY_MS = 1_000L

@Composable
internal fun HomeMockSessionEffects(
    mockMode: Boolean,
    mockSessionState: HomeState?,
    serverRunningState: Boolean?,
) {
    LaunchedEffect(mockSessionState, mockMode) {
        if (!mockMode) {
            MockLinkSessionHolder.state = null
            return@LaunchedEffect
        }
        val delayMs = when (mockSessionState) {
            HomeState.SEARCHING -> MOCK_SEARCH_DELAY_MS
            HomeState.CONNECTING -> MOCK_CONNECT_DELAY_MS
            else -> return@LaunchedEffect
        }
        delay(delayMs)
        MockLinkSessionHolder.state = nextMockSessionState(mockSessionState) ?: return@LaunchedEffect
    }
    LaunchedEffect(mockSessionState, serverRunningState) {
        if (mockSessionState == null) {
            MockLinkSessionHolder.sawServerRunning = false
            return@LaunchedEffect
        }
        if (serverRunningState == true) {
            MockLinkSessionHolder.sawServerRunning = true
        } else if (serverStoppedDuringSession(MockLinkSessionHolder.sawServerRunning, serverRunningState)) {
            MockLinkSessionHolder.state = null
        }
    }
}
