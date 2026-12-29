package dev.aldoborrero.peke.services

import androidx.appcompat.app.AppCompatActivity
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.work.BackoffPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.google.common.util.concurrent.ListenableFuture
import dev.aldoborrero.peke.data.CurrentUser
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.data.model.JellyfinServer
import dev.aldoborrero.peke.data.model.JellyfinUser
import dev.aldoborrero.peke.util.PekeDispatchers
import dev.aldoborrero.peke.util.configure
import dev.aldoborrero.peke.util.reset
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class SuggestionsSchedulerServiceTest {
    @get:Rule val instantTaskExecutorRule = InstantTaskExecutorRule()
    private val testDispatcher = StandardTestDispatcher()
    private val fixtureServerId = UUID.randomUUID()
    private val currentUser = MutableStateFlow<CurrentUser?>(null)
    private val mockActivity = mockk<AppCompatActivity>(relaxed = true)
    private val mockServerRepository = mockk<ServerRepository>(relaxed = true)
    private val mockWorkManager = mockk<WorkManager>(relaxed = true)
    private val lifecycleRegistry = LifecycleRegistry(mockk<LifecycleOwner>(relaxed = true))

    @Before
    fun setUp() {
        PekeDispatchers.configure(testDispatcher)
        every { mockActivity.lifecycle } returns lifecycleRegistry
        every { mockServerRepository.current } returns currentUser
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    @After
    fun tearDown() = PekeDispatchers.reset()

    private fun createService() =
        SuggestionsSchedulerService(
            context = mockActivity,
            serverRepository = mockServerRepository,
            workManager = mockWorkManager,
            dispatcher = testDispatcher,
        ).also {
            it.initialDelaySecondsProvider = { 60L }
        }

    private fun mockWorkInfos(infos: List<androidx.work.WorkInfo>) {
        @Suppress("UNCHECKED_CAST")
        val future = mockk<ListenableFuture<List<androidx.work.WorkInfo>>>()
        every { future.get() } returns infos
        every { mockWorkManager.getWorkInfosForUniqueWork(SuggestionsWorker.WORK_NAME) } returns future
    }

    @Test
    fun schedules_periodic_work_when_user_present() =
        runTest {
            mockWorkInfos(emptyList())
            createService()
            currentUser.value =
                CurrentUser(
                    user = JellyfinUser(id = UUID.randomUUID(), name = "User", serverId = fixtureServerId, accessToken = "token"),
                    server = JellyfinServer(id = fixtureServerId, name = "Server", url = "http://localhost", version = null),
                )
            advanceUntilIdle()
            verify { mockWorkManager.enqueueUniquePeriodicWork(SuggestionsWorker.WORK_NAME, any(), any()) }
        }

    @Test
    fun cancels_work_when_user_null() =
        runTest {
            mockWorkInfos(emptyList())
            createService()
            currentUser.value =
                CurrentUser(
                    user = JellyfinUser(id = UUID.randomUUID(), name = "User", serverId = fixtureServerId, accessToken = "token"),
                    server = JellyfinServer(id = fixtureServerId, name = "Server", url = "http://localhost", version = null),
                )
            advanceUntilIdle()
            currentUser.value = null
            advanceUntilIdle()
            verify { mockWorkManager.cancelUniqueWork(SuggestionsWorker.WORK_NAME) }
        }

    @Test
    fun schedules_periodic_work_with_delay_when_cache_empty() =
        runTest {
            mockWorkInfos(emptyList())
            val workRequestSlot = slot<PeriodicWorkRequest>()
            every {
                mockWorkManager.enqueueUniquePeriodicWork(
                    SuggestionsWorker.WORK_NAME,
                    any(),
                    capture(workRequestSlot),
                )
            } returns mockk()

            createService()
            currentUser.value =
                CurrentUser(
                    user = JellyfinUser(id = UUID.randomUUID(), name = "User", serverId = fixtureServerId, accessToken = "token"),
                    server = JellyfinServer(id = fixtureServerId, name = "Server", url = "http://localhost", version = null),
                )
            advanceUntilIdle()

            verify { mockWorkManager.enqueueUniquePeriodicWork(SuggestionsWorker.WORK_NAME, any(), any()) }
            val spec = workRequestSlot.captured.workSpec
            assertEquals(60000L, spec.initialDelay)
            assertEquals(12.hours.inWholeMilliseconds, spec.intervalDuration)
            assertEquals(1.hours.inWholeMilliseconds, spec.flexDuration)
            assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
            assertEquals(15.minutes.inWholeMilliseconds, spec.backoffDelayDuration)
        }

    @Test
    fun schedules_periodic_work_with_delay_when_cache_not_empty() =
        runTest {
            mockWorkInfos(emptyList())
            val workRequestSlot = slot<PeriodicWorkRequest>()
            every {
                mockWorkManager.enqueueUniquePeriodicWork(
                    SuggestionsWorker.WORK_NAME,
                    any(),
                    capture(workRequestSlot),
                )
            } returns mockk()

            createService()
            currentUser.value =
                CurrentUser(
                    user = JellyfinUser(id = UUID.randomUUID(), name = "User", serverId = fixtureServerId, accessToken = "token"),
                    server = JellyfinServer(id = fixtureServerId, name = "Server", url = "http://localhost", version = null),
                )
            advanceUntilIdle()

            verify { mockWorkManager.enqueueUniquePeriodicWork(SuggestionsWorker.WORK_NAME, any(), any()) }
            assertEquals(60000L, workRequestSlot.captured.workSpec.initialDelay)
        }

    @Test
    fun does_not_schedule_if_already_scheduled_for_same_user() =
        runTest {
            val userId = UUID.randomUUID()
            val workInfo = mockk<androidx.work.WorkInfo>()
            every { workInfo.state } returns androidx.work.WorkInfo.State.ENQUEUED
            val serverId = UUID.randomUUID()
            every { workInfo.tags } returns setOf("user:$userId", "server:$serverId")
            mockWorkInfos(listOf(workInfo))

            createService()
            currentUser.value =
                CurrentUser(
                    user = JellyfinUser(id = userId, name = "User", serverId = serverId, accessToken = "token"),
                    server = JellyfinServer(id = serverId, name = "Server", url = "http://localhost", version = null),
                )
            advanceUntilIdle()

            verify(exactly = 0) { mockWorkManager.enqueueUniquePeriodicWork(any(), any(), any()) }
        }

    @Test
    fun sameUserMovesServersThenSignsOut() =
        runTest(testDispatcher) {
            val first =
                dev.aldoborrero.peke.test
                    .currentUser()
            val a = first.copy(user = first.user.copy(serverId = first.server.id))
            val server = a.server.copy(id = UUID.randomUUID())
            val b = CurrentUser(server, a.user.copy(serverId = server.id))
            val active = mockk<androidx.work.WorkInfo>()
            every { active.state } returns androidx.work.WorkInfo.State.ENQUEUED
            every { active.tags } returns setOf("user:${a.user.id}", "server:${a.server.id}")
            mockWorkInfos(listOf(active))
            currentUser.value = a
            createService()
            advanceUntilIdle()
            currentUser.value = b
            advanceUntilIdle()
            currentUser.value = null
            advanceUntilIdle()
            val request = slot<PeriodicWorkRequest>()
            io.mockk.verifyOrder {
                mockWorkManager.enqueueUniquePeriodicWork(SuggestionsWorker.WORK_NAME, any(), capture(request))
                mockWorkManager.cancelUniqueWork(SuggestionsWorker.WORK_NAME)
            }
            assertEquals(
                server.id.toString(),
                request.captured.workSpec.input
                    .getString(SuggestionsWorker.PARAM_SERVER_ID),
            )
        }
}
