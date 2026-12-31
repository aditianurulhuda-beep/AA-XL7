package dev.caraalink.settings

import dev.caraalink.target.TargetDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TargetHistorySettingsTest {

    private val app get() = RuntimeEnvironment.getApplication()

    private fun dest(name: String, lat: Double = 1.0, lon: Double = 2.0) = TargetDestination(name, lat, lon)

    @Test
    fun addAppendsNewestFirstAndCapsAtTen() {
        clearAll()
        repeat(15) { i ->
            assertTrue(TargetHistorySettings.add(app, dest("P$i", lat = i.toDouble(), lon = i.toDouble())))
        }
        val all = TargetHistorySettings.all(app)
        assertEquals(TargetHistorySettings.MAX_ENTRIES, all.size)
        assertEquals("P14", all.first().name)
        assertEquals("P5", all.last().name)
    }

    @Test
    fun reSharingNewestPlaceDoesNotDuplicate() {
        clearAll()
        val d = dest("Monas")
        TargetHistorySettings.add(app, d)
        TargetHistorySettings.add(app, d)
        assertEquals(1, TargetHistorySettings.all(app).size)
    }

    @Test
    fun sameCoordinatesUnderDifferentNameIsStillDuplicate() {
        clearAll()
        TargetHistorySettings.add(app, dest("A", 1.0, 2.0))
        TargetHistorySettings.add(app, dest("B", 1.0, 2.0))
        assertEquals(1, TargetHistorySettings.all(app).size)
    }

    @Test
    fun invalidCoordinatesAreRejected() {
        clearAll()
        assertFalse(TargetHistorySettings.add(app, dest("Bad", 95.0, 106.0)))
        assertTrue(TargetHistorySettings.all(app).isEmpty())
    }

    @Test
    fun pinnedEntrySurvivesTrim() {
        clearAll()
        repeat(10) { i -> TargetHistorySettings.add(app, dest("U$i", i.toDouble(), i.toDouble())) }
        val pinnedName = TargetHistorySettings.all(app).last().name // oldest, P0
        TargetHistorySettings.setPinned(app, pinnedName, true)

        repeat(5) { i -> TargetHistorySettings.add(app, dest("N$i", 100.0 + i, 200.0 + i)) }

        val all = TargetHistorySettings.all(app)
        assertEquals(TargetHistorySettings.MAX_ENTRIES, all.size)
        assertTrue(all.any { it.name == pinnedName && it.pinned })
        // 10 pins-worth of room is not forced: pins kept, unpinned newest kept.
        assertTrue(all.count { it.pinned } == 1)
    }

    @Test
    fun pinThenAddKeepsPinAndAddsNewest() {
        clearAll()
        repeat(10) { i -> TargetHistorySettings.add(app, dest("U$i", i.toDouble(), i.toDouble())) }
        TargetHistorySettings.setPinned(app, "U9", true)

        repeat(1) { TargetHistorySettings.add(app, dest("New", 50.0, 60.0)) }

        val all = TargetHistorySettings.all(app)
        assertEquals(TargetHistorySettings.MAX_ENTRIES, all.size)
        assertEquals("New", all.first().name)
        assertTrue(all.any { it.name == "U9" && it.pinned })
    }

    @Test
    fun allPinnedListIsBoundedAndOldestPinsDropped() {
        clearAll()
        repeat(12) { i ->
            TargetHistorySettings.add(app, dest("U$i", i.toDouble(), i.toDouble()))
            TargetHistorySettings.setPinned(app, "U$i", true)
        }
        val all = TargetHistorySettings.all(app)
        assertEquals(TargetHistorySettings.MAX_ENTRIES, all.size)
        // Oldest pins are dropped first, so the newest remaining pin leads.
        assertEquals("U9", all.first().name)
        assertFalse(all.any { it.name == "U11" || it.name == "U10" })
        assertTrue(all.all { it.pinned })
    }

    @Test
    fun removeDeletesOnlyThatEntry() {
        clearAll()
        repeat(3) { i -> TargetHistorySettings.add(app, dest("P$i", i.toDouble(), i.toDouble())) }
        val remaining = TargetHistorySettings.remove(app, "P1")
        assertEquals(listOf("P2", "P0"), remaining.map { it.name })
        assertEquals(2, TargetHistorySettings.all(app).size)
    }

    @Test
    fun setPinnedToggles() {
        clearAll()
        TargetHistorySettings.add(app, dest("Monas"))
        val pinned = TargetHistorySettings.setPinned(app, "Monas", true)
        assertTrue(pinned.single().pinned)
        val unpinned = TargetHistorySettings.setPinned(app, "Monas", false)
        assertFalse(unpinned.single().pinned)
    }

    @Test
    fun clearAllRemovesEverything() {
        clearAll()
        repeat(4) { i -> TargetHistorySettings.add(app, dest("P$i", i.toDouble(), i.toDouble())) }
        TargetHistorySettings.clear(app, keepPinned = false)
        assertTrue(TargetHistorySettings.all(app).isEmpty())
    }

    @Test
    fun clearKeepsPinsOnly() {
        clearAll()
        repeat(3) { i -> TargetHistorySettings.add(app, dest("P$i", i.toDouble(), i.toDouble())) }
        TargetHistorySettings.setPinned(app, "P2", true)
        TargetHistorySettings.clear(app, keepPinned = true)
        val all = TargetHistorySettings.all(app)
        assertEquals(1, all.size)
        assertEquals("P2", all.single().name)
    }

    @Test
    fun corruptJsonIsRecoveredByDroppingIt() {
        clearAll()
        app.getSharedPreferences("target_history", android.content.Context.MODE_PRIVATE)
            .edit().putString("entries", "{not json").apply()
        assertTrue(TargetHistorySettings.all(app).isEmpty())
        // Recovery rewrote the key instead of leaving the corrupt payload.
        assertNull(app.getSharedPreferences("target_history", android.content.Context.MODE_PRIVATE)
            .getString("entries", null))
    }

    private fun clearAll() {
        TargetHistorySettings.clear(app, keepPinned = false)
    }
}