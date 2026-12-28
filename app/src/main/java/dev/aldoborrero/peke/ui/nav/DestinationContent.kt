package dev.aldoborrero.peke.ui.nav

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import dev.aldoborrero.peke.R
import dev.aldoborrero.peke.data.filter.DefaultForGenresFilterOptions
import dev.aldoborrero.peke.data.filter.DefaultForStudiosFilterOptions
import dev.aldoborrero.peke.kids.LocalKidsMode
import dev.aldoborrero.peke.kids.isActive
import dev.aldoborrero.peke.kids.livetv.KidsLiveGuide
import dev.aldoborrero.peke.kids.playback.KidsDirectPlay
import dev.aldoborrero.peke.kids.playback.KidsDirectPlayPage
import dev.aldoborrero.peke.kids.ui.GrownUpGuard
import dev.aldoborrero.peke.kids.ui.KidsChannelRefusedPage
import dev.aldoborrero.peke.kids.ui.KidsTimesUpPage
import dev.aldoborrero.peke.kids.ui.isGrownUp
import dev.aldoborrero.peke.kids.ui.rules.KidRulesPage
import dev.aldoborrero.peke.kids.ui.stats.KidStatsPage
import dev.aldoborrero.peke.preferences.UserPreferences
import dev.aldoborrero.peke.ui.components.ItemGrid
import dev.aldoborrero.peke.ui.components.LicenseInfo
import dev.aldoborrero.peke.ui.data.MovieSortOptions
import dev.aldoborrero.peke.ui.data.rememberSortOptions
import dev.aldoborrero.peke.ui.detail.CollectionFolderGeneric
import dev.aldoborrero.peke.ui.detail.CollectionFolderMovie
import dev.aldoborrero.peke.ui.detail.CollectionFolderPlaylist
import dev.aldoborrero.peke.ui.detail.CollectionFolderTv
import dev.aldoborrero.peke.ui.detail.DebugPage
import dev.aldoborrero.peke.ui.detail.FavoritesPage
import dev.aldoborrero.peke.ui.detail.HomeRowGrid
import dev.aldoborrero.peke.ui.detail.PersonPage
import dev.aldoborrero.peke.ui.detail.PlaylistDetails
import dev.aldoborrero.peke.ui.detail.collection.CollectionDetails
import dev.aldoborrero.peke.ui.detail.episode.EpisodeDetails
import dev.aldoborrero.peke.ui.detail.livetv.TvGuideGrid
import dev.aldoborrero.peke.ui.detail.movie.MovieDetails
import dev.aldoborrero.peke.ui.detail.series.SeriesDetails
import dev.aldoborrero.peke.ui.detail.series.SeriesOverview
import dev.aldoborrero.peke.ui.main.HomePage
import dev.aldoborrero.peke.ui.main.settings.HomeSettingsPage
import dev.aldoborrero.peke.ui.playback.PlaybackPage
import dev.aldoborrero.peke.ui.preferences.InstallUpdatePage
import dev.aldoborrero.peke.ui.preferences.PreferencesPage
import dev.aldoborrero.peke.ui.preferences.subtitle.SubtitleStylePage
import dev.aldoborrero.peke.ui.preferences.user.UserProfilePreferencesPage
import dev.aldoborrero.peke.ui.search.SearchPage
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import timber.log.Timber

/**
 * Chose the page for the [Destination]
 */
@Composable
fun DestinationContent(
    destination: Destination,
    preferences: UserPreferences,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (destination.fullScreen) {
        LaunchedEffect(Unit) { onClearBackdrop.invoke() }
    }
    if (LocalKidsMode.current.isActive && KidsDirectPlay.handles(destination)) {
        KidsDirectPlayPage(destination, modifier)
        return
    }
    // Grown-up pages render only while a parent grant is live; otherwise the gate asks first (C12)
    if (destination.isGrownUp()) {
        GrownUpGuard(inKidPages = true, modifier = modifier, destination = destination) {
            DestinationPage(destination, preferences, onClearBackdrop, modifier)
        }
    } else {
        DestinationPage(destination, preferences, onClearBackdrop, modifier)
    }
}

/**
 * The page for [destination], without the guard [DestinationContent] puts around grown-up pages: a caller that renders
 * it directly guards it itself
 */
