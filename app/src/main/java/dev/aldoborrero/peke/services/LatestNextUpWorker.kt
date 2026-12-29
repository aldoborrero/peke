package dev.aldoborrero.peke.services

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatActivity
import androidx.hilt.work.HiltWorker
import androidx.lifecycle.lifecycleScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ActivityContext
import dagger.hilt.android.scopes.ActivityScoped
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.util.ExceptionHandler
import dev.aldoborrero.peke.util.PekeDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltWorker
class LatestNextUpWorker
    @AssistedInject
    constructor(
        @Assisted private val context: Context,
        @Assisted workerParams: WorkerParameters,
        private val sessions: WorkerSessions,
        private val latestNextUpService: LatestNextUpService,
    ) : CoroutineWorker(context, workerParams) {
        override suspend fun doWork(): Result {
            Timber.d("Start")
            val serverId =
                inputData.getString(PARAM_SERVER_ID)?.toUUIDOrNull() ?: return Result.failure()
            val userId =
                inputData.getString(PARAM_USER_ID)?.toUUIDOrNull() ?: return Result.failure()

            try {
                val session = sessions.open(serverId, userId) ?: return Result.failure()
                latestNextUpService.updateRemovedFromNextUp(session)
                return Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (_: StaleWorkerSession) {
                return Result.failure()
            } catch (ex: Exception) {
                Timber.w("Error during updateRemovedFromNextUp")
                return Result.retry()
            }
        }

        companion object {
            const val WORK_NAME = "dev.aldoborrero.peke.services.LatestNextUpWorker"
            const val PARAM_USER_ID = "userId"
            const val PARAM_SERVER_ID = "serverId"
        }
    }

@ActivityScoped
class LatestNextUpSchedulerService
    @Inject
    constructor(
        @param:ActivityContext private val context: Context,
        private val serverRepository: ServerRepository,
        private val workManager: WorkManager,
    ) {
        private val activity =
            (context as? AppCompatActivity)
                ?: throw IllegalStateException(
                    "SuggestionsSchedulerService requires an AppCompatActivity context, but received: ${context::class.java.name}",
                )

        @VisibleForTesting
        internal var dispatcher: CoroutineDispatcher = PekeDispatchers.IO

        init {
            // No user yet at start isn't a sign out: cancelling then made the work run again at once on every start
            var hadUser = false
            activity.lifecycleScope.launch(ExceptionHandler()) {
                serverRepository.current.collect { user ->
                    if (user == null || user.server.id != user.user.serverId || user.user.accessToken.isNullOrBlank()) {
                        if (hadUser) workManager.cancelUniqueWork(LatestNextUpWorker.WORK_NAME)
                    } else {
                        hadUser = true
                        withContext(dispatcher) {
                            if (serverRepository.current.value === user) scheduleWork(user.user.id, user.server.id)
                        }
                    }
                }
            }
        }

        private suspend fun scheduleWork(
            userId: UUID,
            serverId: UUID,
        ) {
            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            val periodicWorkRequestBuilder =
                PeriodicWorkRequestBuilder<LatestNextUpWorker>(
                    repeatInterval = 4,
                    repeatIntervalTimeUnit = TimeUnit.HOURS,
                ).setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15,
                    TimeUnit.MINUTES,
                ).setConstraints(constraints)
                    .setInputData(
                        workDataOf(
                            LatestNextUpWorker.PARAM_USER_ID to userId.toString(),
                            LatestNextUpWorker.PARAM_SERVER_ID to serverId.toString(),
                        ),
                    )
            Timber.i("Scheduling periodic LatestNextUpWorker")

            // Keeps the schedule: replacing it on every start ran the work at once, a second read of the display preferences
            workManager.enqueueUniquePeriodicWork(
                uniqueWorkName = LatestNextUpWorker.WORK_NAME,
                existingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE,
                request = periodicWorkRequestBuilder.build(),
            )
        }
    }
