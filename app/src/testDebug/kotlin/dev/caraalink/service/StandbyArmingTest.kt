package dev.caraalink.service

import dev.caraalink.settings.StandbySettings

import dev.caraalink.connection.ConnectionStateHolder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StandbyArmingTest {

    private val context = RuntimeEnvironment.getApplication()
    private val policy = mock(ForegroundTypePolicy::class.java)
    private val watcher = mock(StandbyWatcher::class.java)
    private val notifier = mock(FgsStatusNotifier::class.java)

    @After
    fun reset() {
        ConnectionStateHolder.update { it.copy() }
    }

    private fun newArming(initialMode: Boolean = false): Pair<StandbyArming, () -> Boolean> {
        var mode = initialMode
        val arming = StandbyArming(
            context,
            setStandbyMode = { mode = it },
            isStandbyMode = { mode },
            foregroundPolicy = policy,
            standbyWatcher = watcher,
            statusNotifier = notifier,
        )
        return arming to { mode }
    }

    @Test
    fun enableArmsStandbyAndResetsFailures() {
        val (arming, mode) = newArming(initialMode = false)

        arming.enable()

        assertTrue(mode())
        assertTrue(StandbySettings.standbyEnabled(context))
        assertEquals(0, StandbySettings.standbyFailures(context))
        verify(policy).startSession(true)
        verify(watcher).register()
        verify(watcher).maybeTrigger()
        verify(notifier).resetQsTileKey()
        verify(notifier).syncQsTile(ConnectionStateHolder.snapshot)
    }

    @Test
    fun disableDisarmsStandbyAndResetsFailures() {
        val (arming, mode) = newArming(initialMode = true)
        StandbySettings.setStandbyEnabled(context, true)
        StandbySettings.setStandbyFailures(context, 3)

        arming.disable()

        assertFalse(mode())
        assertFalse(StandbySettings.standbyEnabled(context))
        assertEquals(0, StandbySettings.standbyFailures(context))
        verify(watcher).unregister()
        verify(notifier).resetQsTileKey()
        verify(notifier).syncQsTile(ConnectionStateHolder.snapshot)
    }
}
