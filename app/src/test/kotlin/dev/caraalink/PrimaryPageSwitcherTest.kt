package dev.caraalink

import dev.caraalink.ui.PrimaryPage
import dev.caraalink.ui.nextPrimaryPage
import org.junit.Assert.assertEquals
import org.junit.Test

class PrimaryPageSwitcherTest {

    @Test
    fun cyclesHomeToMirrorWhenEnabled() {
        assertEquals(PrimaryPage.MIRROR, nextPrimaryPage(PrimaryPage.HOME, qiblaEnabled = false, mirrorEnabled = true))
    }

    @Test
    fun cyclesHomeToDashboardWhenMirrorDisabled() {
        assertEquals(PrimaryPage.DASHBOARD, nextPrimaryPage(PrimaryPage.HOME, qiblaEnabled = false, mirrorEnabled = false))
    }

    @Test
    fun mirrorCyclesToDashboard() {
        assertEquals(PrimaryPage.DASHBOARD, nextPrimaryPage(PrimaryPage.MIRROR, qiblaEnabled = false, mirrorEnabled = true))
    }

    @Test
    fun dashboardCyclesToQiblaWhenEnabled() {
        assertEquals(PrimaryPage.QIBLA, nextPrimaryPage(PrimaryPage.DASHBOARD, qiblaEnabled = true, mirrorEnabled = false))
    }

    @Test
    fun dashboardCyclesToHomeWhenQiblaDisabled() {
        assertEquals(PrimaryPage.HOME, nextPrimaryPage(PrimaryPage.DASHBOARD, qiblaEnabled = false, mirrorEnabled = false))
    }

    @Test
    fun qiblaCyclesToHome() {
        assertEquals(PrimaryPage.HOME, nextPrimaryPage(PrimaryPage.QIBLA, qiblaEnabled = true, mirrorEnabled = false))
    }

    @Test
    fun fullOrderHomeMirrorDashboardQibla() {
        var page = PrimaryPage.HOME
        page = nextPrimaryPage(page, qiblaEnabled = true, mirrorEnabled = true)
        assertEquals(PrimaryPage.MIRROR, page)
        page = nextPrimaryPage(page, qiblaEnabled = true, mirrorEnabled = true)
        assertEquals(PrimaryPage.DASHBOARD, page)
        page = nextPrimaryPage(page, qiblaEnabled = true, mirrorEnabled = true)
        assertEquals(PrimaryPage.QIBLA, page)
        page = nextPrimaryPage(page, qiblaEnabled = true, mirrorEnabled = true)
        assertEquals(PrimaryPage.HOME, page)
    }
}
