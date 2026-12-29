package dev.aldoborrero.peke.services

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.aldoborrero.peke.BuildConfig
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.displayPreferencesApi
import org.jellyfin.sdk.model.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DisplayPreferencesService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
    ) {
        private val mutex = Mutex()

        suspend fun getDisplayPreferences(
            userId: UUID,
            displayPreferencesId: String = DEFAULT_DISPLAY_PREF_ID,
            client: String = DEFAULT_CLIENT,
            session: WorkerSession? = null,
        ) = withClient(session) { clientApi ->
            clientApi.displayPreferencesApi
                .getDisplayPreferences(
                    userId = userId,
                    displayPreferencesId = displayPreferencesId,
                    client = client,
                ).content
        }

        suspend fun updateDisplayPreferences(
            userId: UUID,
            displayPreferencesId: String = DEFAULT_DISPLAY_PREF_ID,
            client: String = DEFAULT_CLIENT,
            session: WorkerSession? = null,
            block: MutableMap<String, String?>.() -> Unit,
        ) {
            mutex.withLock {
                val current = getDisplayPreferences(userId, DEFAULT_DISPLAY_PREF_ID, session = session)
                val customPrefs =
                    current.customPrefs.toMutableMap().apply {
                        block.invoke(this)
                    }
                withClient(session) { clientApi ->
                    clientApi.displayPreferencesApi.updateDisplayPreferences(
                        displayPreferencesId = displayPreferencesId,
                        userId = userId,
                        client = client,
                        data = current.copy(customPrefs = customPrefs),
                    )
                }
            }
        }

        private suspend fun <T> withClient(
            session: WorkerSession?,
            block: suspend (ApiClient) -> T,
        ): T = if (session == null) block(api) else session.request(block)

        companion object {
            const val DEFAULT_DISPLAY_PREF_ID = "default"
            val DEFAULT_CLIENT = if (BuildConfig.DEBUG) "Peke (Debug)" else "Peke"
        }
    }
