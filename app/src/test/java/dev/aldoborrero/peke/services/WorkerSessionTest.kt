package dev.aldoborrero.peke.services

import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.aldoborrero.peke.data.CurrentUser
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.kids.FakeKidsServer
import dev.aldoborrero.peke.kids.setup.TvSetupRepository
import dev.aldoborrero.peke.kids.setup.TvState
import dev.aldoborrero.peke.kids.userJson
import dev.aldoborrero.peke.services.hilt.forKid
import dev.aldoborrero.peke.test.server
import dev.aldoborrero.peke.test.user
import dev.aldoborrero.peke.ui.successResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.displayPreferencesApi
import org.jellyfin.sdk.api.operations.DisplayPreferencesApi
import org.jellyfin.sdk.model.DeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class WorkerSessionTest {
    private val server = server()
    private val a = CurrentUser(server, user(server.id))
    private val b = CurrentUser(server, user(server.id))
    private val current = MutableStateFlow<CurrentUser?>(null)
    private val state = MutableStateFlow<TvState>(TvState.SetUp(server, listOf(a.user)))
    private val visibility = AppVisibility()
    private val repository = mockk<ServerRepository>(relaxed = true)
    private val setup = mockk<TvSetupRepository>()
    private val device = DeviceInfo("test", "TV")
    private val pinned = mockk<ApiClient>(relaxed = true)
    private val sessions = WorkerSessions(repository, setup, visibility, device)

    private val http = FakeKidsServer()

    @Before
    fun prepare() {
        every { repository.jellyfin } returns http.jellyfin
        every { repository.current } returns current
        every { setup.state } returns state
        every { repository.apiClient.baseUrl } returns server.url
        every { repository.apiClient.accessToken } returns a.user.accessToken
    }

    @Test
    fun switchThenLogoutInvalidatesWorkAndDoesNotRestore() =
        runTest {
            visibility.started = true
            current.value = a
            val session = requireNotNull(sessions.open(server.id, a.user.id))
            session.request {
                assertNotSame(repository.apiClient, it)
                assertEquals(device.forKid(a.user.id), it.deviceInfo)
                assertEquals(server.url, it.baseUrl)
            }
            assertTrue(http.requests.isEmpty())
            current.value = b
            assertFalse(session.isCurrent())
            assertNull(sessions.open(server.id, a.user.id))
            current.value = null
            visibility.started = false
            assertNull(sessions.open(server.id, a.user.id))
        }

    @Test
    fun wrongServerAndWrongSavedKidFailBeforeNetwork() =
        runTest {
            current.value = a
            assertNull(sessions.open(UUID.randomUUID(), a.user.id))
            current.value = null
            state.value = TvState.SetUp(server, listOf(b.user))
            assertNull(sessions.open(server.id, a.user.id))
            assertTrue(http.requests.isEmpty())
        }

    @Test
    fun coldRestoreChecksIdentityWithoutMakingAnyoneCurrent() =
        runTest {
            fun respond(
                userId: UUID,
                serverId: UUID,
            ) {
                val body = userJson(userId).replaceFirst("{", """{"ServerId":"$serverId",""")
                http.on("GET", "/Users/Me", 200, body)
            }
            respond(b.user.id, server.id)
            assertNull(sessions.open(server.id, a.user.id))
            respond(a.user.id, UUID.randomUUID())
            assertNull(sessions.open(server.id, a.user.id))
            respond(a.user.id, server.id)
            assertNotNull(sessions.open(server.id, a.user.id))
            assertNull(current.value)
            coVerify(exactly = 0) { repository.restoreLastSession() }
        }

    @Test
    fun switchDuringPreferenceReadPreventsWrite() =
        runTest {
            current.value = a
            val session = WorkerSession(server.id, a.user.id, pinned) { current.value === a }
            val preferences = mockk<DisplayPreferencesApi>()
            every { pinned.displayPreferencesApi } returns preferences
            coEvery { preferences.getDisplayPreferences(displayPreferencesId = any(), userId = a.user.id, client = any()) } answers {
                current.value = b
                successResponse(testDisplayPreferencesDto)
            }
            val service = DisplayPreferencesService(mockk(), mockk())
            val failure = runCatching { service.updateDisplayPreferences(a.user.id, session = session) { clear() } }.exceptionOrNull()
            assertTrue(failure is StaleWorkerSession)
            coVerify(exactly = 0) {
                preferences.updateDisplayPreferences(displayPreferencesId = any(), userId = any(), client = any(), data = any())
            }
        }

    @Test
    fun nextUpRejectsPersistedWorkForAnotherKid() =
        runTest {
            current.value = b
            val parameters = mockk<WorkerParameters>(relaxed = true)
            every { parameters.inputData } returns workDataOf("userId" to a.user.id.toString(), "serverId" to server.id.toString())
            val service = mockk<LatestNextUpService>()
            val worker = LatestNextUpWorker(mockk(relaxed = true), parameters, sessions, service)
            assertEquals(ListenableWorker.Result.failure(), worker.doWork())
            coVerify(exactly = 0) { service.updateRemovedFromNextUp(any()) }
        }
}
