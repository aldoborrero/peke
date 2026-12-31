package dev.aldoborrero.peke.services

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aldoborrero.peke.data.JellyfinServerDao
import dev.aldoborrero.peke.data.model.JellyfinUser
import dev.aldoborrero.peke.util.PekeDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gets/saves a serializable object by name
 */
@Singleton
class KeyValueService
    @Inject
    constructor(
        val dataStore: DataStore<Preferences>,
        private val serverDao: JellyfinServerDao,
    ) {
        val json =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                encodeDefaults = false
            }

        inline fun <reified T> get(key: String): Flow<T?> =
            dataStore.data.map { preferences ->
                preferences[stringPreferencesKey(key)]?.let {
                    json.decodeFromString<T>(serializer<T>(), it)
                }
            }

        inline fun <reified T> get(
            key: String,
            defaultValue: T,
        ): Flow<T> =
            dataStore.data.map { preferences ->
                preferences[stringPreferencesKey(key)]?.let {
                    json.decodeFromString<T>(serializer<T>(), it)
                } ?: defaultValue
            }

        inline fun <reified T> get(
            userId: UUID,
            key: String,
            defaultValue: T,
        ): Flow<T> =
            dataStore.data.map { preferences ->
                preferences[stringPreferencesKey("${userId}_$key")]?.let {
                    json.decodeFromString<T>(serializer<T>(), it)
                } ?: defaultValue
            }

        suspend inline fun <reified T> save(
            key: String,
            value: T,
        ) {
            dataStore.updateData { preferences ->
                val valueStr = json.encodeToString(value)
                preferences.toMutablePreferences().apply {
                    set(stringPreferencesKey(key), valueStr)
                }
            }
        }

        /**
         * Remove the values saved under [keys]
         */
        suspend fun remove(keys: Collection<String>) {
            if (keys.isEmpty()) return
            dataStore.updateData { preferences ->
                preferences.toMutablePreferences().apply {
                    keys.forEach { remove(stringPreferencesKey(it)) }
                }
            }
        }

        suspend inline fun <reified T> save(
            user: JellyfinUser,
            key: String,
            value: T,
        ) {
            editProfile(user) {
                set(stringPreferencesKey("${user.id}_$key"), json.encodeToString(value))
            }
        }

        // Check inside the serialized edit: a write either precedes the reset sweep or sees the
        // deleted row. Signing the same UUID in again creates a different local row.
        suspend fun editProfile(
            user: JellyfinUser,
            edit: MutablePreferences.() -> Unit,
        ) {
            dataStore.edit { preferences ->
                val rowId = withContext(PekeDispatchers.IO) { serverDao.getUser(user.serverId, user.id)?.rowId }
                if (rowId == user.rowId) preferences.edit()
            }
        }

        /** Reset after removing the servers. Include orphaned entries even if no users remain. */
        suspend fun eraseProfiles() {
            dataStore.edit { preferences ->
                preferences
                    .asMap()
                    .keys
                    .filter { profileKey.matches(it.name) }
                    .forEach { preferences.remove(it) }
            }
        }

        private companion object {
            val profileKey = Regex("(?:[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}_.+|kids_status_[0-9]+(?:_clock)?)")
        }
    }
