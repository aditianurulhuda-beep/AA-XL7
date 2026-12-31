package dev.caraalink.settings

import android.content.Context
import dev.caraalink.target.TargetDestination
import dev.caraalink.target.isValidCoordinates
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.abs

/**
 * Memory of destinations the user shared (or re-shared) into the app, newest
 * first, capped at [MAX_ENTRIES].
 *
 * The active destination stays a separate one-key preference so the dashboard
 * keeps reading exactly the three keys it already uses; this list is the
 * "use again" shortcut.
 *
 * Entries are keyed by name + coordinates (never by name alone), so two
 * shares that fall back to the same default name stay distinct rows.
 *
 * Entries carry [TargetHistoryEntry.pinned]. The cap never drops a pinned
 * entry while any unpinned entry can be removed instead; a list made entirely
 * of pins and still over the cap keeps the oldest pins, so the list stays
 * bounded.
 */
object TargetHistorySettings {

    private const val TAG = "TargetHistorySettings"

    /** Hard cap on stored entries; pinned entries count against it. */
    const val MAX_ENTRIES = 10

    /** Coordinates within this distance (degrees, ~1 m) count as the same place. */
    private const val SAME_PLACE_EPSILON = 1e-5

    private const val KEY_NAME = "name"
    private const val KEY_LAT = "lat"
    private const val KEY_LON = "lon"
    private const val KEY_PINNED = "pinned"

    data class TargetHistoryEntry(
        val name: String,
        val latitude: Double,
        val longitude: Double,
        val pinned: Boolean = false,
    ) {
        fun toTargetDestination() = TargetDestination(name, latitude, longitude)

        /** Identity of a row: name + exact coordinates, ignoring the pin flag. */
        fun samePlace(other: TargetHistoryEntry): Boolean =
            name == other.name && latitude == other.latitude && longitude == other.longitude
    }

    /**
     * Records [destination] as the newest entry.
     *
     * A share with the same coordinates as the newest entry is a no-op (true),
     * so re-sharing the same place does not push duplicates to the top. Invalid
     * coordinates are rejected (false) and stored nowhere.
     */
    fun add(context: Context, destination: TargetDestination): Boolean {
        if (!isValidCoordinates(destination.latitude, destination.longitude)) return false
        val prefs = prefs(context)
        val entries = read(prefs)
        val updated = if (hasNewestSamePlace(entries, destination)) {
            entries
        } else {
            listOf(
                TargetHistoryEntry(
                    destination.name,
                    destination.latitude,
                    destination.longitude,
                    pinned = false,
                ),
            ) + entries
        }
        write(prefs, enforceCap(updated))
        return true
    }

    private fun hasNewestSamePlace(
        entries: List<TargetHistoryEntry>,
        destination: TargetDestination,
    ): Boolean {
        val newest = entries.firstOrNull() ?: return false
        return abs(newest.latitude - destination.latitude) <= SAME_PLACE_EPSILON &&
            abs(newest.longitude - destination.longitude) <= SAME_PLACE_EPSILON
    }

    fun all(context: Context): List<TargetHistoryEntry> = read(prefs(context))

    /** Removes the entry matching [entry] (name + coordinates) and returns the list. */
    fun remove(context: Context, entry: TargetHistoryEntry): List<TargetHistoryEntry> {
        val prefs = prefs(context)
        val updated = read(prefs).filterNot { it.samePlace(entry) }
        write(prefs, updated)
        return updated
    }

    /** Sets or clears the pin flag on the entry matching [entry] (name + coordinates). */
    fun setPinned(
        context: Context,
        entry: TargetHistoryEntry,
        pinned: Boolean,
    ): List<TargetHistoryEntry> {
        val prefs = prefs(context)
        val entries = read(prefs)
        if (entries.none { it.samePlace(entry) }) return entries
        val updated = entries.map { if (it.samePlace(entry)) it.copy(pinned = pinned) else it }
        write(prefs, updated)
        return updated
    }

    /** Removes every unpinned entry; pinned entries are kept. */
    fun clear(context: Context) {
        val prefs = prefs(context)
        write(prefs, read(prefs).filter { it.pinned })
    }

    /** Keeps the newest [MAX_ENTRIES] entries: drops the oldest unpinned entries
     *  first; only if every remaining entry is pinned does it drop the oldest
     *  pins. Order (newest first) is preserved, and duplicates are dropped one
     *  index at a time so identical rows do not vanish together. */
    private fun enforceCap(entries: List<TargetHistoryEntry>): List<TargetHistoryEntry> {
        if (entries.size <= MAX_ENTRIES) return entries
        val dropCount = entries.size - MAX_ENTRIES
        // Walk from the oldest end, taking unpinned rows before pinned ones.
        val fromOldest = entries.indices.reversed()
        val dropOrder = fromOldest.filter { !entries[it].pinned } +
            fromOldest.filter { entries[it].pinned }
        val dropped = dropOrder.take(dropCount).toSet()
        return entries.filterIndexed { index, _ -> index !in dropped }
    }

    private fun read(prefs: android.content.SharedPreferences): List<TargetHistoryEntry> {
        val raw = prefs.getString(PreferenceKeys.TARGET_HISTORY, null) ?: return emptyList()
        return parseArrayOrNull(raw)?.let(::parseEntries) ?: dropCorrupt(prefs)
    }

    private fun dropCorrupt(prefs: android.content.SharedPreferences): List<TargetHistoryEntry> {
        // Corrupt payload: drop it rather than crash, matching the
        // recovery behaviour of ConnectionHistory.
        android.util.Log.w(TAG, "corrupt target history, starting fresh")
        prefs.edit().remove(PreferenceKeys.TARGET_HISTORY).apply()
        return emptyList()
    }

    private fun parseArrayOrNull(raw: String): JSONArray? = try {
        JSONArray(raw)
    } catch (e: JSONException) {
        android.util.Log.w(TAG, "cannot parse target history JSON: ${e.message}")
        null
    }

    private fun parseEntries(array: JSONArray): List<TargetHistoryEntry> {
        val out = ArrayList<TargetHistoryEntry>(array.length())
        for (i in 0 until array.length()) {
            val entry = parseEntry(array.optJSONObject(i)) ?: continue
            out.add(entry)
        }
        return out
    }

    private fun parseEntry(o: JSONObject?): TargetHistoryEntry? {
        val obj = o ?: return null
        val name = obj.optString(KEY_NAME).trim()
        val lat = obj.optDouble(KEY_LAT, Double.NaN)
        val lon = obj.optDouble(KEY_LON, Double.NaN)
        return if (name.isEmpty() || !isValidCoordinates(lat, lon)) {
            null
        } else {
            TargetHistoryEntry(name, lat, lon, obj.optBoolean(KEY_PINNED, false))
        }
    }

    private fun write(prefs: android.content.SharedPreferences, entries: List<TargetHistoryEntry>) {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(
                JSONObject().apply {
                    put(KEY_NAME, e.name)
                    put(KEY_LAT, e.latitude)
                    put(KEY_LON, e.longitude)
                    put(KEY_PINNED, e.pinned)
                },
            )
        }
        prefs.edit().putString(PreferenceKeys.TARGET_HISTORY, array.toString()).apply()
    }
}
