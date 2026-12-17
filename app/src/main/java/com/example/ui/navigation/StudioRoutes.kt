package com.example.ui.navigation

sealed class StudioRoute(val route: String) {
    data object Dashboard : StudioRoute("dashboard")
    data object Record : StudioRoute("record")
    data object RoomAnalyzer : StudioRoute("room_analyzer")
    data object DspLab : StudioRoute("dsp_lab")
    data object Daw : StudioRoute("daw")
    data object Spectrum : StudioRoute("spectrum")
    data object QuranAi : StudioRoute("quran_ai")
    data object Mushaf : StudioRoute("mushaf")
    data object Mastering : StudioRoute("mastering")
    data object QuranLibrary : StudioRoute("quran_library")
    data object Projects : StudioRoute("projects")
    data object Reciters : StudioRoute("reciters")
    data object TeamRoles : StudioRoute("team_roles")
    data object ExportCenter : StudioRoute("export_center")
    data object Reports : StudioRoute("reports")
    data object Settings : StudioRoute("settings")
}
