package dev.caraalink.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedometerCircleSizeTest {

    @Test
    fun portraitAndLandscapeUseSharedDashboardSizes() {
        assertEquals(200.dp, speedometerCircleSize(isLandscape = false))
        assertEquals(260.dp, speedometerCircleSize(isLandscape = true))
    }
}
