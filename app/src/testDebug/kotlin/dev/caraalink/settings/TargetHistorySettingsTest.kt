package dev.caraalink.settings

import dev.caraalink.target.TargetDestination
import org.json.JSONArray
import org.json.JSONObject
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

    private fun entryNamed(name: String) = TargetHistorySettings.all(app).first { it.name == name }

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
    fun nearIdenticalCoordinatesAreStillDuplicate() {
        clearAll()
        TargetHistorySettings.add(app, dest("Monas", -6.1753924, 106.8271528))
        TargetHistorySettings.add(app, dest("Monas", -6.1753925, 106.8271529))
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
        val pinnedEntry = TargetHistorySettings.all(app).last().copy(pinned = true) // oldest, U0
        TargetHistorySettings.setPinned(app, pinnedEntry, true)

        repeat(5) { i -> TargetHistorySettings.add(app, dest("N$i", 100.0 + i, 200.0 + i)) }

        val all = TargetHistorySettings.all(app)
        assertEquals(TargetHistorySettings.MAX_ENTRIES, all.size)
        assertTrue(all.any { it.name == pinnedEntry.name && it.pinned })
        assertTrue(all.count { it.pinned } == 1)
    }

    @Test
    fun pinThenAddKeepsPinAndAddsNewest() {
        clearAll()
        repeat(10) { i -> TargetHistorySettings.add(app, dest("U$i", i.toDouble(), i.toDouble())) }
        TargetHistorySettings.setPinned(app, entryNamed("U9"), true)

        TargetHistorySettings.add(app, dest("New", 50.0, 60.0))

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
            TargetHistorySettings.setPinned(
                app,
                TargetHistorySettings.TargetHistoryEntry("U$i", i.toDouble(), i.toDouble()),
                true,
            )
        }
        val all = TargetHistorySettings.all(app)
        assertEquals(TargetHistorySettings.MAX_ENTRIES, all.size)
        // All 10 kept entries are pinned; the unpinned additions past the cap
        // are dropped rather than evicting a pin.
        assertEquals("U9", all.first().name)
        assertFalse(all.any { it.name == "U11" || it.name == "U10" })
        assertTrue(all.all { it.pinned })
    }

    @Test
    fun capDropsIdenticalRowsOneAtIndex() {
        clearAll()
        // Two identical rows sit at the oldest end and one at the newest end.
        // A Set<Record> drop list would also remove the surviving newest row.
        val json = JSONArray()
        json.put(
            JSONObject().apply {
                put("name", "Same")
                put("lat", 1.0)
                put("lon", 2.0)
                put("pinned", false)
            },
        )
        repeat(10) { i ->
            json.put(
                JSONObject().apply {
                    put("name", "U$i")
                    put("lat", 10.0 + i)
                    put("lon", 10.0 + i)
                    put("pinned", false)
                },
            )
        }
        repeat(2) {
            json.put(
                JSONObject().apply {
                    put("name", "Same")
                    put("lat", 1.0)
                    put("lon", 2.0)
                    put("pinned", false)
                },
            )
        }
        prefs(app).edit().putString(PreferenceKeys.TARGET_HISTORY, json.toString()).apply()

        TargetHistorySettings.add(app, dest("Newest", 9.0, 9.0))

        val all = TargetHistorySettings.all(app)
        assertEquals(TargetHistorySettings.MAX_ENTRIES, all.size)
        assertEquals("Newest", all.first().name)
        assertEquals(1, all.count { it.name == "Same" })
    }

    @Test
    fun removeDeletesOnlyTheSelectedRow() {
        clearAll()
        repeat(3) { i -> TargetHistorySettings.add(app, dest("P$i", i.toDouble(), i.toDouble())) }
        val remaining = TargetHistorySettings.remove(app, entryNamed("P1"))
        assertEquals(listOf("P2", "P0"), remaining.map { it.name })
        assertEquals(2, TargetHistorySettings.all(app).size)
    }

    @Test
    fun sameNameDifferentCoordinatesAreSeparateRows() {
        clearAll()
        TargetHistorySettings.add(app, dest("Destination", 1.0, 2.0))
        TargetHistorySettings.add(app, dest("Destination", 3.0, 4.0))
        assertEquals(2, TargetHistorySettings.all(app).size)
        TargetHistorySettings.remove(app, entryNamed("Destination"))
        assertEquals(listOf(1.0), TargetHistorySettings.all(app).map { it.latitude })
    }

    @Test
    fun setPinnedTogglesOnlyTheSelectedRow() {
        clearAll()
        TargetHistorySettings.add(app, dest("Monas", 1.0, 2.0))
        TargetHistorySettings.add(app, dest("Monas", 3.0, 4.0))
        TargetHistorySettings.setPinned(app, entryNamed("Monas"), true)
        val all = TargetHistorySettings.all(app)
        assertTrue(all.first().pinned)
        assertFalse(all.last().pinned)
        val unpinned = TargetHistorySettings.setPinned(app, all.first(), false)
        assertFalse(unpinned.first().pinned)
    }

    @Test
    fun clearKeepsPinsOnly() {
        clearAll()
        repeat(3) { i -> TargetHistorySettings.add(app, dest("P$i", i.toDouble(), i.toDouble())) }
        TargetHistorySettings.setPinned(app, entryNamed("P2"), true)
        TargetHistorySettings.clear(app)
        val all = TargetHistorySettings.all(app)
        assertEquals(1, all.size)
        assertEquals("P2", all.single().name)
    }

    @Test
    fun corruptJsonIsRecoveredByDroppingIt() {
        clearAll()
        val prefs = prefs(app)
        prefs.edit().putString(PreferenceKeys.TARGET_HISTORY, "{not json").apply()
        assertTrue(TargetHistorySettings.all(app).isEmpty())
        assertNull(prefs.getString(PreferenceKeys.TARGET_HISTORY, null))
    }

    private fun clearAll() {
        prefs(app).edit().remove(PreferenceKeys.TARGET_HISTORY).apply()
    }
}
