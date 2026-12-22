package dev.caraalink.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

    @Test
    fun `supported tags stay canonical`() {
        assertEquals("en", AppSettings.normalizeLanguage("en"))
        assertEquals("in", AppSettings.normalizeLanguage("id"))
    }

    @Test
    fun `legacy in preference migrates to in`() {
        // Older builds persisted "in" or "id"; both normalize to "in".
        assertEquals("in", AppSettings.normalizeLanguage("in"))
        assertEquals("in", AppSettings.normalizeLanguage("ID"))
    }

    @Test
    fun `unset or unknown values mean follow system`() {
        assertEquals("", AppSettings.normalizeLanguage(null))
        assertEquals("", AppSettings.normalizeLanguage(""))
        assertEquals("", AppSettings.normalizeLanguage("ar"))
    }
}
