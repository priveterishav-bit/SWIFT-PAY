package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.payPulseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "swiftpay_prefs"
)

data class SandboxSessionPrefs(
    val phone: String,
    val displayName: String
)

@Serializable
data class LocalSupportTicket(
    val id: String,
    val topic: String,
    val message: String,
    val createdAtMillis: Long
)

@Serializable
data class SavedUpiContact(
    val id: String,
    val label: String,
    val upiId: String,
    val bankName: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

class UserPreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SANDBOX_PHONE = stringPreferencesKey("sandbox_phone")
        val SANDBOX_NAME = stringPreferencesKey("sandbox_name")
        val SOUND_MUTED = booleanPreferencesKey("sound_muted")
        val VIRTUAL_CARD_ORDERED = booleanPreferencesKey("virtual_card_ordered")
        val SUPPORT_TICKETS_JSON = stringPreferencesKey("support_tickets_json")
        val SAVED_CONTACTS_JSON = stringPreferencesKey("saved_contacts_json")
    }

    private val safePrefs: Flow<Preferences> = context.payPulseDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                emit(emptyPreferences())
            }
        }

    val themeMode: Flow<ThemeMode> = safePrefs.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    val soundMuted: Flow<Boolean> = safePrefs.map { prefs ->
        prefs[Keys.SOUND_MUTED] ?: false
    }

    val virtualCardOrdered: Flow<Boolean> = safePrefs.map { prefs ->
        prefs[Keys.VIRTUAL_CARD_ORDERED] ?: false
    }

    val supportTickets: Flow<List<LocalSupportTicket>> = safePrefs.map { prefs ->
        val raw = prefs[Keys.SUPPORT_TICKETS_JSON] ?: return@map emptyList()
        try {
            json.decodeFromString<List<LocalSupportTicket>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    val savedContacts: Flow<List<SavedUpiContact>> = safePrefs.map { prefs ->
        val raw = prefs[Keys.SAVED_CONTACTS_JSON] ?: return@map emptyList()
        try {
            json.decodeFromString<List<SavedUpiContact>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    val sandboxSession: Flow<SandboxSessionPrefs?> = safePrefs.map { prefs ->
        val phone = prefs[Keys.SANDBOX_PHONE]
        if (phone.isNullOrBlank()) {
            null
        } else {
            SandboxSessionPrefs(
                phone = phone,
                displayName = prefs[Keys.SANDBOX_NAME]?.takeIf { it.isNotBlank() } ?: "Swift Pay User"
            )
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        try {
            context.payPulseDataStore.edit { prefs ->
                prefs[Keys.THEME_MODE] = mode.name
            }
        } catch (_: Exception) {
        }
    }

    suspend fun setSoundMuted(muted: Boolean) {
        try {
            context.payPulseDataStore.edit { prefs ->
                prefs[Keys.SOUND_MUTED] = muted
            }
        } catch (_: Exception) {
        }
    }

    suspend fun setVirtualCardOrdered(ordered: Boolean) {
        try {
            context.payPulseDataStore.edit { prefs ->
                prefs[Keys.VIRTUAL_CARD_ORDERED] = ordered
            }
        } catch (_: Exception) {
        }
    }

    suspend fun addSupportTicket(ticket: LocalSupportTicket) {
        try {
            context.payPulseDataStore.edit { prefs ->
                val existing = try {
                    prefs[Keys.SUPPORT_TICKETS_JSON]?.let {
                        json.decodeFromString<List<LocalSupportTicket>>(it)
                    }.orEmpty()
                } catch (_: Exception) {
                    emptyList()
                }
                val updated = (listOf(ticket) + existing).take(20)
                prefs[Keys.SUPPORT_TICKETS_JSON] = json.encodeToString(updated)
            }
        } catch (_: Exception) {
        }
    }

    suspend fun saveContact(contact: SavedUpiContact) {
        try {
            context.payPulseDataStore.edit { prefs ->
                val existing = try {
                    prefs[Keys.SAVED_CONTACTS_JSON]?.let {
                        json.decodeFromString<List<SavedUpiContact>>(it)
                    }.orEmpty()
                } catch (_: Exception) {
                    emptyList()
                }
                val withoutMatch = existing.filterNot {
                    it.id == contact.id || it.upiId.equals(contact.upiId, ignoreCase = true)
                }
                val updated = (listOf(contact) + withoutMatch).take(50)
                prefs[Keys.SAVED_CONTACTS_JSON] = json.encodeToString(updated)
            }
        } catch (_: Exception) {
        }
    }

    suspend fun deleteContact(contactId: String) {
        try {
            context.payPulseDataStore.edit { prefs ->
                val existing = try {
                    prefs[Keys.SAVED_CONTACTS_JSON]?.let {
                        json.decodeFromString<List<SavedUpiContact>>(it)
                    }.orEmpty()
                } catch (_: Exception) {
                    emptyList()
                }
                val updated = existing.filterNot { it.id == contactId }
                prefs[Keys.SAVED_CONTACTS_JSON] = json.encodeToString(updated)
            }
        } catch (_: Exception) {
        }
    }

    suspend fun saveSandboxSession(phone: String, displayName: String) {
        try {
            context.payPulseDataStore.edit { prefs ->
                prefs[Keys.SANDBOX_PHONE] = phone
                prefs[Keys.SANDBOX_NAME] = displayName
            }
        } catch (_: Exception) {
        }
    }

    suspend fun clearSandboxSession() {
        try {
            context.payPulseDataStore.edit { prefs ->
                prefs.remove(Keys.SANDBOX_PHONE)
                prefs.remove(Keys.SANDBOX_NAME)
            }
        } catch (_: Exception) {
        }
    }
}
