package dev.caraalink.settings

import android.content.Context
import dev.caraalink.target.TargetDestination
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Memory of destinations the user shared (or re-shared) into the app, newest
 * first, capped at [MAX_ENTRIES].
 *
 * The active destination stays a separate one-key preference so the dashboard
 * keeps reading exactly the three keys it already uses; this list is the
 * "use again" shortcut.
 *
 * Entries carry [pinned]. The cap never drops a pinned entry while any
 * unpinned entry can be removed instead; a list made entirely of pins and still
 * over the cap keeps the oldest pins, so the list stays bounded.
 */
object TargetHistorySettings {

    private const val PREFS = "target_history"
    private const val KEY = "entries"
    private const val TAG = "TargetHistorySettings"

    /** Maximum latitude in degrees; anything outside is not a real coordinate. */
    private const val MAX_LATITUDE = 90.0
    private const val MIN_LATITUDE = -90.0
    private const val MAX_LONGITUDE = 180.0
    private const val MIN_LONGITUDE = -180.0

    /** Hard cap on stored entries; pinned entries count against it. */
    const val MAX_ENTRIES = 10

    data class TargetHistoryEntry(
        val name: String,
        val latitude: Double,
        val longitude: Double,
        val pinned: Boolean = false,
    ) {
        fun toTargetDestination() = TargetDestination(name, latitude, longitude)
    }

    /** Stored row: same shape as [TargetHistoryEntry] so conversion is trivial. */
    private data class Record(
        val name: String,
        val latitude: Double,
        val longitude: Double,
        val pinned: Boolean,
    ) {
        fun toEntry() = TargetHistoryEntry(name, latitude, longitude, pinned)
    }

    /**
     * Records [destination] as the newest entry.
     *
     * A share with identical coordinates as the newest entry is a no-op (true),
     * so re-sharing the same place does not push duplicates to the top. Invalid
     * coordinates are rejected (false) and stored nowhere.
     */
    fun add(context: Context, destination: TargetDestination): Boolean {
        if (!isValid(destination.latitude, destination.longitude)) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val entries = read(prefs)
        val updated = if (hasNewestSamePlace(entries, destination)) {
            entries
        } else {
            listOf(Record(destination.name, destination.latitude, destination.longitude, false)) + entries
        }
        write(prefs, enforceCap(updated))
        return true
    }

    private fun hasNewestSamePlace(entries: List<Record>, destination: TargetDestination): Boolean {
        val newest = entries.firstOrNull() ?: return false
        return newest.latitude == destination.latitude && newest.longitude == destination.longitude
    }

    fun all(context: Context): List<TargetHistoryEntry> =
        read(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)).map { it.toEntry() }

    /** Removes [name] and returns the resulting list (unchanged when absent). */
    fun remove(context: Context, name: String): List<TargetHistoryEntry> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val updated = read(prefs).filterNot { it.name == name }
        write(prefs, updated)
        return updated.map { it.toEntry() }
    }

    /** Sets or clears the pin flag on the first entry with [name]. */
    fun setPinned(context: Context, name: String, pinned: Boolean): List<TargetHistoryEntry> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val entries = read(prefs)
        if (entries.none { it.name == name }) return entries.map { it.toEntry() }
        val updated = entries.map { if (it.name == name) it.copy(pinned = pinned) else it }
        write(prefs, updated)
        return updated.map { it.toEntry() }
    }

    /**
     * Removes every unpinned entry; pinned entries are kept even beyond the cap.
     * Pass [keepPinned] = false to drop everything (used by "clear all").
     */
    fun clear(context: Context, keepPinned: Boolean = true) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val kept = if (keepPinned) read(prefs).filter { it.pinned } else emptyList()
        write(prefs, kept)
    }

    /** Keeps the newest [MAX_ENTRIES] entries: drops the oldest unpinned entries
     *  first; only if every remaining entry is pinned does it drop the oldest
     *  pins. Order (newest first) is preserved. */
    private fun enforceCap(entries: List<Record>): List<Record> {
        if (entries.size <= MAX_ENTRIES) return entries
        // entries[0] is newest; drop from the oldest end, unpinned first.
        val dropCount = entries.size - MAX_ENTRIES
        val fromOldest = entries.asReversed()
        val unpinnedFromOldest = fromOldest.filterNot { it.pinned }
        val pinsFromOldest = fromOldest.filter { it.pinned }
        val toDrop = (unpinnedFromOldest + pinsFromOldest).take(dropCount).toSet()
        return entries.filterNot { it in toDrop }
    }

    private fun read(prefs: android.content.SharedPreferences): List<Record> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return parseArrayOrNull(raw)?.let(::parseRecords) ?: dropCorrupt(prefs)
    }

    private fun dropCorrupt(prefs: android.content.SharedPreferences): List<Record> {
        // Corrupt payload: drop it rather than crash, matching the
        // recovery behaviour of ConnectionHistory.
        android.util.Log.w(TAG, "corrupt target history, starting fresh")
        prefs.edit().remove(KEY).apply()
        return emptyList()
    }

    private fun parseArrayOrNull(raw: String): JSONArray? = try {
        JSONArray(raw)
    } catch (e: JSONException) {
        android.util.Log.w(TAG, "cannot parse target history JSON: ${e.message}")
        null
    }

    private fun parseRecords(array: JSONArray): List<Record> {
        val out = ArrayList<Record>(array.length())
        for (i in 0 until array.length()) {
            val record = parseRecord(array.optJSONObject(i)) ?: continue
            out.add(record)
        }
        return out
    }

    private fun parseRecord(o: JSONObject?): Record? {
        val name = o?.optString("name")?.trim().orEmpty()
        val coordinates = o?.let {
            parseCoordinates(it.optDouble("lat", Double.NaN), it.optDouble("lon", Double.NaN))
        } ?: return null
        return if (name.isEmpty()) {
            null
        } else {
            Record(name, coordinates.first, coordinates.second, o.optBoolean("pinned", false))
        }
    }

    private fun write(prefs: android.content.SharedPreferences, entries: List<Record>) {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(
                JSONObject().apply {
                    put("name", e.name)
                    put("lat", e.latitude)
                    put("lon", e.longitude)
                    put("pinned", e.pinned)
                },
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private fun isValid(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lon.isFinite() &&
            lat in MIN_LATITUDE..MAX_LATITUDE && lon in MIN_LONGITUDE..MAX_LONGITUDE

    /** Returns null when the coordinates are not usable. */
    private fun parseCoordinates(lat: Double, lon: Double): Pair<Double, Double>? =
        if (isValid(lat, lon)) lat to lon else null
}
