package dev.aldoborrero.peke.services

import androidx.appcompat.app.AppCompatActivity
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.work.BackoffPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import dev.aldoborrero.peke.data.CurrentUser
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.test.server
import dev.aldoborrero.peke.test.user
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
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class LatestNextUpSchedulerServiceTest {
    @get:Rule val instantTaskExecutorRule = InstantTaskExecutorRule()
    private val testDispatcher = StandardTestDispatcher()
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

    private fun testUser() = server().let { CurrentUser(it, user(it.id)) }

    private fun createService() =
        LatestNextUpSchedulerService(
            context = mockActivity,
            serverRepository = mockServerRepository,
            workManager = mockWorkManager,
        ).also {
            it.dispatcher = testDispatcher
        }

    @Test
    fun schedules_four_hour_updates_with_exponential_backoff() =
        runTest(testDispatcher) {
            createService()
            currentUser.value = testUser()
            advanceUntilIdle()

            val request = slot<PeriodicWorkRequest>()
            verify { mockWorkManager.enqueueUniquePeriodicWork(LatestNextUpWorker.WORK_NAME, any(), capture(request)) }
            val spec = request.captured.workSpec
            assertEquals(4.hours.inWholeMilliseconds, spec.intervalDuration)
            assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
            assertEquals(15.minutes.inWholeMilliseconds, spec.backoffDelayDuration)
        }

    @Test
    fun cancels_latestNextUp_work_when_user_null() =
        runTest(testDispatcher) {
            createService()
            currentUser.value = testUser()
            advanceUntilIdle()

            currentUser.value = null
            advanceUntilIdle()

            verify { mockWorkManager.cancelUniqueWork(LatestNextUpWorker.WORK_NAME) }
            verify(exactly = 0) { mockWorkManager.cancelUniqueWork(SuggestionsWorker.WORK_NAME) }
        }

    @Test
    fun switchThenLogoutSubmitsBothOwnersInOrderBeforeCancel() =
        runTest(testDispatcher) {
            val a = testUser()
            val b = testUser()
            createService()
            currentUser.value = a
            advanceUntilIdle()
            currentUser.value = b
            advanceUntilIdle()
            currentUser.value = null
            advanceUntilIdle()
            val requests = mutableListOf<PeriodicWorkRequest>()
            io.mockk.verifySequence {
                mockWorkManager.enqueueUniquePeriodicWork(LatestNextUpWorker.WORK_NAME, any(), capture(requests))
                mockWorkManager.enqueueUniquePeriodicWork(LatestNextUpWorker.WORK_NAME, any(), capture(requests))
                mockWorkManager.cancelUniqueWork(LatestNextUpWorker.WORK_NAME)
            }
            assertEquals(
                listOf(a, b).map { it.server.id.toString() to it.user.id.toString() },
                requests.map {
                    it.workSpec.input.getString("serverId") to it.workSpec.input.getString("userId")
                },
            )
        }

    @Test
    fun keeps_latestNextUp_work_when_no_user_yet() =
        runTest(testDispatcher) {
            createService()
            advanceUntilIdle()

            verify(exactly = 0) { mockWorkManager.cancelUniqueWork(any()) }
        }
}
