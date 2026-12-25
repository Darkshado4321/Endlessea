package dev.endlesssea.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressiveSettingsRoutingTest {

    @Test
    fun dataSearchOpensTheSectionContainingTheResult() {
        assertEquals("backup", dataSettingsPartForHighlight("settings_auto_local_backup_switch"))
        assertEquals("privacy", dataSettingsPartForHighlight("settings_block_capture_switch"))
        assertEquals("maintenance", dataSettingsPartForHighlight("settings_clear_cache_row"))
    }

    @Test
    fun sourceSearchOpensTheSectionContainingTheResult() {
        assertEquals("repos", sourcesSettingsPartForHighlight("settings_add_repo_btn"))
        assertEquals("behavior", sourcesSettingsPartForHighlight("settings_ask_server_switch"))
        assertEquals("visibility", sourcesSettingsPartForHighlight("settings_sources_show_all"))
    }

    @Test
    fun downloadAndLibrarySearchOpenProgressiveSections() {
        assertEquals("storage", downloadsSettingsPartForHighlight("downloads_wifi_only_switch"))
        assertEquals("network", downloadsSettingsPartForHighlight("settings_net_proxy_card"))
        assertEquals("activity", librarySettingsPartForHighlight("settings_manage_genres_row"))
        assertEquals("local", librarySettingsPartForHighlight("settings_local_history_switch"))
        assertEquals("services", librarySettingsPartForHighlight("settings_airing_notifications_switch"))
        assertEquals("profiles", librarySettingsPartForHighlight("profile_privacy_toggle"))
    }

    @Test
    fun diagnosticSearchTargetsTheScreenThatActuallyContainsIt() {
        val diagnostic = SettingsSearchIndex.entries.first { it.id == "data_diagnostics" }
        val updater = SettingsSearchIndex.entries.first { it.id == "data_auto_update" }
        assertEquals("about", diagnostic.doorId)
        assertEquals("about", updater.doorId)
    }

    @Test
    fun advancedPlayerSearchSelectsTheRelevantToolFamily() {
        assertEquals("video", playerExtraPartForHighlight(null))
        assertEquals("audio", playerExtraPartForHighlight("player_extra_visualizer"))
        assertEquals("hud", playerExtraPartForHighlight("player_extra_hud"))
        assertEquals("subtitles", playerExtraPartForHighlight("settings_subtitle_keys_card"))
        assertEquals("subtitles", playerExtraPartForHighlight("player_extra_subtitles_hud"))
        assertEquals("advanced", playerExtraPartForHighlight("player_extra_mpv"))
    }
}
