package dev.aldoborrero.peke.services

import dev.aldoborrero.peke.data.CurrentUser
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.kids.setup.TvSetupRepository
import dev.aldoborrero.peke.kids.setup.TvState
import dev.aldoborrero.peke.services.hilt.forKid
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import java.util.UUID
import javax.inject.Inject

class StaleWorkerSession : Exception()

/** Never hand the mutable interactive client to a request, even after checking its identity. */
class WorkerSession(
    val serverId: UUID,
    val userId: UUID,
    private val api: ApiClient,
    val isCurrent: () -> Boolean,
) {
    suspend fun checkCurrent() {
        currentCoroutineContext().ensureActive()
        if (!isCurrent()) throw StaleWorkerSession()
    }

    suspend fun <T> request(block: suspend (ApiClient) -> T): T {
        checkCurrent()
        return block(api).also { checkCurrent() }
    }
}

class WorkerSessions
    @Inject
    constructor(
        private val repository: ServerRepository,
        private val setup: TvSetupRepository,
        private val visibility: AppVisibility,
        private val deviceInfo: DeviceInfo,
    ) {
        private fun TvState.savedKid(): CurrentUser? {
            if (this !is TvState.SetUp) return null
            val kid = kids.firstOrNull { it.rowId == lastKidRowId } ?: kids.singleOrNull() ?: return null
            return CurrentUser(server, kid)
        }

        suspend fun open(
            serverId: UUID,
            userId: UUID,
            allowRestore: Boolean = true,
        ): WorkerSession? {
            val current = repository.current.value
            val owner =
                current ?: run {
                    if (!allowRestore || visibility.hasStarted) return null
                    withTimeoutOrNull(5_000L) { setup.state.first { it != TvState.Loading }.savedKid() } ?: return null
                }
            val token = owner.user.accessToken
            if (owner.server.id != serverId || owner.user.serverId != serverId || owner.user.id != userId ||
                owner.server.url.isBlank() || token.isNullOrBlank()
            ) {
                return null
            }

            fun valid(): Boolean =
                if (current == null) {
                    !visibility.hasStarted && repository.current.value == null && setup.state.value.savedKid() == owner
                } else {
                    repository.current.value === current && repository.apiClient.accessToken == token &&
                        repository.apiClient.baseUrl == owner.server.url
                }
            if (!valid()) return null
            val api = repository.jellyfin.createApi(baseUrl = owner.server.url, accessToken = token, deviceInfo = deviceInfo.forKid(userId))
            val session = WorkerSession(serverId, userId, api, ::valid)
            // Retain the cold restore's identity check without changing the app client or saved rows.
            if (current == null) {
                val restored = session.request { it.userApi.getCurrentUser().content }
                if (restored.id != userId || restored.serverId?.toUUIDOrNull() != serverId) return null
            }
            return session
        }
    }
