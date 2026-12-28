package dev.aldoborrero.peke.services

import dev.aldoborrero.peke.kids.KidsItemTypes
import dev.aldoborrero.peke.ui.successQueryResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.operations.ItemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class VideoPlaylistTest {
    private fun item(type: BaseItemKind) = BaseItemDto(id = UUID.randomUUID(), type = type)

    @Test
    fun `playlists request videos and skip music and photos even if returned by the server`() =
        runTest {
            val items = mockk<ItemsApi>()
            val api = mockk<ApiClient> { every { itemsApi } returns items }
            val creator = PlaylistCreator(mockk(), api, mockk(relaxed = true))
            val request = slot<GetItemsRequest>()
            val homeVideo = item(BaseItemKind.VIDEO)
            val clip = item(BaseItemKind.MUSIC_VIDEO)
            coEvery { items.getItems(capture(request)) } returns
                successQueryResult(listOf(homeVideo, item(BaseItemKind.PHOTO), item(BaseItemKind.AUDIO), clip))

            val result = creator.createFrom(item(BaseItemKind.PLAYLIST)) as PlaylistCreationResult.Success

            assertTrue(
                request.captured.excludeItemTypes
                    .orEmpty()
                    .containsAll(KidsItemTypes.EXCLUDED),
            )
            assertEquals(listOf(homeVideo.id, clip.id), result.playlist.items.map { it.id })
        }
}
