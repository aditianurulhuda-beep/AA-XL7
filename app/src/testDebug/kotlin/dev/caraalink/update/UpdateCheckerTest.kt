package dev.caraalink.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.caraalink.settings.UpdateSettings
import dev.caraalink.settings.PreferenceKeys
import dev.caraalink.settings.edit
import dev.caraalink.settings.prefs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateCheckerTest {

    @Test
    fun singleApkAssetResolves() {
        val release = JSONObject(
            """{"assets":[
                {"name":"notes.zip","browser_download_url":"https://example/notes.zip"},
                {"name":"app.apk","browser_download_url":"https://example/app.apk"}
            ]}""",
        )
        assertEquals("https://example/app.apk", UpdateChecker.apkAssetUrl(release))
    }

    @Test
    fun prefersRebrandedAssetWhenBothAttached() {
        val release = JSONObject(
            """{"assets":[
                {"name":"AA-XL7.apk","browser_download_url":"https://example/legacy.apk"},
                {"name":"XL7-Assistant.apk","browser_download_url":"https://example/rebranded.apk"}
            ]}""",
        )
        assertEquals("https://example/rebranded.apk", UpdateChecker.apkAssetUrl(release))
    }

    @Test
    fun anyApkAssetResolves() {
        val release = JSONObject(
            """{"assets":[
                {"name":"app.apk","browser_download_url":"https://example/app.apk"}
            ]}""",
        )
        assertEquals("https://example/app.apk", UpdateChecker.apkAssetUrl(release))
    }

    @Test
    fun noApkAssetMeansNoDownloadUrl() {
        val release = JSONObject(
            """{"assets":[{"name":"notes.zip","browser_download_url":"https://example/notes.zip"}]}""",
        )
        assertNull(UpdateChecker.apkAssetUrl(release))
    }

    @Test
    fun missingOrEmptyAssetsMeansNoDownloadUrl() {
        assertNull(UpdateChecker.apkAssetUrl(JSONObject("{}")))
        assertNull(UpdateChecker.apkAssetUrl(JSONObject("""{"assets":[]}""")))
    }

    @Test
    fun automaticCheckIsDueOnlyAfterSevenDays() {
        val lastCheckMs = 1_000_000L
        val interval = UpdateChecker.AUTO_CHECK_INTERVAL_MS
        assertFalse(UpdateChecker.isUpdateCheckDue(lastCheckMs + interval - 1, lastCheckMs))
        assertTrue(UpdateChecker.isUpdateCheckDue(lastCheckMs + interval, lastCheckMs))
        assertTrue(UpdateChecker.isUpdateCheckDue(lastCheckMs + interval + 1_000L, lastCheckMs))
    }

    @Test
    fun automaticCheckIsDueWhenNeverCheckedAndNotWhenClockMovesBack() {
        assertTrue(UpdateChecker.isUpdateCheckDue(10_000L, 0L))
        assertFalse(UpdateChecker.isUpdateCheckDue(5_000L, 10_000L))
    }

    @Test
    fun lastCheckTimeIsPersisted() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        UpdateSettings.setLastUpdateCheckMs(context, 42L)
        assertEquals(42L, UpdateSettings.lastUpdateCheckMs(context))
    }

    @Test
    fun legacyOptOutStaysOptedOutAfterMigration() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        prefs(context).edit {
            remove(PreferenceKeys.LAST_UPDATE_CHECK_MS)
            putBoolean(PreferenceKeys.LEGACY_UPDATE_AUTO_CHECK, false)
        }
        UpdateSettings.migrateLegacyUpdateOptOut(context)
        val lastCheckMs = UpdateSettings.lastUpdateCheckMs(context)
        assertEquals(Long.MAX_VALUE, lastCheckMs)
        assertFalse(UpdateChecker.isUpdateCheckDue(System.currentTimeMillis(), lastCheckMs))
    }
}