@Composable
internal fun DestinationPage(
    destination: Destination,
    preferences: UserPreferences,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (destination) {
        is Destination.Home -> {
            // The kids home has no backdrop (HomeRailPekeTV)
            if (LocalKidsMode.current.isActive) LaunchedEffect(Unit) { onClearBackdrop.invoke() }
            HomePage(
                preferences = preferences,
                modifier = modifier,
            )
        }

        is Destination.HomeSettings -> {
            HomeSettingsPage(preferences, modifier)
        }

        is Destination.Playback -> {
            PlaybackPage(
                preferences = preferences,
                destination = destination,
                modifier = modifier,
            )
        }

        is Destination.PlaybackList -> {
            PlaybackPage(
                preferences = preferences,
                destination = destination,
                modifier = modifier,
            )
        }

        is Destination.Settings -> {
            PreferencesPage(
                preferences.appPreferences,
                destination.screen,
                modifier,
            )
        }

        is Destination.SubtitleSettings -> {
            SubtitleStylePage(
                preferences.appPreferences,
                destination.hdr,
                modifier,
            )
        }

        Destination.UserAppPreferences -> {
            UserProfilePreferencesPage(modifier)
        }

        Destination.KidRules -> {
            KidRulesPage(modifier)
        }

        Destination.KidStats -> {
            KidStatsPage(modifier)
        }

        Destination.KidsTimesUp -> {
            KidsTimesUpPage(modifier)
        }

        Destination.KidsChannelRefused -> {
            KidsChannelRefusedPage(modifier)
        }

        Destination.KidsLiveTv -> {
            // The kid's channels as a list of cards (LiveGuidePekeTV) instead of Wholphin's guide grid
            KidsLiveGuide(modifier = modifier.fillMaxSize())
        }

        // Only kids mode plays these directly, see above
        is Destination.KidsResume -> {
            DestinationContent(destination.target, preferences, onClearBackdrop, modifier)
        }

        is Destination.SeriesOverview -> {
            SeriesOverview(
                preferences = preferences,
                destination = destination,
                initialSeasonEpisode = destination.seasonEpisode,
                modifier = modifier,
            )
        }

        is Destination.MediaItem -> {
            when (destination.type) {
                BaseItemKind.SERIES -> {
                    SeriesDetails(
                        preferences,
                        destination,
                        modifier,
                    )
                }

                BaseItemKind.MOVIE -> {
                    MovieDetails(
                        preferences,
                        destination,
                        modifier,
                    )
                }

                BaseItemKind.VIDEO,
                BaseItemKind.MUSIC_VIDEO,
                -> {
                    // TODO Use VideoDetails
                    MovieDetails(
                        preferences,
                        destination,
                        modifier,
                    )
                }

                BaseItemKind.EPISODE -> {
                    EpisodeDetails(
                        preferences,
                        destination,
                        modifier,
                    )
                }

                BaseItemKind.BOX_SET -> {
                    LaunchedEffect(Unit) { onClearBackdrop.invoke() }
                    CollectionDetails(
                        preferences = preferences,
                        itemId = destination.itemId,
                        modifier = modifier,
                    )
                }

                BaseItemKind.PLAYLIST -> {
                    LaunchedEffect(Unit) { onClearBackdrop.invoke() }
                    PlaylistDetails(
                        preferences = preferences,
                        destination = destination,
                        modifier = modifier,
                    )
                }

                BaseItemKind.COLLECTION_FOLDER -> {
                    LaunchedEffect(Unit) { onClearBackdrop.invoke() }
                    CollectionFolder(
                        preferences = preferences,
                        destination = destination,
                        collectionType = destination.collectionType,
                        usePostersOverride = null,
                        recursiveOverride = null,
                        modifier = modifier,
                    )
                }

                BaseItemKind.FOLDER -> {
                    LaunchedEffect(Unit) { onClearBackdrop.invoke() }
                    CollectionFolder(
                        preferences = preferences,
                        destination = destination,
                        collectionType = destination.collectionType,
                        usePostersOverride = true,
                        recursiveOverride = null,
                        modifier = modifier,
                    )
                }

                BaseItemKind.USER_VIEW -> {
                    LaunchedEffect(Unit) { onClearBackdrop.invoke() }
                    CollectionFolder(
                        preferences = preferences,
                        destination = destination,
                        collectionType = destination.collectionType,
                        usePostersOverride = null,
                        recursiveOverride = true,
                        modifier = modifier,
                    )
                }

                BaseItemKind.PERSON -> {
                    LaunchedEffect(Unit) { onClearBackdrop.invoke() }
                    PersonPage(
                        preferences,
                        destination,
                        modifier,
                    )
                }

                else -> {
                    Timber.w("Unsupported item type: ${destination.type}")
                    Text("Unsupported item type: ${destination.type}", modifier)
                }
            }
        }

        is Destination.FilteredCollection -> {
            LaunchedEffect(Unit) { onClearBackdrop.invoke() }
            CollectionFolderGeneric(
                preferences = preferences,
                itemId = destination.itemId,
                filter = destination.filter,
                recursive = destination.recursive,
                usePosters = true,
                playEnabled = true, // TODO only genres use this currently, so might need to change in future
                filterOptions =
                    when (destination.parentType) {
                        BaseItemKind.GENRE -> DefaultForGenresFilterOptions
                        BaseItemKind.STUDIO -> DefaultForStudiosFilterOptions
                        else -> throw IllegalArgumentException("Unsupported parentType ${destination.parentType}")
                    },
                sortOptions = rememberSortOptions(destination.collectionType),
                modifier = modifier,
            )
        }

        is Destination.MoreHomeRow -> {
            LaunchedEffect(Unit) { onClearBackdrop.invoke() }
            HomeRowGrid(
                preferences = preferences,
                destination = destination,
                modifier = modifier,
            )
        }

        is Destination.ItemGrid<*> -> {
            LaunchedEffect(Unit) { onClearBackdrop.invoke() }
            ItemGrid(
                preferences,
                destination,
                modifier,
            )
        }

        Destination.Favorites -> {
            LaunchedEffect(Unit) { onClearBackdrop.invoke() }
            FavoritesPage(
                preferences = preferences,
                modifier = modifier,
            )
        }

        Destination.UpdateApp -> {
            InstallUpdatePage(preferences, modifier)
        }

        Destination.License -> {
            LicenseInfo(modifier)
        }

        is Destination.Search -> {
            LaunchedEffect(Unit) { onClearBackdrop.invoke() }
            SearchPage(
                initialQuery = destination.query,
                userPreferences = preferences,
                modifier = modifier,
            )
        }

        Destination.Debug -> {
            DebugPage(preferences, modifier)
        }
    }
}

