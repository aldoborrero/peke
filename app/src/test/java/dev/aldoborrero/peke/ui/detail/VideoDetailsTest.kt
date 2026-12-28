package dev.aldoborrero.peke.ui.detail

import dev.aldoborrero.peke.services.MediaManagementService
import dev.aldoborrero.peke.ui.detail.movie.MovieViewModel
import dev.aldoborrero.peke.ui.detail.series.SeriesPageType
import dev.aldoborrero.peke.ui.detail.series.SeriesViewModel
import dev.aldoborrero.peke.ui.successQueryResult
import dev.aldoborrero.peke.ui.successResponse
import dev.aldoborrero.peke.util.PekeDispatchers
import dev.aldoborrero.peke.util.configure
import dev.aldoborrero.peke.util.reset
import dev.aldoborrero.peke.util.successValue
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.operations.ItemsApi
import org.jellyfin.sdk.api.operations.LibraryApi
import org.jellyfin.sdk.api.operations.UserLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.BaseItemPerson
import org.jellyfin.sdk.model.api.ChapterInfo
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class VideoDetailsTest {
    private val dispatcher = StandardTestDispatcher()
    private val api = mockk<ApiClient>()
    private val items = mockk<ItemsApi>()
    private val library = mockk<LibraryApi>()
    private val userLibrary = mockk<UserLibraryApi>()
    private val media = mockk<MediaManagementService>(relaxed = true)
    private val id = UUID.randomUUID()
    private val director = BaseItemPerson(id = UUID.randomUUID(), name = "Director", type = PersonKind.DIRECTOR)
    private val similar = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.MOVIE)

    @Before
    fun setUp() {
        PekeDispatchers.configure(dispatcher)
        every { api.itemsApi } returns items
        every { api.libraryApi } returns library
        every { api.userLibraryApi } returns userLibrary
        every { media.deletedItemFlow } returns MutableSharedFlow()
        coEvery { library.getSimilarItems(any<GetSimilarItemsRequest>()) } returns successQueryResult(listOf(similar))
    }

    @After
    fun tearDown() = PekeDispatchers.reset()

    @Test
    fun `movie keeps credits and chapters without looking up cast favorites`() =
        runTest(dispatcher) {
            val chapter = ChapterInfo(startPositionTicks = 0, name = "Opening", imageDateModified = LocalDateTime.MIN)
            val movie =
                BaseItemDto(
                    id = id,
                    type = BaseItemKind.MOVIE,
                    people = listOf(director),
                    chapters = listOf(chapter),
                )
            coEvery { userLibrary.getItem(id) } returns successResponse(movie)
            val model =
                MovieViewModel(
                    api = api,
                    context = mockk(),
                    navigationManager = mockk(),
                    serverRepository = mockk(relaxed = true),
                    itemPlaybackRepository = mockk(relaxed = true),
                    streamChoiceService = mockk(),
                    serverReportService = mockk(),
                    favoriteWatchManager = mockk(relaxed = true),
                    extrasService = mockk(relaxed = true),
                    userPreferencesService = mockk(relaxed = true),
                    backdropService = mockk(relaxed = true),
                    mediaManagementService = media,
                    itemId = id,
                )
            advanceUntilIdle()
            model.setFavorite(similar.id, true)
            advanceUntilIdle()
            val state = model.state.value
            assertEquals(movie, state.movie?.data)
            assertEquals("Opening", state.chapters.single().name)
            assertEquals(similar.id, state.similar.single().id)
            coVerify(exactly = 2) { userLibrary.getItem(id) }
            coVerify(exactly = 0) { items.getItems(ids = any()) }
            coVerify(exactly = 0) { items.getItems(any<GetItemsRequest>()) }
        }

    @Test
    fun `series loads seasons but never requests cast favorites on load or refresh`() =
        runTest(dispatcher) {
            val series = BaseItemDto(id = id, type = BaseItemKind.SERIES, people = listOf(director))
            val season = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.SEASON)
            coEvery { userLibrary.getItem(id) } returns successResponse(series)
            coEvery { items.getItems(any<GetItemsRequest>()) } returns successQueryResult(listOf(season))
            val model =
                SeriesViewModel(
                    api = api,
                    context = mockk(),
                    serverRepository = mockk(relaxed = true),
                    navigationManager = mockk(),
                    itemPlaybackRepository = mockk(),
                    favoriteWatchManager = mockk(relaxed = true),
                    extrasService = mockk(relaxed = true),
                    streamChoiceService = mockk(),
                    serverReportService = mockk(),
                    userPreferencesService = mockk(),
                    backdropService = mockk(relaxed = true),
                    mediaManagementService = media,
                    itemHandOver = mockk(),
                    seriesId = id,
                    seasonEpisodeIds = null,
                    seriesPageType = SeriesPageType.DETAILS,
                )
            advanceUntilIdle()
            model.setFavorite(id, true, null)
            advanceUntilIdle()
            val state = model.state.value
            assertEquals(series, state.series.successValue?.data)
            assertEquals(season.id, state.seasons.single()?.id)
            assertEquals(similar.id, state.similar.single().id)
            coVerify(exactly = 2) { userLibrary.getItem(id) }
            coVerify(exactly = 0) { items.getItems(ids = any()) }
            coVerify(exactly = 0) { items.getItems(match<GetItemsRequest> { !it.ids.isNullOrEmpty() }) }
        }
}
