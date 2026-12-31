package dev.aldoborrero.peke.kids.setup

import androidx.datastore.core.DataStoreFactory
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aldoborrero.peke.data.CurrentUser
import dev.aldoborrero.peke.data.JellyfinServerDao
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.data.UserConfigCache
import dev.aldoborrero.peke.data.model.JellyfinServer
import dev.aldoborrero.peke.data.model.JellyfinServerUsers
import dev.aldoborrero.peke.data.model.JellyfinUser
import dev.aldoborrero.peke.kids.FakeKidProfileDao
import dev.aldoborrero.peke.kids.FakeKidsServer
import dev.aldoborrero.peke.kids.FakeKidsServerDao
import dev.aldoborrero.peke.kids.FakeTvSetupDao
import dev.aldoborrero.peke.kids.data.KidProfile
import dev.aldoborrero.peke.kids.data.KidsDataCleaner
import dev.aldoborrero.peke.kids.gate.ParentLockService
import dev.aldoborrero.peke.kids.server.KidsServer
import dev.aldoborrero.peke.preferences.AppPreferencesSerializer
import dev.aldoborrero.peke.preferences.updateSearchPreferences
import dev.aldoborrero.peke.services.KeyValueService
import dev.aldoborrero.peke.services.NavigationManager
import dev.aldoborrero.peke.services.SetupDestination
import dev.aldoborrero.peke.services.SetupNavigationManager
import dev.aldoborrero.peke.services.hilt.pekeKidDeviceId
import dev.aldoborrero.peke.ui.components.voiceSearchShown
import dev.aldoborrero.peke.util.PekeDispatchers
import dev.aldoborrero.peke.util.configure
import dev.aldoborrero.peke.util.reset
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.UserDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class ResetTvTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val server = JellyfinServer(id = UUID.randomUUID(), name = "home", url = "http://jf.local", version = null)
    private val manuel = JellyfinUser(rowId = 1, id = UUID.randomUUID(), name = "Manuel", serverId = server.id, accessToken = "t1")
    private val lucia = JellyfinUser(rowId = 2, id = UUID.randomUUID(), name = "Lucía", serverId = server.id, accessToken = "t2")
    private val http = FakeKidsServer()

    private val servers = MutableStateFlow(listOf(JellyfinServerUsers(server, listOf(manuel, lucia))))
    private val serverDao =
        mockk<JellyfinServerDao> {
            every { observeServers() } returns servers
            every { getServers() } answers { servers.value }
            every { getUser(any(), any()) } answers {
                servers.value
                    .singleOrNull { it.server.id == firstArg<UUID>() }
                    ?.users
                    ?.singleOrNull { it.id == secondArg<UUID>() }
            }
        }
    private val current = MutableStateFlow<CurrentUser?>(CurrentUser(server, manuel))
    private val serverRepository =
        mockk<ServerRepository> {
            every { this@mockk.current } returns this@ResetTvTest.current
            // As the app database does: the server's users go with it
            coEvery { removeServer(any()) } answers {
                val removed = firstArg<JellyfinServer>()
                servers.value = servers.value.filter { it.server.id != removed.id }
                if (this@ResetTvTest
                        .current.value
                        ?.server
                        ?.id == removed.id
                ) {
                    this@ResetTvTest.current.value = null
                }
            }
        }
    private val kidProfileDao = FakeKidProfileDao()
    private val kidsServerDao = FakeKidsServerDao()
    private val tvSetupDao =
        FakeTvSetupDao(TvSetupEntity(serverId = server.id, serverUrl = server.url, step = TvSetupStep.DONE, lastKidRowId = 1))

    @get:Rule val folder = TemporaryFolder()

    private inner class Stores {
        val job = Job()
        private val scope = CoroutineScope(dispatcher + job)
        val preferences = DataStoreFactory.create(AppPreferencesSerializer(), scope = scope) { folder.root.resolve("app_preferences.pb") }
        val keys =
            KeyValueService(
                PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("key_value.preferences_pb") },
                serverDao,
            )
        val voice = VoiceSearchSetting(preferences, kidProfileDao)
        val configs = UserConfigCache(keys)
    }

    private var stores = Stores()

    private suspend fun reopen() {
        stores.job.cancelAndJoin()
        stores = Stores()
    }

    private val parentLockService = mockk<ParentLockService>(relaxed = true)
    private val navigationManager = mockk<NavigationManager>(relaxed = true)

    @Before
    fun setUp() {
        PekeDispatchers.configure(dispatcher)
        http.on("POST", "/Sessions/Logout", 204)
    }

    @After
    fun tearDown() {
        runBlocking { stores.job.cancelAndJoin() }
        PekeDispatchers.reset()
    }

    private suspend fun cacheKidsData() {
        kidProfileDao.upsert(KidProfile(userId = manuel.rowId, serverId = server.id))
        kidProfileDao.upsert(KidProfile(userId = lucia.rowId, serverId = server.id))
        kidsServerDao.upsert(KidsServer(server.id, lockType = "NUMERIC", verifier = "v"))
    }

    private fun TestScope.repository() = TvSetupRepository(tvSetupDao, serverDao, kidProfileDao, backgroundScope)

    private fun resetTv(
        repository: TvSetupRepository,
        cleaner: KidsDataCleaner = KidsDataCleaner(serverDao, kidProfileDao, kidsServerDao),
    ) = ResetTv(
        serverDao,
        serverRepository,
        repository,
        cleaner,
        stores.keys,
        stores.voice,
        parentLockService,
        KidSignOut(http.jellyfin, http.deviceInfo, dispatcher),
        navigationManager,
    )

    private fun logouts() = http.requests.filter { it.path == "/Sessions/Logout" }

    private fun deviceIdOf(request: FakeKidsServer.Recorded) =
        Regex("DeviceId=\"([^\"]+)\"").find(request.headers["Authorization"]!!)!!.groupValues[1]

    @Test
    fun `every kid is signed out with their own device id`() =
        runTest(dispatcher) {
            cacheKidsData()
            assertEquals(ResetOutcome.DONE, resetTv(repository()).reset())

            val byToken = logouts().associateBy { Regex("Token=\"([^\"]+)\"").find(it.headers["Authorization"]!!)!!.groupValues[1] }
            assertEquals(setOf("t1", "t2"), byToken.keys)
            assertEquals(pekeKidDeviceId(FakeKidsServer.DEVICE_ID, manuel.id), deviceIdOf(byToken.getValue("t1")))
            assertEquals(pekeKidDeviceId(FakeKidsServer.DEVICE_ID, lucia.id), deviceIdOf(byToken.getValue("t2")))
        }

    @Test
    fun `setup, users, servers and kids data are erased`() =
        runTest(dispatcher) {
            cacheKidsData()
            resetTv(repository()).reset()

            assertNull(tvSetupDao.row.value)
            coVerify(exactly = 1) { serverRepository.removeServer(server) }
            assertTrue(servers.value.isEmpty())
            assertTrue(kidProfileDao.allUserIds().isEmpty())
            // The cached verifier goes with the kids servers, and the cached statuses with the kids
            assertNull(kidsServerDao.get(server.id))
            verify { parentLockService.forgetGrants() }
            // The kids' pages don't carry over to the next setup
            verify { navigationManager.reloadHome() }
        }

    private fun config(kid: JellyfinUser) =
        UserDto(
            id = kid.id,
            name = kid.name,
            serverName = server.name,
            hasPassword = true,
            hasConfiguredPassword = true,
            hasConfiguredEasyPassword = false,
        )

    private suspend fun seedPreferences() {
        stores.preferences.updateData { it.updateSearchPreferences { showVoiceSearchButton = true } }
        stores.voice.set(true)
        stores.keys.save("kids_timer_bar", "TOP")
        for (kid in listOf(manuel, lucia)) {
            stores.configs.save(kid, config(kid))
            assertEquals(config(kid), stores.configs.get(kid.id))
            stores.keys.save(kid, "excludedSearchableTypes", listOf("Movie"))
            stores.keys.save(kid, "CollectionViewOptions", "list")
            stores.keys.editProfile(kid) {
                set(stringPreferencesKey("kids_status_${kid.rowId}"), "status")
                set(stringPreferencesKey("kids_status_${kid.rowId}_clock"), "clock")
            }
        }
        stores.keys.save("${UUID.randomUUID()}_user_config", "orphan")
        stores.keys.save("kids_status_99_clock", "orphan")
        stores.keys.save("kids_status_99", "orphan")
        assertEquals(
            14,
            stores.keys.dataStore.data
                .first()
                .asMap()
                .size,
        )
        assertTrue(stores.voice.isOn())
    }

    private suspend fun assertResetPreferences() {
        assertEquals(
            setOf("kids_timer_bar"),
            stores.keys.dataStore.data
                .first()
                .asMap()
                .keys
                .map { it.name }
                .toSet(),
        )
        assertEquals("TOP", stores.keys.get<String>("kids_timer_bar").first())
        assertTrue(
            stores.preferences.data
                .first()
                .interfacePreferences.searchPreferences.showVoiceSearchButton,
        )
        assertFalse(voiceSearchShown(enabled = stores.voice.isOn(), granted = true, available = true))
        kidProfileDao.upsert(KidProfile(userId = 3, serverId = server.id, searchAllowed = true))
        assertTrue(stores.voice.offerAfterSetup())
    }

    @Test
    fun `late writes cannot recreate erased profiles even after signing the same UUID in again`() =
        runTest(dispatcher) {
            seedPreferences()
            val response = CompletableDeferred<Unit>()
            val pending =
                launch {
                    response.await()
                    stores.configs.save(manuel, config(manuel))
                    stores.keys.editProfile(lucia) { set(stringPreferencesKey("kids_status_2"), "late") }
                }
            resetTv(repository()).reset()
            val newKid = manuel.copy(rowId = 3)
            servers.value = listOf(JellyfinServerUsers(server, listOf(newKid)))
            response.complete(Unit)
            pending.join()
            reopen()
            assertResetPreferences()
            stores.configs.save(newKid, config(newKid))
            assertEquals(config(newKid), stores.configs.get(newKid.id))
        }

    @Test
    fun `interruption after server deletion can be retried without the original user list`() =
        runTest(dispatcher) {
            seedPreferences()
            val interrupted = mockk<KidsDataCleaner> { coEvery { eraseAll() } throws IllegalStateException("interrupted") }
            val failure = runCatching { resetTv(repository(), interrupted).reset() }.exceptionOrNull()
            assertEquals("interrupted", failure?.message)
            assertTrue(servers.value.isEmpty())
            assertNotNull(tvSetupDao.row.value)
            reopen()
            assertTrue(stores.voice.isOn())
            resetTv(repository()).reset()
            reopen()
            assertNull(tvSetupDao.row.value)
            assertResetPreferences()
        }

    @Test
    fun `offline everything is still erased, and the dashboard is named`() =
        runTest(dispatcher) {
            cacheKidsData()
            seedPreferences()
            http.offline = true
            assertEquals(ResetOutcome.OFFLINE, resetTv(repository()).reset())

            assertNull(tvSetupDao.row.value)
            assertTrue(servers.value.isEmpty())
            assertTrue(kidProfileDao.allUserIds().isEmpty())
            assertNull(kidsServerDao.get(server.id))
            reopen()
            assertResetPreferences()
        }

    @Test
    fun `a warm resume after a reset shows setup`() =
        runTest(dispatcher) {
            cacheKidsData()
            val repository = repository()
            advanceUntilIdle()
            assertTrue(repository.state.value is TvState.SetUp)
            resetTv(repository).reset()
            // The state follows the databases
            assertEquals(TvState.NotSetUp, repository.state.first { it == TvState.NotSetUp })

            // Peke comes back from the background still showing the kid's pages
            val setupNavigationManager =
                mockk<SetupNavigationManager>(relaxed = true) {
                    every { backStack } returns mutableListOf<SetupDestination>(SetupDestination.AppContent(CurrentUser(server, manuel)))
                }
            coEvery { serverRepository.clearCurrent() } answers { current.value = null }
            TvLauncher(
                repository,
                serverRepository,
                serverDao,
                mockk(relaxed = true),
                setupNavigationManager,
                navigationManager,
                backgroundScope,
            ).launch()
            verify { setupNavigationManager.navigateTo(SetupDestination.Setup(TvSetupStep.SERVER)) }
        }
}
