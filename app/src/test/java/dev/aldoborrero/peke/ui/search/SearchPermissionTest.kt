package dev.aldoborrero.peke.ui.search

import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.viewModelScope
import dev.aldoborrero.peke.data.CurrentUser
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.data.model.JellyfinUser
import dev.aldoborrero.peke.kids.KidsModeService
import dev.aldoborrero.peke.kids.KidsModeState
import dev.aldoborrero.peke.kids.data.KidProfile
import dev.aldoborrero.peke.services.KeyValueService
import dev.aldoborrero.peke.services.NavDrawerItemState
import dev.aldoborrero.peke.services.NavDrawerService
import dev.aldoborrero.peke.ui.main.settings.Library
import dev.aldoborrero.peke.ui.successQueryResult
import dev.aldoborrero.peke.util.PekeDispatchers
import dev.aldoborrero.peke.util.configure
import dev.aldoborrero.peke.util.reset
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.operations.ItemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class SearchPermissionTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val kid = JellyfinUser(rowId = 1, id = UUID.randomUUID(), name = "kid", serverId = UUID.randomUUID(), accessToken = "k")
    private val current = MutableStateFlow<CurrentUser?>(CurrentUser(mockk(), kid))
    private val allowed = KidsModeState.Active(KidProfile(userId = kid.rowId, searchAllowed = true), kid)
    private val mode = MutableStateFlow<KidsModeState>(allowed)
    private val items = mockk<ItemsApi>()
    private lateinit var model: SearchViewModel

    @Before
    fun setup() {
        PekeDispatchers.configure(dispatcher)
        val library = Library(UUID.randomUUID(), "movies", BaseItemKind.COLLECTION_FOLDER, CollectionType.MOVIES, false)
        val api = mockk<ApiClient>()
        every { api.itemsApi } returns items
        val repository = mockk<ServerRepository>()
        every { repository.current } returns current
        every { repository.currentUser } answers { current.value?.user }
        every { repository.currentUserDto } returns null
        val kids = mockk<KidsModeService>()
        every { kids.state } returns mode
        every { kids.isActive } returns true
        val drawer = mockk<NavDrawerService>()
        every { drawer.state } returns MutableStateFlow(NavDrawerItemState(allLibraries = listOf(library)))
        model =
            SearchViewModel(
                context = mockk(),
                api = api,
                navigationManager = mockk(),
                appPreferences = mockk(),
                voiceInputManager = mockk(relaxed = true),
                userPreferencesService = mockk(),
                serverRepository = repository,
                favoriteWatchManager = mockk(),
                serverReportService = mockk(),
                liveTvService = mockk(),
                keyValueService =
                    KeyValueService(
                        dataStore = mockk { every { data } returns flowOf(emptyPreferences()) },
                        serverDao = mockk(),
                    ),
                navDrawerService = drawer,
                kidsModeService = kids,
            )
    }

    @After
    fun tearDown() {
        if (::model.isInitialized) model.viewModelScope.cancel()
        PekeDispatchers.reset()
    }

    @Test
    fun `revocation clears combined results and blocks both search modes`() =
        runTest(dispatcher) {
            coEvery { items.getItems(any<GetItemsRequest>()) } returns successQueryResult()
            model.search("query", combined = true)
            assertTrue(model.state.value.combinedResults is SearchResult.Success)
            mode.value = allowed.copy(profile = allowed.profile.copy(searchAllowed = false))
            model.search("next", combined = true)
            model.search("next", force = true)
            assertEquals(SearchResult.NoQuery, model.state.value.combinedResults)
            coVerify(exactly = 1) { items.getItems(any<GetItemsRequest>()) }
        }

    @Test
    fun `revoking search cancels a pending combined request`() =
        runTest(dispatcher) {
            var cancelled = false
            coEvery { items.getItems(any<GetItemsRequest>()) } coAnswers {
                try {
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
            model.search("query", combined = true)
            assertEquals(SearchResult.Searching, model.state.value.combinedResults)
            mode.value = allowed.copy(profile = allowed.profile.copy(searchAllowed = false))
            assertTrue(cancelled)
            assertEquals(SearchResult.NoQuery, model.state.value.combinedResults)
        }

    @Test
    fun `switching users cancels row requests before the profile catches up`() =
        runTest(dispatcher) {
            var pending = 0
            coEvery { items.getItems(any<GetItemsRequest>()) } coAnswers {
                pending++
                try {
                    awaitCancellation()
                } finally {
                    pending--
                }
            }
            model.search("query")
            assertTrue(pending > 0)
            val sibling = kid.copy(rowId = 2, id = UUID.randomUUID())
            current.value = CurrentUser(mockk(), sibling)
            assertEquals(0, pending)
            mode.value = KidsModeState.Loading
            model.search("loading")
            mode.value = KidsModeState.Active(allowed.profile.copy(userId = sibling.rowId), sibling)
            model.search("sibling")
            assertEquals(0, pending)
            assertTrue(
                model.state.value.results.values
                    .all { it == SearchResult.NoQuery },
            )
        }
}
