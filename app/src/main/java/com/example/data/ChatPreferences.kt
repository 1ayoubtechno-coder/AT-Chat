package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.chatPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "chatappat_settings"
)

data class PrivacyPreferences(
    val readReceiptsEnabled: Boolean = true,
    val discoverableInDirectory: Boolean = true,
    val soundEffectsEnabled: Boolean = true
)

class ChatPreferences(context: Context) {
    private val dataStore = context.applicationContext.chatPrefsDataStore

    val preferencesFlow: Flow<PrivacyPreferences> = dataStore.data.map { prefs ->
        PrivacyPreferences(
            readReceiptsEnabled = prefs[KEY_READ_RECEIPTS] ?: true,
            discoverableInDirectory = prefs[KEY_DISCOVERABLE] ?: true,
            soundEffectsEnabled = prefs[KEY_SOUND_EFFECTS] ?: true
        )
    }

    suspend fun setReadReceipts(enabled: Boolean) {
        dataStore.edit { it[KEY_READ_RECEIPTS] = enabled }
    }

    suspend fun setDiscoverable(enabled: Boolean) {
        dataStore.edit { it[KEY_DISCOVERABLE] = enabled }
    }

    suspend fun setSoundEffects(enabled: Boolean) {
        dataStore.edit { it[KEY_SOUND_EFFECTS] = enabled }
    }

    companion object {
        private val KEY_READ_RECEIPTS = booleanPreferencesKey("read_receipts")
        private val KEY_DISCOVERABLE = booleanPreferencesKey("discoverable")
        private val KEY_SOUND_EFFECTS = booleanPreferencesKey("sound_effects")
    }
}
