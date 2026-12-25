package dev.caraalink.ui

/**
 * Stable selectors for UI flow tests. Copy and locale change; these do not.
 * Assert on tags, not on English strings, so the ID build stays testable.
 */
object UiTags {
    const val SETUP_SCREEN = "setup_screen"
    const val SETUP_DEV_DONE = "setup_dev_done"
    const val HOME_SCREEN = "home_screen"
    const val HOME_CONNECTED_SCREEN = "home_connected_screen"
    const val HOME_CONNECTED_CAR_NAME = "home_connected_car_name"
    const val HOME_OPEN_CONNECTED = "home_open_connected"
    const val HOME_CLINO = "home_clino"
    const val HOME_CLINO_ZERO = "home_clino_zero"
    const val HOME_COMPASS = "home_compass"
    const val HOME_RING = "home_ring"
    const val HOME_TITLE = "home_title"
    const val HOME_MODE_STATUS = "home_mode_status"
    const val HOME_TILE_AA_SERVER = "home_tile_aa_server"
    const val HOME_TILES_ROW = "home_tiles_row"
    const val HOME_SETTINGS = "home_settings"
    const val HOME_MIRROR_TOGGLE = "home_mirror_toggle"
    const val SETTINGS_SCREEN = "settings_screen"
    const val HELP_SCREEN = "help_screen"
    const val ABOUT_SCREEN = "about_screen"
    const val CHANGELOG_SCREEN = "changelog_screen"
    const val DEV_TOOLS_SCREEN = "dev_tools_screen"
    const val SETTINGS_HELP = "settings_help"
    const val SETTINGS_ABOUT = "settings_about"
    const val SETTINGS_CONNECTION = "settings_connection"
    const val SETTINGS_VIDEO = "settings_video"
    const val SETTINGS_QIBLA_TOGGLE = "settings_qibla_toggle"
    const val QIBLA_SCREEN = "qibla_screen"
    const val HEAD_UNIT_DISPLAY_SCREEN = "head_unit_display_screen"
    const val QIBLA_COMPASS = "qibla_compass"
    const val QIBLA_MARKER = "qibla_marker"
    const val QIBLA_PRAYER_TIMES_WIP = "qibla_prayer_times_wip"
    const val QIBLA_PRAYER_TIMES = "qibla_prayer_times"
    const val QIBLA_PRAYER_TIMES_NOW = "qibla_prayer_times_now"
    const val BACK = "subscreen_back"
}
