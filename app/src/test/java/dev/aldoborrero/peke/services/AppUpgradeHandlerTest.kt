package dev.aldoborrero.peke.services

import androidx.preference.PreferenceManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.aldoborrero.peke.data.AppDatabase
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.data.model.JellyfinServer
import dev.aldoborrero.peke.data.model.JellyfinUser
import dev.aldoborrero.peke.kids.FakeKidsServer
import dev.aldoborrero.peke.kids.data.KidProfile
import dev.aldoborrero.peke.kids.data.KidProfileDao
import dev.aldoborrero.peke.kids.data.KidsDatabase
import dev.aldoborrero.peke.kids.setup.KidSignOut
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.UUID

/**
 * The upgrade to spec 004 keeps only this TV's kids (SC-002): a TV set up by an older version kept the administrator
 * signed in
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class AppUpgradeHandlerTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val appDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private val kidsDb = Room.inMemoryDatabaseBuilder(context, KidsDatabase::class.java).allowMainThreadQueries().build()
    private val server = JellyfinServer(UUID.randomUUID(), "home", "http://jf.local", "12.2.0")
    private val http = FakeKidsServer()
    private val keyValueService = mockk<KeyValueService>(relaxed = true)
    private val serverRepository =
        mockk<ServerRepository> {
            // As the real one does, without the current user, who is nobody at an upgrade
            coEvery { removeUser(any()) } answers {
                val user = firstArg<JellyfinUser>()
                appDb.serverDao().deleteUser(user.serverId, user.id)
            }
        }

    @After
    fun tearDown() {
        appDb.close()
        kidsDb.close()
    }

    private fun user(
        name: String,
        pin: String? = null,
    ) = appDb.serverDao().addOrUpdateUser(
        JellyfinUser(
            id = UUID.randomUUID(),
            name = name,
            serverId = server.id,
            accessToken = "token-$name",
            pin = pin,
            requireLogin =
                pin != null,
        ),
    )

    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

    private fun TestScope.handler(profiles: KidProfileDao = kidsDb.kidProfileDao()): AppUpgradeHandler {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName = "0.3.0"
        info.longVersionCode = 3L
        shadowOf(context.packageManager).installPackage(info)
        return AppUpgradeHandler(
            context,
            appDb.serverDao(),
            profiles,
            serverRepository,
            mockk<KidSignOut>(relaxed = true),
            keyValueService,
            backgroundScope,
        )
    }

    @Test
    fun `interruption before reading profiles leaves cleanup pending`() =
        runTest {
            appDb.serverDao().addOrUpdateServer(server)
            val admin = user("admin")
            val interrupted = mockk<KidProfileDao>()
            coEvery { interrupted.allUserIds() } throws CancellationException()
            val failure = runCatching { handler(interrupted).run() }.exceptionOrNull()
            assertTrue(failure is CancellationException)
            assertTrue(handler().needUpgrade())
            handler().run()
            assertFalse(handler().needUpgrade())
            assertNull(appDb.serverDao().getUser(server.id, admin.id))
        }

    @Test
    fun `failure after deleting an adult retries on the same build without restoring the session`() =
        runTest {
            prefs
                .edit()
                .putString(AppUpgradeHandler.VERSION_NAME_CURRENT_KEY, "0.2.0")
                .putLong(AppUpgradeHandler.VERSION_CODE_CURRENT_KEY, 2L)
                .commit()
            val legacy = context.getSharedPreferences("${context.packageName}_server", 0)
            legacy.edit().putString("session", "obsolete").commit()
            appDb.serverDao().addOrUpdateServer(server)
            val admin = user("admin")
            val kid = user("kid", pin = "1234")
            kidsDb.kidProfileDao().upsert(KidProfile(userId = kid.rowId, serverId = server.id))
            coEvery { serverRepository.removeUser(admin) } answers {
                appDb.serverDao().deleteUser(admin.serverId, admin.id)
                throw IOException("interrupted after deletion")
            }

            handler().run()
            assertTrue(legacy.all.isEmpty())
            assertNull(appDb.serverDao().getUser(server.id, admin.id))
            assertEquals("0.2.0", prefs.getString(AppUpgradeHandler.VERSION_NAME_CURRENT_KEY, null))
            assertEquals(2L, prefs.getLong(AppUpgradeHandler.VERSION_CODE_CURRENT_KEY, -1))
            assertTrue(handler().needUpgrade())

            coEvery { keyValueService.remove(any()) } throws IOException("lock unavailable") andThen Unit
            handler().run()
            assertTrue(handler().needUpgrade())
            val stored =
                appDb
                    .serverDao()
                    .getServer(server.id)!!
                    .users
                    .single()
            assertEquals(kid.rowId, stored.rowId)
            assertNull(stored.pin)
            assertFalse(stored.requireLogin)

            handler().run()
            assertFalse(handler().needUpgrade())
            assertEquals("0.2.0", prefs.getString(AppUpgradeHandler.VERSION_NAME_PREVIOUS_KEY, null))
            assertEquals(2L, prefs.getLong(AppUpgradeHandler.VERSION_CODE_PREVIOUS_KEY, -1))
            assertEquals(listOf(stored), appDb.serverDao().getServer(server.id)!!.users)
            coVerify(exactly = 1) { serverRepository.removeUser(any()) }
            coVerify(exactly = 2) { keyValueService.remove(listOf("kids_lock")) }
        }

    @Test
    fun `matching legacy version without proof of cleanup retries and fails closed on unreadable profiles`() =
        runTest {
            prefs
                .edit()
                .putString(AppUpgradeHandler.VERSION_NAME_CURRENT_KEY, "0.3.0")
                .putLong(AppUpgradeHandler.VERSION_CODE_CURRENT_KEY, 3L)
                .commit()
            appDb.serverDao().addOrUpdateServer(server)
            user("admin")
            val kid = user("kid")
            kidsDb.kidProfileDao().upsert(KidProfile(userId = kid.rowId, serverId = server.id))
            val unreadable = mockk<KidProfileDao>()
            coEvery { unreadable.allUserIds() } throws IOException("unavailable")
            val first = handler(unreadable)
            assertTrue(first.needUpgrade())
            val dao = appDb.serverDao()
            first.run()
            assertTrue(dao.getServer(server.id)!!.users.isEmpty())
            assertTrue(handler().needUpgrade())
            handler().run()
            assertFalse(handler().needUpgrade())
            assertTrue(dao.getServer(server.id)!!.users.isEmpty())
        }

    @Test
    fun `users who are no kids are signed out and deleted, and the old lock key and PINs go`() =
        runTest(UnconfinedTestDispatcher()) {
            http.on("POST", "/Sessions/Logout", 204)
            // The SDK sends the logout on an OkHttp thread, which advanceUntilIdle doesn't wait for
            val loggedOut = CompletableDeferred<Unit>()
            http.onRequest = { if (it.path == "/Sessions/Logout") loggedOut.complete(Unit) }
            appDb.serverDao().addOrUpdateServer(server)
            val admin = user("admin")
            val kid = user("kid", pin = "1234")
            kidsDb.kidProfileDao().upsert(KidProfile(userId = kid.rowId, serverId = server.id))
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val handler =
                AppUpgradeHandler(
                    context,
                    appDb.serverDao(),
                    kidsDb.kidProfileDao(),
                    serverRepository,
                    KidSignOut(http.jellyfin, http.deviceInfo, dispatcher),
                    keyValueService,
                    backgroundScope,
                )

            handler.keepOnlyKids()
            advanceUntilIdle()
            loggedOut.await()

            val users = appDb.serverDao().getServer(server.id)!!.users
            assertEquals(listOf(kid.rowId), users.map { it.rowId })
            assertNull(appDb.serverDao().getUser(server.id, admin.id))
            // No token of the administrator is left, and their session ended on the server
            assertTrue(users.none { it.accessToken == "token-admin" })
            val logout = http.requests.single { it.path == "/Sessions/Logout" }
            assertTrue(logout.headers["Authorization"]!!.contains("Token=\"token-admin\""))
            // The kid keeps their session, without the PIN kept in plaintext
            val stored = users.single()
            assertEquals("token-kid", stored.accessToken)
            assertNull(stored.pin)
            assertFalse(stored.requireLogin)
            coVerify { keyValueService.remove(listOf("kids_lock")) }
        }
}
