package com.nuvio.tv.ui.screens.settings

internal enum class SettingsRailGroup {
    YOU,
    LOOK,
    WATCH,
    EXTRAS,
    SERVICES,
    SYSTEM
}

// NxS order: what people use most first. Groups only decide where the rail's dividers go.
internal enum class SettingsCategory(val group: SettingsRailGroup) {
    SEARCH(SettingsRailGroup.YOU),
    NXS(SettingsRailGroup.YOU), // Home & Trailers: NxS's own settings, plus Essential / Advanced
    CONTENT_DISCOVERY(SettingsRailGroup.SERVICES), // Add-ons & Sources
    INTEGRATION(SettingsRailGroup.SERVICES), // Connected services: debrid, TMDB, MDBList…
    TRACKING(SettingsRailGroup.SERVICES), // Trakt & watch history
    // Profiles & Sync: Nuvio's profiles, sync to other devices and backups on one page.
    SHARING(SettingsRailGroup.SERVICES),
    ACCOUNT(SettingsRailGroup.SERVICES),
    PROFILES(SettingsRailGroup.SERVICES),
    WATCH_PARTY(SettingsRailGroup.SERVICES),
    PLAYBACK(SettingsRailGroup.WATCH),
    REMOTE_BUTTONS(SettingsRailGroup.WATCH), // Live TV fork
    LIVE_TV(SettingsRailGroup.EXTRAS), // Live TV fork
    ON_DEMAND(SettingsRailGroup.EXTRAS), // Live TV fork
    SPORTS(SettingsRailGroup.EXTRAS), // Live TV fork
    CALENDAR(SettingsRailGroup.EXTRAS), // Live TV fork
    VPN(SettingsRailGroup.EXTRAS),
    SIDE_MENU(SettingsRailGroup.LOOK), // Live TV fork: tabs & features
    APPEARANCE(SettingsRailGroup.LOOK),
    LAYOUT(SettingsRailGroup.LOOK),
    ADVANCED(SettingsRailGroup.SYSTEM),
    ABOUT(SettingsRailGroup.SYSTEM),
    DEBUG(SettingsRailGroup.SYSTEM),
    EXPERIENCE(SettingsRailGroup.SYSTEM)
}

/**
 * NxS hides settings pages that belong to the old Nuvio screens (the classic Home layouts) or
 * to services NxS can't use (Nuvio account sign-in). Nothing is deleted: "Show classic
 * settings" in About brings them back.
 */
internal object NxsClassicSettings {
    private const val PREFS = "nxs_settings"
    private const val KEY = "show_classic"
    private val state = kotlinx.coroutines.flow.MutableStateFlow<Boolean?>(null)

    fun flow(context: android.content.Context): kotlinx.coroutines.flow.StateFlow<Boolean?> {
        if (state.value == null) {
            state.value = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getBoolean(KEY, false)
        }
        return state
    }

    fun set(context: android.content.Context, on: Boolean) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
        state.value = on
    }
}

internal fun visibleSettingsCategories(
    isPrimaryProfile: Boolean,
    isEssentialMode: Boolean,
    isDebugBuild: Boolean,
    isWatchPartyAvailable: Boolean = false,
    showClassic: Boolean = false
): List<SettingsCategory> = SettingsCategory.entries.filter { category ->
    when (category) {
        // Nuvio account sign-in needs Nuvio's private server settings, which NxS doesn't have.
        SettingsCategory.ACCOUNT -> isPrimaryProfile && com.nuvio.tv.BuildConfig.SUPABASE_URL.isNotBlank()
        // The classic Home layouts; NxS has its own Home.
        SettingsCategory.LAYOUT -> showClassic
        // Manage Profiles lives on Profiles & Sync now.
        SettingsCategory.PROFILES -> false
        SettingsCategory.WATCH_PARTY -> isWatchPartyAvailable
        SettingsCategory.DEBUG -> isDebugBuild && !isEssentialMode
        // NxS simple settings: Essential lists only Everyday, Live TV, Add-ons, Trakt, Playback
        // and Help & about (Everyday's "Show all settings" brings back the rest).
        SettingsCategory.SEARCH, SettingsCategory.INTEGRATION, SettingsCategory.SHARING,
        SettingsCategory.ON_DEMAND, SettingsCategory.SPORTS, SettingsCategory.CALENDAR,
        SettingsCategory.VPN, SettingsCategory.SIDE_MENU, SettingsCategory.APPEARANCE -> !isEssentialMode
        // Essential mode keeps the list short; Advanced (Settings → Home & Trailers) shows these.
        SettingsCategory.REMOTE_BUTTONS,
        SettingsCategory.ADVANCED -> !isEssentialMode
        SettingsCategory.EXPERIENCE -> false
        else -> true
    }
}

internal fun List<SettingsCategory>.startsNewGroup(index: Int): Boolean =
    index > 0 && this[index - 1].group != this[index].group
