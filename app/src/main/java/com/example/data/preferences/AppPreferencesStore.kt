package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AccentThemePalette
import com.example.data.model.ThemeModePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "sage_ledger_prefs")

class AppPreferencesStore(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val accentPaletteKey = stringPreferencesKey("accent_palette")
    private val privacyMaskKey = booleanPreferencesKey("privacy_mask_enabled")
    private val dismissedReleaseTagKey = stringPreferencesKey("dismissed_release_tag")
    private val onboardingCompleteKey = booleanPreferencesKey("onboarding_complete")
    private val overviewSummaryCollapsedKey = booleanPreferencesKey("overview_summary_collapsed")
    private val quickLogCollapsedKey = booleanPreferencesKey("quick_log_collapsed")

    val themeModeFlow: Flow<ThemeModePreference> = context.appDataStore.data.map { prefs ->
        ThemeModePreference.fromRaw(prefs[themeModeKey])
    }

    val accentPaletteFlow: Flow<AccentThemePalette> = context.appDataStore.data.map { prefs ->
        AccentThemePalette.fromRaw(prefs[accentPaletteKey])
    }

    val privacyMaskFlow: Flow<Boolean> = context.appDataStore.data.map { prefs ->
        prefs[privacyMaskKey] == true
    }

    val dismissedReleaseTagFlow: Flow<String?> = context.appDataStore.data.map { prefs ->
        prefs[dismissedReleaseTagKey]
    }

    val onboardingCompleteFlow: Flow<Boolean> = context.appDataStore.data.map { prefs ->
        prefs[onboardingCompleteKey] == true
    }

    val overviewSummaryCollapsedFlow: Flow<Boolean> = context.appDataStore.data.map { prefs ->
        prefs[overviewSummaryCollapsedKey] == true
    }

    val quickLogCollapsedFlow: Flow<Boolean> = context.appDataStore.data.map { prefs ->
        prefs[quickLogCollapsedKey] == true
    }

    suspend fun setThemeMode(mode: ThemeModePreference) {
        context.appDataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
        }
    }

    suspend fun setAccentPalette(palette: AccentThemePalette) {
        context.appDataStore.edit { prefs ->
            prefs[accentPaletteKey] = palette.name
        }
    }

    suspend fun setPrivacyMaskEnabled(enabled: Boolean) {
        context.appDataStore.edit { prefs ->
            prefs[privacyMaskKey] = enabled
        }
    }

    suspend fun dismissReleaseTag(tag: String) {
        context.appDataStore.edit { prefs ->
            prefs[dismissedReleaseTagKey] = tag
        }
    }

    suspend fun setOnboardingComplete(complete: Boolean) {
        context.appDataStore.edit { prefs ->
            prefs[onboardingCompleteKey] = complete
        }
    }

    suspend fun setOverviewSummaryCollapsed(collapsed: Boolean) {
        context.appDataStore.edit { prefs ->
            prefs[overviewSummaryCollapsedKey] = collapsed
        }
    }

    suspend fun setQuickLogCollapsed(collapsed: Boolean) {
        context.appDataStore.edit { prefs ->
            prefs[quickLogCollapsedKey] = collapsed
        }
    }
}
