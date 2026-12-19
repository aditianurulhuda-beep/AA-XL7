package dev.caraalink.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class UiTagsTest {

    @Test
    fun tagsAreNonBlank() {
        assertTrue(UiTags.HOME_SCREEN.isNotBlank())
        assertTrue(UiTags.SETTINGS_SCREEN.isNotBlank())
        assertTrue(UiTags.SETUP_SCREEN.isNotBlank())
    }
}