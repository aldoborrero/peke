package dev.aldoborrero.peke.ui.components

import androidx.lifecycle.SavedStateHandle
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.data.model.CollectionFolderFilter
import dev.aldoborrero.peke.data.model.GetItemsFilter
import dev.aldoborrero.peke.services.DeletedItem
import dev.aldoborrero.peke.services.MediaManagementService
import dev.aldoborrero.peke.ui.successQueryResult
import dev.aldoborrero.peke.ui.successResponse
import dev.aldoborrero.peke.util.GetItemsRequestHandler
import dev.aldoborrero.peke.util.PekeDispatchers
import dev.aldoborrero.peke.util.configure
import dev.aldoborrero.peke.util.reset
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.operations.UserLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionFolderViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private val mockApi = mockk<ApiClient>(relaxed = true)
    private val mockServerRepository = mockk<ServerRepository>(relaxed = true)
    private val mockMediaManagementService = mockk<MediaManagementService>(relaxed = true)
    private val mockUserLibraryApi = mockk<UserLibraryApi>()

    private val itemsRequest = slot<GetItemsRequest>()

    private val libraryId = UUID.randomUUID()

    private val library =
        BaseItemDto(
            id = libraryId,
            type = BaseItemKind.COLLECTION_FOLDER,
            collectionType = CollectionType.MUSIC,
        )

    @Before
    fun setUp() {
        PekeDispatchers.configure(testDispatcher)

        every { mockApi.userLibraryApi } returns mockUserLibraryApi
        coEvery { mockUserLibraryApi.getItem(libraryId) } returns successResponse(library)

        // No current user, so no saved LibraryDisplayInfo is consulted
        every { mockServerRepository.currentUser } returns null
        every { mockMediaManagementService.deletedItemFlow } returns MutableSharedFlow<DeletedItem>()

        mockkObject(GetItemsRequestHandler)
        coEvery { GetItemsRequestHandler.execute(mockApi, capture(itemsRequest)) } returns
            successQueryResult(totalRecordCount = LIBRARY_ITEM_COUNT)
    }

    @After
    fun tearDown() {
        PekeDispatchers.reset()
        unmockkObject(GetItemsRequestHandler)
    }

    private fun createViewModel(filter: GetItemsFilter) =
        CollectionFolderViewModel(
            savedStateHandle = SavedStateHandle(),
            api = mockApi,
            context = mockk(relaxed = true),
            serverRepository = mockServerRepository,
            libraryDisplayInfoDao = mockk(relaxed = true),
            favoriteWatchManager = mockk(relaxed = true),
            backdropService = mockk(relaxed = true),
            navigationManager = mockk(relaxed = true),
            userPreferencesService = mockk(relaxed = true),
            mediaManagementService = mockMediaManagementService,
            streamChoiceService = mockk(relaxed = true),
            serverReportService = mockk(relaxed = true),
            filterOptionCache = mockk(relaxed = true),
            itemId = libraryId.toString(),
            initialSortAndDirection = null,
            recursive = true,
            collectionFilter = CollectionFolderFilter(filter = filter),
            useSeriesForPrimary = false,
            defaultViewOptions = ViewOptionsSquare,
        )

    @Test
    fun `positionOfLetter counts movies within the library`() =
        runTest(testDispatcher) {
            val viewModel =
                createViewModel(
                    GetItemsFilter(
                        includeItemTypes = listOf(BaseItemKind.MOVIE),
                    ),
                )
            advanceUntilIdle()

            val position = viewModel.positionOfLetter('K')

            assertEquals(LIBRARY_ITEM_COUNT, position)
            assertEquals("K", itemsRequest.captured.nameLessThan)
            assertEquals(libraryId, itemsRequest.captured.parentId)
            assertEquals(listOf(BaseItemKind.MOVIE), itemsRequest.captured.includeItemTypes)
            assertEquals(0, itemsRequest.captured.limit)
        }

    companion object {
        private const val LIBRARY_ITEM_COUNT = 7315
    }
}
