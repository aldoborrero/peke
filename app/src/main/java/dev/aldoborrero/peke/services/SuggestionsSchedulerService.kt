package dev.aldoborrero.peke.services

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ActivityContext
import dagger.hilt.android.scopes.ActivityScoped
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.services.hilt.IoDispatcher
import dev.aldoborrero.peke.util.ExceptionHandler
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.random.Random

@ActivityScoped
class SuggestionsSchedulerService
    @Inject
    constructor(
        @param:ActivityContext private val context: Context,
        private val serverRepository: ServerRepository,
        private val workManager: WorkManager,
        @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
    ) {
        private val activity =
            (context as? AppCompatActivity)
                ?: throw IllegalStateException(
                    "SuggestionsSchedulerService requires an AppCompatActivity context, but received: ${context::class.java.name}",
                )

        internal var initialDelaySecondsProvider: () -> Long = { 60L + Random.nextLong(0L, 121L) }

        init {
            activity.lifecycleScope.launch(dispatcher + ExceptionHandler()) {
                // Initial null is not logout. Keep the existing periodic schedule across starts.
                var hadUser = false
                serverRepository.current.collect { user ->
                    if (user == null || user.server.id != user.user.serverId || user.user.accessToken.isNullOrBlank()) {
                        if (hadUser) workManager.cancelUniqueWork(SuggestionsWorker.WORK_NAME)
                    } else {
                        hadUser = true
                        scheduleWork(user.user.id, user.server.id)
                    }
                }
            }
        }

        private suspend fun scheduleWork(
            userId: UUID,
            serverId: UUID,
        ) {
            val workInfos =
                withContext(dispatcher) {
                    workManager
                        .getWorkInfosForUniqueWork(SuggestionsWorker.WORK_NAME)
                        .get()
                }
            val activeWork =
                workInfos.firstOrNull {
                    !it.state.isFinished
                }
            val current = serverRepository.current.value
            if (current?.user?.id != userId || current.server.id != serverId) return
            // A legacy user-only tag cannot establish which server owns the request.
            if (activeWork != null && "user:$userId" in activeWork.tags && "server:$serverId" in activeWork.tags) return

            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

            val inputData =
                workDataOf(
                    SuggestionsWorker.PARAM_USER_ID to userId.toString(),
                    SuggestionsWorker.PARAM_SERVER_ID to serverId.toString(),
                )

            val periodicWorkRequestBuilder =
                PeriodicWorkRequestBuilder<SuggestionsWorker>(
                    repeatInterval = 12,
                    repeatIntervalTimeUnit = TimeUnit.HOURS,
                    flexTimeInterval = 1,
                    flexTimeIntervalUnit = TimeUnit.HOURS,
                ).setConstraints(constraints)
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        15,
                        TimeUnit.MINUTES,
                    ).setInputData(inputData)
                    .addTag("user:$userId")
                    .addTag("server:$serverId")

            val initialDelaySeconds = initialDelaySecondsProvider().coerceIn(60L, 180L)
            periodicWorkRequestBuilder.setInitialDelay(initialDelaySeconds, TimeUnit.SECONDS)

            Timber.i("Scheduling periodic SuggestionsWorker with ${initialDelaySeconds}s delay")

            workManager.enqueueUniquePeriodicWork(
                uniqueWorkName = SuggestionsWorker.WORK_NAME,
                existingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE,
                request = periodicWorkRequestBuilder.build(),
            )
        }
    }
