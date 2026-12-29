package dev.aldoborrero.peke.services

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.aldoborrero.peke.preferences.AppPreference
import dev.aldoborrero.peke.preferences.AppPreferences
import dev.aldoborrero.peke.util.GetItemsRequestHandler
import dev.aldoborrero.peke.util.PekeDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import kotlin.coroutines.CoroutineContext

private val BaseItemDto.relevantId: UUID get() = seriesId ?: id

@HiltWorker
class SuggestionsWorker
    @AssistedInject
    constructor(
        @Assisted private val context: Context,
        @Assisted workerParams: WorkerParameters,
        private val sessions: WorkerSessions,
        private val preferences: DataStore<AppPreferences>,
        private val cache: SuggestionsCache,
    ) : CoroutineWorker(context, workerParams) {
        override suspend fun doWork(): Result {
            val serverId = inputData.getString(PARAM_SERVER_ID)?.toUUIDOrNull() ?: return Result.failure()
            val userId = inputData.getString(PARAM_USER_ID)?.toUUIDOrNull() ?: return Result.failure()
            val requestedParentId = inputData.getString(PARAM_PARENT_ID)?.toUUIDOrNull()
            val requestedItemKind =
                inputData
                    .getString(PARAM_ITEM_KIND)
                    ?.let { runCatching { BaseItemKind.fromName(it) }.getOrNull() }
            val onDemand = inputData.getString(PARAM_PARENT_ID) != null || inputData.getString(PARAM_ITEM_KIND) != null
            val mode = if (onDemand) "on-demand" else "periodic"
            Timber.d("Starting SuggestionsWorker mode=%s", mode)
            if (onDemand && (requestedParentId == null || requestedItemKind == null)) {
                Timber.w("Invalid on-demand suggestions input")
                return Result.failure()
            }

            try {
                val session = sessions.open(serverId, userId) ?: return Result.failure()
                val prefs = preferences.data.firstOrNull() ?: AppPreferences.getDefaultInstance()
                val itemsPerRow =
                    prefs.homePagePreferences.maxItemsPerRow
                        .takeIf { it > 0 }
                        ?: AppPreference.HomePageItems.defaultValue.toInt()

                val context = PekeDispatchers.IO.limitedParallelism(2, "fetchSuggestions")
                if (requestedParentId != null && requestedItemKind != null) {
                    Timber.d(
                        "Fetching on-demand suggestions for parent=%s kind=%s",
                        requestedParentId,
                        requestedItemKind,
                    )
                    fetchAndCacheSuggestions(
                        context,
                        requestedParentId,
                        session,
                        requestedItemKind,
                        itemsPerRow,
                    )
                    Timber.d(
                        "Completed on-demand suggestions for parent=%s kind=%s",
                        requestedParentId,
                        requestedItemKind,
                    )
                    return Result.success()
                }

                val views =
                    session.request { api ->
                        api.userViewsApi
                            .getUserViews(userId = userId)
                            .content.items
                            .orEmpty()
                    }
                if (views.isEmpty()) {
                    Timber.d("No user views found for periodic suggestions refresh")
                    return Result.success()
                }
                val supportedViews =
                    views.mapNotNull { view ->
                        getTypeForCollection(view.collectionType)?.let {
                            SuggestionsView(view.id, it)
                        }
                    }
                val skippedCount = views.size - supportedViews.size
                Timber.d(
                    "Refreshing periodic suggestions for %d supported views; skipped=%d",
                    supportedViews.size,
                    skippedCount,
                )
                val results =
                    supervisorScope {
                        supportedViews
                            .map { view ->
                                async(PekeDispatchers.IO) {
                                    runCatching {
                                        Timber.v("Fetching suggestions for parent=%s kind=%s", view.id, view.itemKind)
                                        fetchAndCacheSuggestions(
                                            context,
                                            view.id,
                                            session,
                                            view.itemKind,
                                            itemsPerRow,
                                        )
                                        ensureActive()
                                    }.onFailure { e ->
                                        if (e is CancellationException || e is StaleWorkerSession) throw e
                                        Timber.w("Failed to fetch suggestions")
                                    }
                                }
                            }.awaitAll()
                    }
                session.checkCurrent()
                val successCount = results.count { it.isSuccess }
                val failureCount = results.count { it.isFailure }
                if (failureCount > 0 && successCount == 0) {
                    Timber.w("All attempts failed ($failureCount views), scheduling retry")
                    return Result.retry()
                }
                Timber.d("Completed with $successCount successes and $failureCount failures")
                return Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (_: StaleWorkerSession) {
                return Result.failure()
            } catch (ex: ApiClientException) {
                Timber.w("SuggestionsWorker ApiClientException, mode=%s", mode)
                if (mode == "on-demand") {
                    return Result.failure()
                }
                return Result.retry()
            } catch (e: Exception) {
                Timber.e("SuggestionsWorker failed")
                return Result.failure()
            }
        }

        private suspend fun fetchAndCacheSuggestions(
            coroutineContext: CoroutineContext,
            parentId: UUID,
            session: WorkerSession,
            itemKind: BaseItemKind,
            itemsPerRow: Int,
        ) {
            val suggestions =
                fetchSuggestions(
                    coroutineContext,
                    parentId,
                    session,
                    itemKind,
                    itemsPerRow,
                )
            val newIds = suggestions.map { it.id }
            session.checkCurrent()
            val cachedIds = cache.get(session.serverId, session.userId, parentId, itemKind)?.ids
            session.checkCurrent()
            if (cachedIds == newIds) {
                Timber.v(
                    "Suggestions unchanged for parent=%s kind=%s count=%d; skipping cache write",
                    parentId,
                    itemKind,
                    newIds.size,
                )
                return
            }
            cache.put(
                session.serverId,
                session.userId,
                parentId,
                itemKind,
                newIds,
            )
            if (newIds.isEmpty()) {
                Timber.d("Cached empty suggestions for parent=%s kind=%s", parentId, itemKind)
            } else {
                Timber.d(
                    "Cached %d suggestions for parent=%s kind=%s",
                    newIds.size,
                    parentId,
                    itemKind,
                )
            }
        }

        private suspend fun fetchSuggestions(
            coroutineContext: CoroutineContext,
            parentId: UUID,
            session: WorkerSession,
            itemKind: BaseItemKind,
            itemsPerRow: Int,
        ): List<BaseItemDto> =
            coroutineScope {
                val isSeries = itemKind == BaseItemKind.SERIES
                val historyItemType = if (isSeries) BaseItemKind.EPISODE else itemKind

                val contextualLimit = (itemsPerRow * 0.4).toInt().coerceAtLeast(1)
                val randomLimit = (itemsPerRow * 0.3).toInt().coerceAtLeast(1)
                val freshLimit = (itemsPerRow * 0.3).toInt().coerceAtLeast(1)

                val historyDeferred =
                    async(coroutineContext) {
                        fetchItems(
                            parentId = parentId,
                            session = session,
                            itemKind = historyItemType,
                            sortBy = ItemSortBy.DATE_PLAYED,
                            isPlayed = true,
                            limit = 20,
                            extraFields = listOf(ItemFields.GENRES),
                        ).distinctBy { it.relevantId }.take(3)
                    }

                val seedItems = historyDeferred.await()

                val allGenreIds =
                    seedItems
                        .flatMap { it.genreItems?.mapNotNull { g -> g.id } ?: emptyList() }
                        .distinct()

                val excludeIds = seedItems.mapTo(HashSet()) { it.relevantId }

                val contextualDeferred =
                    async(coroutineContext) {
                        if (allGenreIds.isEmpty()) {
                            emptyList()
                        } else {
                            fetchItems(
                                parentId = parentId,
                                session = session,
                                itemKind = itemKind,
                                sortBy = ItemSortBy.RANDOM,
                                isPlayed = false,
                                limit = contextualLimit,
                                genreIds = allGenreIds,
                                excludeItemIds = excludeIds.toList(),
                            )
                        }
                    }

                val randomDeferred =
                    async(coroutineContext) {
                        fetchItems(
                            parentId = parentId,
                            session = session,
                            itemKind = itemKind,
                            sortBy = ItemSortBy.RANDOM,
                            isPlayed = false,
                            limit = randomLimit,
                        )
                    }

                val freshDeferred =
                    async(coroutineContext) {
                        fetchItems(
                            parentId = parentId,
                            session = session,
                            itemKind = itemKind,
                            sortBy = ItemSortBy.DATE_CREATED,
                            sortOrder = SortOrder.DESCENDING,
                            isPlayed = false,
                            limit = freshLimit,
                        )
                    }
                withContext(PekeDispatchers.Default) {
                    val contextual = contextualDeferred.await()
                    val random = randomDeferred.await()
                    val fresh = freshDeferred.await()

                    (contextual + fresh + random)
                        .asSequence()
                        .distinctBy { it.id }
                        .filterNot { excludeIds.contains(it.relevantId) }
                        .toList()
                        .shuffled()
                        .take(itemsPerRow)
                }
            }

        private suspend fun fetchItems(
            parentId: UUID,
            session: WorkerSession,
            itemKind: BaseItemKind,
            sortBy: ItemSortBy,
            isPlayed: Boolean,
            limit: Int,
            sortOrder: SortOrder? = null,
            genreIds: List<UUID>? = null,
            excludeItemIds: List<UUID>? = null,
            extraFields: List<ItemFields> = emptyList(),
        ): List<BaseItemDto> {
            val request =
                GetItemsRequest(
                    parentId = parentId,
                    userId = session.userId,
                    fields = extraFields,
                    includeItemTypes = listOf(itemKind),
                    genreIds = genreIds,
                    recursive = true,
                    isPlayed = isPlayed,
                    excludeItemIds = excludeItemIds,
                    sortBy = listOf(sortBy),
                    sortOrder = sortOrder?.let { listOf(it) },
                    limit = limit,
                    enableTotalRecordCount = false,
                    imageTypeLimit = 0,
                )
            return session.request { api ->
                GetItemsRequestHandler
                    .execute(api, request)
                    .content.items
                    .orEmpty()
            }
        }

        companion object {
            const val WORK_NAME = "dev.aldoborrero.peke.services.SuggestionsWorker"
            const val PARAM_USER_ID = "userId"
            const val PARAM_SERVER_ID = "serverId"
            const val PARAM_PARENT_ID = "parentId"
            const val PARAM_ITEM_KIND = "itemKind"

            fun getOnDemandWorkName(
                serverId: UUID,
                userId: UUID,
                parentId: UUID,
                itemKind: BaseItemKind,
            ): String = "$WORK_NAME.onDemand.$serverId.$userId.$parentId.${itemKind.serialName}"

            fun getOnDemandWorkTag(
                serverId: UUID,
                userId: UUID,
                parentId: UUID,
                itemKind: BaseItemKind,
            ): String = "suggestions:$serverId:$userId:$parentId:${itemKind.serialName}"

            fun getTypeForCollection(collectionType: CollectionType?): BaseItemKind? =
                when (collectionType) {
                    CollectionType.MOVIES -> BaseItemKind.MOVIE
                    CollectionType.TVSHOWS -> BaseItemKind.SERIES
                    else -> null
                }
        }

        private data class SuggestionsView(
            val id: UUID,
            val itemKind: BaseItemKind,
        )
    }
