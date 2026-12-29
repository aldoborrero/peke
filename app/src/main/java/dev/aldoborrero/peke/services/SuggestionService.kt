package dev.aldoborrero.peke.services

import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.data.model.BaseItem
import dev.aldoborrero.peke.data.model.JellyfinUser
import dev.aldoborrero.peke.util.GetItemsRequestHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SuggestionsResource {
    data object Loading : SuggestionsResource

    data class Success(
        val items: List<BaseItem>,
    ) : SuggestionsResource

    data object Empty : SuggestionsResource
}

@Singleton
class SuggestionService
    @Inject
    constructor(
        private val sessions: WorkerSessions,
        private val serverRepository: ServerRepository,
        private val cache: SuggestionsCache,
        private val workManager: WorkManager,
    ) {
        @OptIn(ExperimentalCoroutinesApi::class)
        fun getSuggestionsFlow(
            parentId: UUID,
            itemKind: BaseItemKind,
        ): Flow<SuggestionsResource> {
            return serverRepository.currentUserFlow
                .flatMapLatest { user ->
                    val userId = user?.id ?: return@flatMapLatest flowOf(SuggestionsResource.Empty)
                    val session =
                        sessions.open(user.serverId, userId, allowRestore = false)
                            ?: return@flatMapLatest flowOf(SuggestionsResource.Empty)
                    val cachedSuggestions = cache.get(user.serverId, userId, parentId, itemKind)
                    if (!session.isCurrent()) return@flatMapLatest flowOf(SuggestionsResource.Empty)
                    if (cachedSuggestions == null) {
                        val workName = SuggestionsWorker.getOnDemandWorkName(user.serverId, userId, parentId, itemKind)
                        Timber.d(
                            "No cached suggestions for parent=%s kind=%s; scheduling one-time suggestions refresh",
                            parentId,
                            itemKind,
                        )
                        enqueueSuggestionsWork(user, parentId, itemKind, workName)
                        workManager
                            .getWorkInfosForUniqueWorkFlow(workName)
                            .map { workInfos ->
                                cache.get(user.serverId, userId, parentId, itemKind)?.let {
                                    Timber.d(
                                        "Loaded cached suggestions after work update for parent=%s kind=%s count=%d",
                                        parentId,
                                        itemKind,
                                        it.ids.size,
                                    )
                                    return@map it.toResource(session, parentId, itemKind)
                                }
                                val states = workInfos.map { it.state }.distinct()
                                Timber.v(
                                    "Observed suggestions work states for parent=%s kind=%s states=%s",
                                    parentId,
                                    itemKind,
                                    states,
                                )
                                val isActive =
                                    workInfos.any {
                                        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
                                    }
                                if (isActive) SuggestionsResource.Loading else SuggestionsResource.Empty
                            }
                    } else {
                        Timber.v(
                            "Using cached suggestions for parent=%s kind=%s count=%d",
                            parentId,
                            itemKind,
                            cachedSuggestions.ids.size,
                        )
                        flow {
                            emit(cachedSuggestions.toResource(session, parentId, itemKind))
                        }
                    }
                }.buffer(0)
        }

        private fun enqueueSuggestionsWork(
            user: JellyfinUser,
            parentId: UUID,
            itemKind: BaseItemKind,
            workName: String,
        ) {
            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            val request =
                OneTimeWorkRequestBuilder<SuggestionsWorker>()
                    .setConstraints(constraints)
                    .setInputData(
                        workDataOf(
                            SuggestionsWorker.PARAM_USER_ID to user.id.toString(),
                            SuggestionsWorker.PARAM_SERVER_ID to user.serverId.toString(),
                            SuggestionsWorker.PARAM_PARENT_ID to parentId.toString(),
                            SuggestionsWorker.PARAM_ITEM_KIND to itemKind.serialName,
                        ),
                    ).addTag(SuggestionsWorker.getOnDemandWorkTag(user.serverId, user.id, parentId, itemKind))
                    .build()

            workManager.enqueueUniqueWork(
                workName,
                ExistingWorkPolicy.REPLACE,
                request,
            )
            Timber.d(
                "Enqueued on-demand suggestions for parent=%s kind=%s",
                parentId,
                itemKind,
            )
        }

        private suspend fun CachedSuggestions.toResource(
            session: WorkerSession,
            parentId: UUID,
            itemKind: BaseItemKind,
        ): SuggestionsResource {
            if (ids.isEmpty()) {
                Timber.d("Cached suggestions are empty for parent=%s kind=%s", parentId, itemKind)
                return SuggestionsResource.Empty
            }
            return try {
                SuggestionsResource.Success(fetchItemsByIds(session, ids, itemKind))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w("Failed to fetch items")
                SuggestionsResource.Empty
            }
        }

        private suspend fun fetchItemsByIds(
            session: WorkerSession,
            ids: List<UUID>,
            itemKind: BaseItemKind,
        ): List<BaseItem> {
            val isSeries = itemKind == BaseItemKind.SERIES
            val request =
                GetItemsRequest(
                    ids = ids,
                    fields = listOf(ItemFields.PRIMARY_IMAGE_ASPECT_RATIO, ItemFields.OVERVIEW),
                )
            return session.request { api ->
                GetItemsRequestHandler
                    .execute(api, request)
                    .content.items
                    .map { BaseItem.from(it, api, isSeries) }
            }
        }
    }
