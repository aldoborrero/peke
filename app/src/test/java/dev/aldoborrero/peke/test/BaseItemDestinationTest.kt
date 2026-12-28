package dev.aldoborrero.peke.test

import dev.aldoborrero.peke.data.model.BaseItem
import dev.aldoborrero.peke.ui.nav.Destination
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class BaseItemDestinationTest {
    @Test
    fun audioWithAlbumId_staysBlockedInsteadOfOpeningAnAlbum() {
        val songId = UUID.randomUUID()
        val albumId = UUID.randomUUID()
        val item = BaseItem(song(id = songId, albumId = albumId), false)

        val dest = item.destination()

        assertEquals(Destination.MediaItem::class, dest::class)
        assertEquals(songId, (dest as Destination.MediaItem).itemId)
        org.junit.Assert.assertTrue(
            dev.aldoborrero.peke.kids.KidsItemTypes
                .refuses(dest),
        )
    }

    @Test
    fun audioWithoutAlbumId_returnsSelfAsMediaItem() {
        val songId = UUID.randomUUID()
        val item = BaseItem(song(id = songId, albumId = null), false)

        val dest = item.destination()

        assertEquals(songId, (dest as Destination.MediaItem).itemId)
        assertEquals(BaseItemKind.AUDIO, dest.type)
    }

    @Test
    fun movie_usesStandardDestination() {
        val movieId = UUID.randomUUID()
        val item = BaseItem(movie(id = movieId), false)

        val dest = item.destination()

        assertEquals(movieId, (dest as Destination.MediaItem).itemId)
        assertEquals(BaseItemKind.MOVIE, dest.type)
    }
}