@Composable
fun CollectionFolder(
    preferences: UserPreferences,
    destination: Destination.MediaItem,
    collectionType: CollectionType?,
    usePostersOverride: Boolean?,
    recursiveOverride: Boolean?,
    modifier: Modifier = Modifier,
) {
    when (collectionType) {
        CollectionType.TVSHOWS -> {
            CollectionFolderTv(
                preferences,
                destination,
                modifier,
            )
        }

        CollectionType.MOVIES -> {
            CollectionFolderMovie(
                preferences,
                destination,
                modifier,
            )
        }

        CollectionType.BOXSETS -> {
            CollectionFolderGeneric(
                preferences = preferences,
                itemId = destination.itemId,
                usePosters = true,
                recursive = false,
                playEnabled = false,
                modifier = modifier,
                sortOptions = MovieSortOptions,
            )
        }

        CollectionType.PLAYLISTS -> {
            CollectionFolderPlaylist(
                preferences,
                destination.itemId,
                true,
                modifier,
            )
        }

        CollectionType.LIVETV -> {
            TvGuideGrid(
                preferences = preferences,
                onRowPosition = {},
                modifier = modifier.fillMaxSize(),
            )
        }

        CollectionType.MUSIC, CollectionType.PHOTOS -> {
            Text(stringResource(R.string.kids_not_available), modifier)
        }

        CollectionType.HOMEVIDEOS,
        CollectionType.MUSICVIDEOS,
        CollectionType.BOOKS,
        -> {
            CollectionFolderGeneric(
                preferences,
                destination.itemId,
                usePosters = usePostersOverride ?: false,
                recursive = recursiveOverride ?: false,
                playEnabled = true,
                modifier = modifier,
            )
        }

        CollectionType.FOLDERS,
        CollectionType.TRAILERS,
        CollectionType.UNKNOWN,
        null,
        -> {
            CollectionFolderGeneric(
                preferences,
                destination.itemId,
                usePosters = usePostersOverride ?: false,
                recursive = recursiveOverride ?: false,
                playEnabled = false,
                modifier = modifier,
            )
        }
    }
}
