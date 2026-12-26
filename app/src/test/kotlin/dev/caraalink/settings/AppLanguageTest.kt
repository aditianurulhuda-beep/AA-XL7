package dev.caraalink.settings

import dev.caraalink.settings.LanguageSettings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

    @Test
    fun `supported tags stay canonical`() {
        assertEquals("en", LanguageSettings.normalizeLanguage("en"))
        assertEquals("in", LanguageSettings.normalizeLanguage("id"))
    }

    @Test
    fun `legacy in preference migrates to in`() {
        // Older builds persisted "in" or "id"; both normalize to "in".
        assertEquals("in", LanguageSettings.normalizeLanguage("in"))
        assertEquals("in", LanguageSettings.normalizeLanguage("ID"))
    }

    @Test
    fun `unset or unknown values mean follow system`() {
        assertEquals("", LanguageSettings.normalizeLanguage(null))
        assertEquals("", LanguageSettings.normalizeLanguage(""))
        assertEquals("", LanguageSettings.normalizeLanguage("ar"))
    }
}
