package com.novarestrain.gamepad.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.novarestrain.gamepad.network.ConnectionTransport
import com.novarestrain.gamepad.protocol.ControllerMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "novarestrain_settings")

data class ConnectionSettings(
    val mode: ControllerMode = ControllerMode.XBOX_360,
    val transport: ConnectionTransport = ConnectionTransport.WIFI,
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val MODE = intPreferencesKey("controller_mode")
        val TRANSPORT = intPreferencesKey("connection_transport")
    }

    val settingsFlow: Flow<ConnectionSettings> = context.dataStore.data.map { prefs ->
        ConnectionSettings(
            mode = ControllerMode.fromId(prefs[Keys.MODE] ?: ControllerMode.XBOX_360.id),
            transport = ConnectionTransport.fromId(prefs[Keys.TRANSPORT] ?: ConnectionTransport.WIFI.id),
        )
    }

    suspend fun saveMode(mode: ControllerMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MODE] = mode.id
        }
    }

    suspend fun saveTransport(transport: ConnectionTransport) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TRANSPORT] = transport.id
        }
    }
}
