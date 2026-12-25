package dev.caraalink.ui

import androidx.compose.ui.graphics.Color

private const val COMPASS_BLUE_LIGHT_VALUE = 0xFF42A5F5L
private const val COMPASS_BLUE_DARK_VALUE = 0xFF1565C0L
private const val COMPASS_BLUE_BORDER_VALUE = 0xFF90CAF9L
private const val MODE_BLUE_VALUE = 0xFF2196F3L

/** Blue palette shared by the compass and the speedometer disc fill. */
internal val COMPASS_BLUE_LIGHT = Color(COMPASS_BLUE_LIGHT_VALUE)
internal val COMPASS_BLUE_DARK = Color(COMPASS_BLUE_DARK_VALUE)
internal val COMPASS_BLUE_BORDER = Color(COMPASS_BLUE_BORDER_VALUE)

/** Blue used for the connectivity mode tile. */
internal val ModeBlue = Color(MODE_BLUE_VALUE)
