package dev.aldoborrero.peke.ui.playback

import android.content.Context
import android.media.MediaCodecList
import android.os.Build
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.Density
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Size
import com.github.damontecres.wholphin.mpv.MpvPlayer
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.aldoborrero.peke.R
import dev.aldoborrero.peke.data.ItemPlaybackDao
import dev.aldoborrero.peke.data.ItemPlaybackRepository
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.data.model.BaseItem
import dev.aldoborrero.peke.data.model.Chapter
import dev.aldoborrero.peke.data.model.Playlist
import dev.aldoborrero.peke.data.model.PlaylistItem
import dev.aldoborrero.peke.data.model.SeriesTrackChoiceType
import dev.aldoborrero.peke.data.model.TrackIndex
import dev.aldoborrero.peke.kids.KidsModeService
import dev.aldoborrero.peke.kids.playback.KidsAutoplayPolicy
import dev.aldoborrero.peke.kids.playback.KidsPlaybackRefusal
import dev.aldoborrero.peke.kids.profile
import dev.aldoborrero.peke.kids.timer.KidsAllowanceService
import dev.aldoborrero.peke.preferences.AppPreference
import dev.aldoborrero.peke.preferences.PlayerBackend
import dev.aldoborrero.peke.preferences.ShowNextUpWhen
import dev.aldoborrero.peke.preferences.SkipSegmentBehavior
import dev.aldoborrero.peke.preferences.UserPreferences
import dev.aldoborrero.peke.preferences.enabled
import dev.aldoborrero.peke.services.DatePlayedService
import dev.aldoborrero.peke.services.DeviceProfileService
import dev.aldoborrero.peke.services.ImageUrlService
import dev.aldoborrero.peke.services.NavigationManager
import dev.aldoborrero.peke.services.PlayerAudioFocus
import dev.aldoborrero.peke.services.PlayerFactory
import dev.aldoborrero.peke.services.PlaylistCreationResult
import dev.aldoborrero.peke.services.PlaylistCreator
import dev.aldoborrero.peke.services.RefreshRateService
import dev.aldoborrero.peke.services.ScreensaverService
import dev.aldoborrero.peke.services.StreamChoiceService
import dev.aldoborrero.peke.services.UserPreferencesService
import dev.aldoborrero.peke.services.hilt.forKid
import dev.aldoborrero.peke.ui.formatBitrate
import dev.aldoborrero.peke.ui.gt
import dev.aldoborrero.peke.ui.isNotNullOrBlank
import dev.aldoborrero.peke.ui.launchDefault
import dev.aldoborrero.peke.ui.launchIO
import dev.aldoborrero.peke.ui.nav.Destination
import dev.aldoborrero.peke.ui.onMain
import dev.aldoborrero.peke.ui.preferences.subtitle.SubtitleSettings.applyToMpv
import dev.aldoborrero.peke.ui.seekBack
import dev.aldoborrero.peke.ui.seekForward
import dev.aldoborrero.peke.ui.showToast
import dev.aldoborrero.peke.util.ExceptionHandler
import dev.aldoborrero.peke.util.LoadingState
import dev.aldoborrero.peke.util.PekeDispatchers
import dev.aldoborrero.peke.util.PlaybackItemState
import dev.aldoborrero.peke.util.TrackActivityPlaybackListener
import dev.aldoborrero.peke.util.checkForSupport
import dev.aldoborrero.peke.util.mpv.mpvDeviceProfile
import dev.aldoborrero.peke.util.profile.Codec
import dev.aldoborrero.peke.util.subtitleMimeTypes
import dev.aldoborrero.peke.util.supportItemKinds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.mediaSegmentsApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.trickplayApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.api.sockets.subscribe
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackErrorCode
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.PlaystateMessage
import org.jellyfin.sdk.model.api.PlaystateRequest
import org.jellyfin.sdk.model.api.TrickplayInfo
import org.jellyfin.sdk.model.api.VideoRange
import org.jellyfin.sdk.model.api.VideoRangeType
import org.jellyfin.sdk.model.extensions.inWholeTicks
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Items left after the playing one at which an in-order queue of episodes reads its next window */
private const val QUEUE_CONTINUE_AT = 3

/**
 * This [ViewModel] is responsible for playing media including moving through playlists (including next up episodes)
 */
@HiltViewModel(assistedFactory = PlaybackViewModel.Factory::class)
@OptIn(markerClass = [UnstableApi::class])
class PlaybackViewModel
    @AssistedInject
    constructor(
        @param:ApplicationContext internal val context: Context,
        internal val api: ApiClient,
        val navigationManager: NavigationManager,
        private val playlistCreator: PlaylistCreator,
        private val itemPlaybackDao: ItemPlaybackDao,
        internal val serverRepository: ServerRepository,
        internal val itemPlaybackRepository: ItemPlaybackRepository,
        private val playerFactory: PlayerFactory,
        private val datePlayedService: DatePlayedService,
        private val deviceInfo: DeviceInfo,
        private val deviceProfileService: DeviceProfileService,
        private val refreshRateService: RefreshRateService,
        val streamChoiceService: StreamChoiceService,
        private val userPreferencesService: UserPreferencesService,
        private val imageUrlService: ImageUrlService,
        private val screensaverService: ScreensaverService,
        private val kidsModeService: KidsModeService,
        private val kidsAllowanceService: KidsAllowanceService,
        @Assisted private val destination: Destination,
    ) : ViewModel(),
        Player.Listener,
        AnalyticsListener {
        @AssistedFactory
        interface Factory {
            fun create(destination: Destination): PlaybackViewModel
        }

        val currentPlayer = MutableStateFlow<PlayerInstance?>(null)

        internal lateinit var player: Player

        private var mediaSession: MediaSession? = null
        private var audioFocus: PlayerAudioFocus? = null

        // Mutex & Job for changing playlist index
        private val playlistMutex = Mutex()

        @Volatile
        private var playlistJob: Job? = null

        val controllerViewState =
            ControllerViewState(
                AppPreference.ControllerTimeout.defaultValue,
                true,
            )

        private val _state = MutableStateFlow(PlaybackState())
        val state: StateFlow<PlaybackState> = _state

        internal lateinit var preferences: UserPreferences
        internal lateinit var itemId: UUID
        internal lateinit var currentItem: PlaylistItem
        internal var forceTranscoding: Boolean = false
        private var activityListener: TrackActivityPlaybackListener? = null
        private var trackChangeListener: TracksChangedListener? = null

        // Changed on Main, where a negotiated item is finally installed. A slow POST (or a
        // listener from a previous item) must not replace a newer selection.
        @Volatile
        internal var streamRequest = StreamRequest()
            private set

        internal class StreamRequest

        internal fun beginRequest(): StreamRequest {
            trackChangeListener?.let { player.removeListener(it) }
            trackChangeListener = null
            return StreamRequest().also { streamRequest = it }
        }

        private val jobs = mutableListOf<Job>()
        private var subscribeJob: Job? = null

        private val isPlaylist = destination is Destination.PlaybackList

        val subtitleSearchState = MutableStateFlow(SubtitleSearchState())

        val currentUserDto = serverRepository.currentUserDtoFlow

        @VisibleForTesting
        val initJob: Job

        init {
            initJob =
                viewModelScope.launchIO {
                    addCloseable {
                        screensaverService.keepScreenOn(false)
                        disconnectPlayer()
                    }
                    try {
                        init()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        currentCoroutineContext().ensureActive()
                        // Failure to extend the queue after playback started isn't a playback error.
                        _state.update { if (it.loading == LoadingState.Loading) it.copy(loading = LoadingState.Error(ex)) else it }
                    }
                }
        }

        private fun disconnectPlayer() {
            if (this@PlaybackViewModel::player.isInitialized) {
                player.removeListener(this@PlaybackViewModel)
                (player as? ExoPlayer)?.removeAnalyticsListener(this@PlaybackViewModel)

                this@PlaybackViewModel.activityListener?.let {
                    it.release()
                    player.removeListener(it)
                }
                this@PlaybackViewModel.trackChangeListener?.let {
                    player.removeListener(it)
                }
                audioFocus?.close()
                audioFocus = null
                player.release()
                mediaSession?.release()
            }
            jobs.forEach { it.cancel() }
        }

        private suspend fun createPlayer(
            isHdr: Boolean,
            is4k: Boolean,
        ) {
            val softwareDecoding =
                !preferences.appPreferences.playbackPreferences.mpvOptions.enableHardwareDecoding
            val requestBackend =
                (destination as? Destination.Playback)?.backend
                    ?: preferences.appPreferences.playbackPreferences.playerBackend
            val playerBackend =
                when (requestBackend) {
                    PlayerBackend.UNRECOGNIZED,
                    PlayerBackend.EXO_PLAYER,
                    -> PlayerBackend.EXO_PLAYER

                    PlayerBackend.MPV -> PlayerBackend.MPV

                    PlayerBackend.PREFER_MPV -> if (isHdr || (is4k && softwareDecoding)) PlayerBackend.EXO_PLAYER else PlayerBackend.MPV
                }

            Timber.d("Selected backend: %s", playerBackend)
            if (currentPlayer.value?.backend != playerBackend) {
                Timber.i("Switching player backend to %s", playerBackend)
                withContext(PekeDispatchers.Main) {
                    disconnectPlayer()
                }

                val playerCreation =
                    playerFactory.createVideoPlayer(
                        playerBackend,
                        preferences.appPreferences,
                    )
                this.player = playerCreation.player
                audioFocus = playerCreation.audioFocus
                currentPlayer.update {
                    PlayerInstance(playerCreation.player, playerBackend, playerCreation.assHandler)
                }
                configurePlayer()
            }
        }

        private fun configurePlayer() {
            player.addListener(this)
            (player as? ExoPlayer)?.addAnalyticsListener(this)
            subscribeToWebSocket()
            jobs.add(listenForTranscodeReason())
            val sessionPlayer =
                MediaSessionPlayer(
                    player,
                    preferences.appPreferences.playbackPreferences,
                )
            mediaSession = playerFactory.createMediaSession(sessionPlayer)
        }

        /**
         * Initialize from the UI to start playback
         */
        private suspend fun init() {
            _state.update { it.copy(nextUp = null) }
            this.preferences = userPreferencesService.getCurrent()
            if (preferences.appPreferences.playbackPreferences.refreshRateSwitching) {
                addCloseable { refreshRateService.resetRefreshRate() }
            }
            controllerViewState.hideMilliseconds =
                preferences.appPreferences.playbackPreferences.controllerTimeoutMs
            this.forceTranscoding =
                (destination as? Destination.Playback)?.forceTranscoding ?: false
            val positionMs: Long
            val forceTranscoding: Boolean

            val itemId =
                when (val d = destination) {
                    is Destination.Playback -> {
                        positionMs = d.positionMs
                        forceTranscoding = d.forceTranscoding
                        d.itemId
                    }

                    is Destination.PlaybackList -> {
                        positionMs = 0
                        forceTranscoding = false
                        d.itemId
                    }

                    else -> {
                        throw IllegalArgumentException("Destination not supported: $destination")
                    }
                }
            this.itemId = itemId
            val queriedItem = api.userLibraryApi.getItem(itemId).content
            val playlistItem =
                if (queriedItem.type.playable) {
                    PlaylistItem.Media(BaseItem(queriedItem, false))
                } else {
                    val playlistResult =
                        if (destination is Destination.PlaybackList) {
                            playlistCreator.createFrom(
                                item = queriedItem,
                                startIndex = destination.startIndex ?: 0,
                                sortAndDirection = destination.sortAndDirection,
                                shuffled = destination.shuffle,
                                recursive = destination.recursive,
                                filter = destination.filter,
                            )
                        } else {
                            val shuffled =
                                if (destination is Destination.Playback) {
                                    destination.shuffle
                                } else {
                                    false
                                }
                            // Try to create a playlist
                            playlistCreator.createFrom(
                                item = queriedItem,
                                recursive = true,
                                shuffled = shuffled,
                            )
                        }
                    when (val r = playlistResult) {
                        is PlaylistCreationResult.Error -> {
                            _state.update { it.copy(loading = LoadingState.Error(r.message, r.ex)) }
                            return
                        }

                        is PlaylistCreationResult.Success -> {
                            if (r.playlist.items.isEmpty()) {
                                showToast(context, "Playlist is empty", Toast.LENGTH_SHORT)
                                navigationManager.goBack()
                                return
                            }
                            _state.update {
                                it.copy(playlist = r.playlist)
                            }
                            r.playlist.items.first()
                        }
                    }
                }

            viewModelScope.launch(ExceptionHandler()) { controllerViewState.observe() }
            // The trickplay sheets are fetched once the controls open, so a seek right after shows its previews
            viewModelScope.launch(ExceptionHandler()) {
                snapshotFlow { controllerViewState.controlsVisible }
                    .filter { it }
                    .collect { prefetchTrickplayFromPosition() }
            }

            val played =
                play(
                    playlistItem,
                    positionMs,
                    forceTranscoding,
                )
            if (!played) {
                playNextUp()
                return
            }

            if (!isPlaylist && state.value.currentPlayback != null) {
                val result = playlistCreator.createFrom(queriedItem)
                if (result is PlaylistCreationResult.Success && result.playlist.items.isNotEmpty()) {
                    _state.update {
                        it.copy(
                            playlist = result.playlist.copy(items = it.playlist.items + result.playlist.items),
                        )
                    }
                }
            }
        }

        internal fun updateCurrentPlayback(block: (CurrentPlayback?) -> CurrentPlayback?) {
            _state.update {
                it.copy(currentPlayback = block.invoke(it.currentPlayback))
            }
        }

        /**
         * A queued item comes without its details ([PlaylistItemFields]), so they are read when it's about to play
         *
         * Let read failures reach the playback error handler rather than skipping the whole queue while offline.
         */
        private suspend fun withDetails(playlistItem: PlaylistItem): PlaylistItem {
            val item = playlistItem.item
            if (playlistItem !is PlaylistItem.Media || item.data.mediaSources != null) return playlistItem
            if (item.type == BaseItemKind.TV_CHANNEL || item.type !in supportItemKinds) return playlistItem
            return PlaylistItem.Media(item.copy(data = api.userLibraryApi.getItem(item.id).content))
        }

        /**
         * Return false only to skip an unplayable entry when another entry is available.
         * A failed request ends on the error page, not another automatic attempt.
         */
        private suspend fun play(
            playlistItem: PlaylistItem,
            positionMs: Long,
            forceTranscoding: Boolean = this.forceTranscoding,
            backwards: Boolean = false,
        ): Boolean {
            val request =
                onMain {
                    _state.update { it.copy(currentPlayback = null) }
                    beginRequest()
                }
            return try {
                val played = playItem(playlistItem, positionMs, forceTranscoding, request)
                val queue = state.value
                val canSkip = if (backwards) queue.hasPrevious else queue.hasNext
                if (!played && !canSkip) {
                    playbackFailed(request, LoadingState.Error())
                    true
                } else {
                    played
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                playbackFailed(request, LoadingState.Error(ex))
                true
            }
        }

        private suspend fun playbackFailed(
            request: StreamRequest,
            error: LoadingState.Error,
        ) {
            currentCoroutineContext().ensureActive()
            onMain {
                if (streamRequest === request) {
                    beginRequest()
                    _state.update { it.copy(loading = error, currentPlayback = null) }
                    if (this@PlaybackViewModel::player.isInitialized) player.pause()
                }
            }
        }

        private suspend fun playItem(
            playlistItem: PlaylistItem,
            positionMs: Long,
            forceTranscoding: Boolean,
            request: StreamRequest,
        ): Boolean =
            withContext(PekeDispatchers.IO) {
                val playlistItem = withDetails(playlistItem)
                currentCoroutineContext().ensureActive()
                if (streamRequest !== request) return@withContext true
                val item =
                    when (playlistItem) {
                        is PlaylistItem.Intro -> playlistItem.item
                        is PlaylistItem.Media -> playlistItem.item
                    }

                Timber.i("Playing ${item.id}")

                // New item, so we can clear the media segment tracker & subtitle cues
                resetSegmentState()
                _state.update { it.copy(subtitleCues = emptyList()) }

                viewModelScope.launchIO {
                    // Starting playback, so want to invalidate the last played timestamp for this item
                    datePlayedService.invalidate(item)
                }
                continueQueueIfNearEnd()

                if (item.type !in supportItemKinds) {
                    showToast(
                        context,
                        "Unsupported type '${item.type}', skipping...",
                        Toast.LENGTH_SHORT,
                    )
                    return@withContext false
                }
                this@PlaybackViewModel.currentItem = playlistItem
                this@PlaybackViewModel.itemId = item.id

                val isLiveTv = item.type == BaseItemKind.TV_CHANNEL
                val base = item.data

                // Use the provided playback parameters or else check if the database has some
                val itemPlayback =
                    serverRepository.currentUser?.let { user ->
                        itemPlaybackDao.getItem(user, base.id)?.let {
                            Timber.v("Fetched itemPlayback from DB: %s", it)
                            if (it.sourceId != null) {
                                it
                            } else {
                                null
                            }
                        }
                    }
                val mediaSource =
                    if (!isLiveTv) {
                        streamChoiceService.chooseSource(base, itemPlayback)
                    } else {
                        null
                    }

                val audioStc =
                    streamChoiceService.getSeriesTrackChoices(
                        base,
                        SeriesTrackChoiceType.AUDIO,
                    )
                val subtitleStc =
                    streamChoiceService.getSeriesTrackChoices(
                        base,
                        SeriesTrackChoiceType.SUBTITLE,
                    )

                if (mediaSource == null && !isLiveTv) {
                    Timber.w("Item has no media sources")
                    return@withContext false
                }

                // It plays: one more of the run, and the end screen of the one before goes
                if (playlistItem is PlaylistItem.Media) countInRun(item.id)
                _state.update { it.copy(kidsEndScreen = false) }

                val videoStream =
                    mediaSource
                        ?.mediaStreams
                        ?.firstOrNull { it.type == MediaStreamType.VIDEO }
                        ?.let {
                            val isHdr =
                                it.videoRange == VideoRange.HDR ||
                                    (it.videoRangeType != VideoRangeType.SDR && it.videoRangeType != VideoRangeType.UNKNOWN)
                            // Often times 4k movies have a wider aspect ratio so the height is lower even though the width is still 3840
                            val is4k = (it.width ?: 0) > 2560 || (it.height ?: 0) > 1440
                            SimpleVideoStream(it.index, isHdr, is4k)
                        }

                // Create the correct player for the media
                createPlayer(videoStream?.hdr == true, videoStream?.is4k == true)

                val subtitleStreams = mediaSource?.let { getSubtitleStreams(mediaSource) }.orEmpty()
                val audioStreams = mediaSource?.let { getAudioStreams(mediaSource) }.orEmpty()
                val audioResult =
                    mediaSource?.let {
                        streamChoiceService
                            .chooseAudioStream(
                                source = mediaSource,
                                item = base,
                                itemPlayback = itemPlayback,
                                stc = audioStc,
                                prefs = preferences,
                            )
                    }
                val audioIndex = audioResult?.stream?.index

                val subtitleIndex =
                    mediaSource?.let {
                        streamChoiceService
                            .chooseSubtitleStream(
                                item = base,
                                source = mediaSource,
                                audioStream = audioResult?.stream,
                                itemPlayback = itemPlayback,
                                stc = subtitleStc,
                                prefs = preferences,
                            )?.stream
                            ?.index
                    }
                Timber.d(
                    "Selected mediaSource=%s, audioIndex=%s, subtitleIndex=%s",
                    mediaSource?.id,
                    audioIndex,
                    subtitleIndex,
                )

                val trickPlayInfo =
                    mediaSource?.id?.let { sourceId ->
                        item.data.trickplay
                            ?.get(sourceId)
                            ?.values
                            ?.firstOrNull()
                    }

                // The sheets are fetched when the controls first open, not for kids who never open them
                trickplayToPrefetch.set(
                    trickPlayInfo?.let { trickplayInfo ->
                        mediaSource.runTimeTicks?.ticks?.let { duration ->
                            TrickplayPrefetch(duration, trickplayInfo, mediaSource.id?.toUUIDOrNull())
                        }
                    },
                )

                val chapters = Chapter.fromDto(base)
                _state.update {
                    it.copy(
                        currentItemPlayback = itemPlayback,
                        currentPlayback = null,
                    )
                }
                updateCurrentMedia {
                    CurrentMediaInfo(
                        sourceId = mediaSource?.id,
                        videoStream = videoStream,
                        audioStreams = audioStreams,
                        subtitleStreams = subtitleStreams,
                        chapters = chapters,
                        trickPlayInfo = trickPlayInfo,
                    )
                }
                val installed =
                    changeStreams(
                        request = request,
                        startPlayback = true,
                        item = item,
                        audioIndex = audioIndex,
                        subtitleIndex = subtitleIndex,
                        positionMs = if (positionMs > 0) positionMs else C.TIME_UNSET,
                        sourceId = mediaSource?.id,
                        enableDirectPlay = !forceTranscoding,
                        enableDirectStream = !forceTranscoding,
                    )
                if (installed) listenForSegments(item.id)
                return@withContext true
            }

        private suspend fun applyStreams(
            request: StreamRequest,
            block: suspend () -> Boolean,
        ): Boolean {
            if (streamRequest !== request) return false
            return try {
                withContext(PekeDispatchers.IO) { block() }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                playbackFailed(request, LoadingState.Error(ex))
                false
            }
        }

        /** True only when this request installed the media or selected the tracks locally. */
        @OptIn(UnstableApi::class)
        internal suspend fun changeStreams(
            item: BaseItem,
            sourceId: String?,
            audioIndex: Int?,
            subtitleIndex: Int?,
            positionMs: Long = 0,
            enableDirectPlay: Boolean = !this.forceTranscoding,
            enableDirectStream: Boolean = !this.forceTranscoding,
            startPlayback: Boolean = false,
            request: StreamRequest,
        ): Boolean =
            applyStreams(request) {
                val itemId = item.id

                state.value.currentPlayback?.let { currentPlayback ->
                    if (currentPlayback.item.id == item.id &&
                        currentPlayback.mediaSourceInfo.id == sourceId &&
                        currentPlayback.playMethod == PlayMethod.DIRECT_PLAY &&
                        enableDirectPlay
                    ) {
                        val wasSuccessful =
                            changeStreamsDirectPlay(
                                currentPlayback = currentPlayback,
                                request = request,
                                audioIndex = audioIndex,
                                subtitleIndex = subtitleIndex,
                            )
                        if (wasSuccessful) return@applyStreams true
                        if (streamRequest !== request) return@applyStreams false
                    }
                }

                Timber.i(
                    "changeStreams (%s): audioIndex=%s, subtitleIndex=%s, enableDirectPlay=%s, enableDirectStream=%s, positionMs=%s",
                    itemId,
                    audioIndex,
                    subtitleIndex,
                    enableDirectPlay,
                    enableDirectStream,
                    positionMs,
                )

                val maxBitrate =
                    preferences.appPreferences.playbackPreferences.maxBitrate
                        .takeIf { it > 0 } ?: AppPreference.DEFAULT_BITRATE
                val playbackInfo =
                    try {
                        api.mediaInfoApi
                            .getPostedPlaybackInfo(
                                itemId,
                                PlaybackInfoDto(
                                    startTimeTicks = null,
                                    deviceProfile =
                                        if (currentPlayer.value!!.backend == PlayerBackend.EXO_PLAYER) {
                                            deviceProfileService.getOrCreateDeviceProfile(
                                                preferences.appPreferences,
                                                serverRepository.currentServer?.serverVersion,
                                            )
                                        } else {
                                            mpvDeviceProfile
                                        },
                                    maxAudioChannels = null,
                                    audioStreamIndex = audioIndex,
                                    subtitleStreamIndex = subtitleIndex,
                                    mediaSourceId = sourceId,
                                    alwaysBurnInSubtitleWhenTranscoding = false,
                                    maxStreamingBitrate = maxBitrate.toInt(),
                                    enableDirectPlay = enableDirectPlay,
                                    enableDirectStream = enableDirectStream,
                                    allowVideoStreamCopy = enableDirectStream,
                                    allowAudioStreamCopy = enableDirectStream,
                                    enableTranscoding = true,
                                    autoOpenLiveStream = true,
                                ),
                            )
                    } catch (ex: InvalidStatusException) {
                        // Outside allowed hours Jellyfin itself refuses a kid, without the plugin's reason
                        currentCoroutineContext().ensureActive()
                        if (streamRequest !== request) return@applyStreams false
                        if (ex.status == 403 && kidsRefused(null)) {
                            onMain { if (streamRequest === request) player.pause() }
                            return@applyStreams false
                        }
                        throw ex
                    }
                currentCoroutineContext().ensureActive()
                if (streamRequest !== request) return@applyStreams false
                val response = playbackInfo.content
                if (response.errorCode == PlaybackErrorCode.NOT_ALLOWED &&
                    kidsRefused(KidsPlaybackRefusal.header(playbackInfo.headers, KidsPlaybackRefusal.REASON_HEADER))
                ) {
                    // The kids screen for the reason replaces playback
                    Timber.i("Kids playback refused by the server")
                    onMain { if (streamRequest === request) player.pause() }
                    return@applyStreams false
                }
                if (response.errorCode != null) {
                    Timber.e("Error in PostedPlaybackInfo: %s", response.errorCode)
                    playbackFailed(request, LoadingState.Error(response.errorCode?.serialName))
                    return@applyStreams false
                }
                response.mediaSources.firstOrNull()?.let { source ->
                    val mediaUrl =
                        if (source.supportsDirectPlay) {
                            if (source.isRemote && source.path.isNotNullOrBlank()) {
                                Timber.i("Playback is remote for source: %s", source.id)
                                source.path
                            } else {
                                api.videosApi.getVideoStreamUrl(
                                    itemId = itemId,
                                    mediaSourceId = source.id,
                                    liveStreamId = source.liveStreamId,
                                    static = true,
                                    tag = source.eTag,
                                    playSessionId = response.playSessionId,
                                )
                            }
                        } else if (source.supportsDirectStream) {
                            source.transcodingUrl?.let(api::createUrl)
                        } else {
                            source.transcodingUrl?.let(api::createUrl)
                        }
                    if (mediaUrl.isNullOrBlank()) {
                        playbackFailed(request, LoadingState.Error())
                        return@applyStreams false
                    }
                    val transcodeType =
                        when {
//                        playerBackend == PlayerBackend.MPV -> PlayMethod.DIRECT_PLAY
                            source.supportsDirectPlay -> PlayMethod.DIRECT_PLAY

                            source.supportsDirectStream -> PlayMethod.DIRECT_STREAM

                            source.supportsTranscoding -> PlayMethod.TRANSCODE

                            else -> throw Exception("No supported playback method")
                        }
                    Timber.i("Playback decision for $itemId: $transcodeType")

                    val externalSubtitleCount = source.externalSubtitlesCount

                    val externalSubtitle =
                        source.findExternalSubtitle(subtitleIndex)?.let {
                            Timber.v("Using externally delivered subtitle tracks %s", subtitleIndex)
                            it.deliveryUrl?.let { deliveryUrl ->
                                var flags = 0
                                if (it.isForced) flags = flags.or(C.SELECTION_FLAG_FORCED)
                                if (it.isDefault) flags = flags.or(C.SELECTION_FLAG_DEFAULT)
                                MediaItem.SubtitleConfiguration
                                    .Builder(
                                        api.createUrl(deliveryUrl).toUri(),
                                    ).setId("e:${it.index}")
                                    .setMimeType(subtitleMimeTypes[it.codec])
                                    .setLanguage(it.language)
                                    .setLabel(it.title)
                                    .setSelectionFlags(flags)
                                    .build()
                            }
                        }

                    Timber.v(
                        "subtitleIndex=$subtitleIndex, externalSubtitleCount=$externalSubtitleCount, externalSubtitle=$externalSubtitle",
                    )

                    val mediaItem =
                        MediaItem
                            .Builder()
                            .setMediaId(itemId.toString())
                            .setMediaMetadata(
                                item.toMediaMetadata(
                                    imageUrlService.getItemImageUrl(
                                        item,
                                        ImageType.PRIMARY,
                                        useSeriesForPrimary = true,
                                    ),
                                ),
                            ).setUri(mediaUrl.toUri())
                            .setSubtitleConfigurations(listOfNotNull(externalSubtitle))
                            .apply {
                                when (source.container) {
                                    Codec.Container.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
                                    Codec.Container.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
                                }
                            }.build()

                    val playback =
                        CurrentPlayback(
                            item = item,
                            tracks = listOf(),
                            backend = currentPlayer.value!!.backend,
                            playMethod = transcodeType,
                            playSessionId = response.playSessionId,
                            liveStreamId = source.liveStreamId,
                            mediaSourceInfo = source,
                            audioIndex = audioIndex ?: TrackIndex.DISABLED,
                            subtitleIndex = subtitleIndex ?: TrackIndex.DISABLED,
                        )

                    preferences.appPreferences.playbackPreferences.let { prefs ->
                        source.mediaStreams
                            ?.firstOrNull { it.type == MediaStreamType.VIDEO }
                            ?.let { stream ->
                                refreshRateService.changeRefreshRate(
                                    stream = stream,
                                    switchRefreshRate = prefs.refreshRateSwitching,
                                    switchResolution = prefs.resolutionSwitching,
                                )
                            }
                    }
                    withContext(PekeDispatchers.Main) install@{
                        if (streamRequest !== request) return@install false
                        this@PlaybackViewModel.activityListener?.let {
                            it.release()
                            player.removeListener(it)
                        }

                        val playbackItemState = PlaybackItemState(playback)
                        val activityListener =
                            TrackActivityPlaybackListener(
                                api = api,
                                player = player,
                                getState = { playbackItemState },
                            )
                        player.addListener(activityListener)
                        this@PlaybackViewModel.activityListener = activityListener

                        player.setMediaItem(mediaItem, positionMs)
                        _state.update {
                            it.copy(
                                loading = LoadingState.Success,
                                currentPlayback = playback,
                            )
                        }
                        val onFailure: () -> Unit = failure@{
                            if (streamRequest !== request) return@failure
                            if (player is MpvPlayer && externalSubtitle != null) {
                                // MpvPlayer may change tracks more than once to add external subtitles
                                trackChangeListener?.let { player.addListener(it) }
                            } else if (enableDirectPlay) {
                                // Only the original request may renegotiate. A second missing
                                // external track must not replace the media again.
                                val retry = beginRequest()
                                viewModelScope.launchIO {
                                    changeStreams(
                                        request = retry,
                                        item = item,
                                        sourceId = sourceId,
                                        audioIndex = audioIndex,
                                        subtitleIndex = subtitleIndex,
                                        positionMs = positionMs,
                                        enableDirectPlay = false,
                                        enableDirectStream = true,
                                    )
                                }
                            } else {
                                Timber.w("Track selection failed after fallback; keeping playback")
                            }
                        }
                        val direct = transcodeType == PlayMethod.DIRECT_PLAY
                        if (externalSubtitle != null || (direct && (audioIndex != null || subtitleIndex != null))) {
                            val listener =
                                TracksChangedListener(
                                    player = player,
                                    audioIndex = audioIndex.takeIf { direct },
                                    subtitleIndex = subtitleIndex,
                                    source = source,
                                    onFailure = onFailure,
                                    waitForExternal = !enableDirectPlay && externalSubtitle != null && player !is MpvPlayer,
                                    isCurrent = { streamRequest === request },
                                )
                            trackChangeListener = listener
                            player.addListener(listener)
                        }

                        if (startPlayback) {
                            player.prepare()
                            player.play()
                        }
                        if (subtitleIndex != null) {
                            viewModelScope.launchIO { loadSubtitleDelay() }
                        }
                        true
                    }
                } ?: run {
                    playbackFailed(request, LoadingState.Error())
                    false
                }
            }

        /**
         * If direct playing, can try to switch tracks without playback restarting
         * An external subtitle must already be attached to this exact item.
         */
        @OptIn(UnstableApi::class)
        private suspend fun changeStreamsDirectPlay(
            currentPlayback: CurrentPlayback,
            request: StreamRequest,
            audioIndex: Int?,
            subtitleIndex: Int?,
        ): Boolean =
            withContext(PekeDispatchers.IO) {
                Timber.v("changeStreams direct play")

                // TODO Better way to handle unsupported types in general is needed
                // This is a workaround for switching to a non AC3 track when the user wants audio transcoded to AC3
                if (preferences.appPreferences.experimentalPreferences.enabled { preferAc3Surround } && audioIndex != null) {
                    currentPlayback.mediaSourceInfo.mediaStreams
                        .orEmpty()
                        .firstOrNull { it.index == audioIndex }
                        ?.let {
                            if (it.channels.gt(2) && it.codec != Codec.Audio.AC3) {
                                // User wants to transcode audio into AC3
                                return@withContext false
                            }
                        }
                }

                val source = currentPlayback.mediaSourceInfo
                val externalSubtitle = source.findExternalSubtitle(subtitleIndex)

                val delivery = externalSubtitle?.deliveryUrl?.let { api.createUrl(it).toUri() }
                val changed =
                    onMain {
                        if (streamRequest !== request) return@onMain false
                        if (externalSubtitle != null) {
                            val installed = player.currentMediaItem
                            if (forceTranscoding || installed?.mediaId != currentPlayback.item.id.toString()) return@onMain false
                            val attached = installed.localConfiguration?.subtitleConfigurations?.singleOrNull()
                            if (delivery == null || attached?.id != "e:$subtitleIndex" || attached.uri != delivery) return@onMain false
                        }
                        val result =
                            TrackSelectionUtils.createTrackSelections(
                                player.trackSelectionParameters,
                                player.currentTracks,
                                audioIndex,
                                subtitleIndex,
                                source,
                            )
                        if (!result.bothSelected) return@onMain false
                        player.trackSelectionParameters = result.trackSelectionParameters
                        val tracks = checkForSupport(player.currentTracks)
                        updateCurrentPlayback { it?.copy(tracks = tracks) }
                        true
                    }
                if (changed) loadSubtitleDelay()
                changed
            }

        fun changeAudioStream(index: Int) {
            changeTrack(index, MediaStreamType.AUDIO)
        }

        fun changeSubtitleStream(index: Int): Job = changeTrack(index, MediaStreamType.SUBTITLE)

        private val selectionMutex = Mutex()

        private fun changeTrack(
            index: Int,
            type: MediaStreamType,
        ): Job =
            viewModelScope.launch(PekeDispatchers.Main + ExceptionHandler()) {
                val playback = state.value.currentPlayback ?: return@launch
                val request = beginRequest()
                // Combine rapid audio and subtitle changes before either suspends for IO.
                val selection =
                    if (type == MediaStreamType.AUDIO) {
                        playback.copy(audioIndex = index)
                    } else {
                        playback.copy(subtitleIndex = index)
                    }
                updateCurrentPlayback { selection }
                val resolved =
                    selectionMutex.withLock {
                        if (state.value.currentPlayback?.itemId != selection.itemId) return@launch
                        withContext(PekeDispatchers.IO) {
                            saveTrackSelection(index, type, selection.item)
                            streamChoiceService.resolveSubtitleIndex(
                                source = selection.mediaSourceInfo,
                                audioStreamIndex = selection.audioIndex,
                                item = selection.item.data,
                                subtitleIndex = selection.subtitleIndex,
                                prefs = preferences,
                            )
                        }
                    }
                if (streamRequest !== request) return@launch
                changeStreams(
                    request = request,
                    item = selection.item,
                    sourceId = selection.mediaSourceInfo.id,
                    audioIndex = selection.audioIndex,
                    subtitleIndex = resolved,
                    positionMs = player.currentPosition,
                    enableDirectPlay = true,
                )
            }

        internal suspend fun saveTrackSelection(
            trackIndex: Int,
            type: MediaStreamType,
            item: BaseItem = currentItem.item,
        ) {
            val snapshot = state.value
            if (snapshot.currentPlayback?.itemId != item.id) return
            val itemPlayback =
                itemPlaybackRepository.saveTrackSelection(
                    item = item,
                    itemPlayback = snapshot.currentItemPlayback,
                    trackIndex = trackIndex,
                    type = type,
                )
            _state.update { if (it.currentPlayback?.itemId == item.id) it.copy(currentItemPlayback = itemPlayback) else it }
        }

        private data class TrickplayPrefetch(
            val duration: Duration,
            val trickplayInfo: TrickplayInfo,
            val mediaSourceId: UUID?,
        )

        private val trickplayToPrefetch = AtomicReference<TrickplayPrefetch?>(null)

        /**
         * The controls opened: fetch the item's sheets, the one at the playing position first, which a seek shows
         * first
         */
        private suspend fun prefetchTrickplayFromPosition() {
            val prefetch = trickplayToPrefetch.getAndSet(null) ?: return
            val info = prefetch.trickplayInfo
            val positionMs = onMain { player.currentPosition }
            val index = (positionMs / info.interval).toInt() / (info.tileWidth * info.tileHeight)
            viewModelScope.launchIO { prefetchTrickplay(prefetch, first = index) }
        }

        /**
         * @param shownIndex a sheet being shown, which the preview loads itself
         * @param first the sheet to fetch first
         */
        private fun prefetchTrickplay(
            prefetch: TrickplayPrefetch,
            shownIndex: Int? = null,
            first: Int? = null,
        ) {
            val trickplayInfo = prefetch.trickplayInfo
            val tilesPerImage = trickplayInfo.tileWidth * trickplayInfo.tileHeight
            val totalCount =
                (prefetch.duration.inWholeMilliseconds / trickplayInfo.interval).toInt() / tilesPerImage + 1
            val order = (0..<totalCount).sortedBy { if (it == first) -1 else it }
            order.filter { it != shownIndex }.forEach {
                val url = trickplayUrl(it, trickplayInfo, prefetch.mediaSourceId)
                context.imageLoader.enqueue(
                    ImageRequest
                        .Builder(context)
                        .data(url)
                        .size(Size.ORIGINAL)
                        // Only warm the disk cache: the sheets are full size and most are never shown
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .build(),
                )
            }
        }

        /**
         * The URL of a sheet a preview shows. The sheets are fetched when the controls open; a preview shown before
         * that starts the fetch of the others.
         */
        fun getTrickplayUrl(index: Int): String? {
            trickplayToPrefetch.getAndSet(null)?.let { viewModelScope.launchIO { prefetchTrickplay(it, shownIndex = index) } }
            return trickplayUrl(
                index,
                state.value.currentMediaInfo.trickPlayInfo,
                state.value.currentPlayback
                    ?.mediaSourceInfo
                    ?.id
                    ?.toUUIDOrNull(),
            )
        }

        private fun trickplayUrl(
            index: Int,
            trickPlayInfo: TrickplayInfo?,
            mediaSourceId: UUID?,
        ): String? =
            trickPlayInfo?.let {
                val itemId = currentItem.id
                return api.trickplayApi.getTrickplayTileImageUrl(
                    itemId,
                    trickPlayInfo.width,
                    index,
                    mediaSourceId,
                )
            }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                Timber.v("Playback state is STATE_ENDED")
                // The item ended while another one is starting (Next or Play now in its last second): what follows
                // is already decided, and next-up or the end screen would land over the new item
                if (playlistJob?.isActive == true) {
                    Timber.v("Another item is starting, ignoring STATE_ENDED")
                    return
                }
                viewModelScope.launchDefault {
                    when (val nextItem = state.value.nextItem()) {
                        is PlaylistItem.Intro -> {
                            Timber.v("Next item is intro, so playing immediately")
                            playNextUp()
                        }

                        is PlaylistItem.Media -> {
                            val prefs = preferences.appPreferences.playbackPreferences
                            when {
                                currentItem is PlaylistItem.Intro -> {
                                    Timber.v("Current item is intro, so playing next up immediately")
                                    playNextUp()
                                }

                                // Kids mode offers the next item, without a countdown when autoplay is off, until
                                // the run reaches the autoplay cap: then the end screen shows instead (spec 037)
                                kidsModeService.isActive -> {
                                    if (kidsRunAtCap()) {
                                        _state.update { it.copy(nextUp = null, kidsEndScreen = true) }
                                    } else {
                                        _state.update { it.copy(nextUp = nextItem.item) }
                                    }
                                }

                                prefs.showNextUpWhen == ShowNextUpWhen.NEXT_UP_NEVER -> {
                                    Timber.v("Never show next up, returning")
                                    navigationManager.goBack()
                                }

                                prefs.showNextUpWhen != ShowNextUpWhen.NEXT_UP_NEVER -> {
                                    Timber.v("Setting next up to ${nextItem.id}")
                                    _state.update { it.copy(nextUp = nextItem.item) }
                                }

                                else -> {
                                    controllerViewState.showControls()
                                }
                            }
                        }

                        null -> {
                            Timber.v("No next up")
                            if (kidsModeService.isActive) {
                                _state.update { it.copy(kidsEndScreen = true) }
                            } else {
                                navigationManager.goBack()
                            }
                        }
                    }
                }
            }
        }

        // Variables for tracking segment state
        @VisibleForTesting
        internal var segmentJob: Job? = null
        private val autoSkippedSegments = mutableSetOf<UUID>()
        private val outroShownSegments = mutableSetOf<UUID>()

        /**
         * Cancels listening for segments and clears current segment state
         */
        private fun resetSegmentState() {
            segmentJob?.cancel()
            autoSkippedSegments.clear()
            outroShownSegments.clear()
            _state.update { it.copy(currentSegment = null) }
        }

        /**
         * This sets up a coroutine to periodically check whether the current playback progress is within a media segment (intro, outro, etc)
         */
        private fun listenForSegments(itemId: UUID) {
            segmentJob?.cancel()
            segmentJob =
                viewModelScope.launchIO {
                    val prefs = preferences.appPreferences.playbackPreferences
                    val segments by api.mediaSegmentsApi.getItemSegments(itemId)
                    if (segments.items.isNotEmpty()) {
                        while (isActive) {
                            delay(500L)
                            val currentTicks =
                                onMain { player.currentPosition.milliseconds.inWholeTicks }
                            val currentSegment =
                                segments.items
                                    .firstOrNull {
                                        it.type != MediaSegmentType.UNKNOWN && currentTicks >= it.startTicks && currentTicks < it.endTicks
                                    }
                            if (currentSegment != null &&
                                currentSegment.itemId == this@PlaybackViewModel.itemId
                            ) {
                                if (currentSegment.id !=
                                    state.value.currentSegment
                                        ?.segment
                                        ?.id
                                ) {
                                    Timber.d(
                                        "Found media segment for %s: %s, %s",
                                        currentSegment.itemId,
                                        currentSegment.id,
                                        currentSegment.type,
                                    )
                                }
                                val state = state.value

                                if (currentSegment.type == MediaSegmentType.OUTRO &&
                                    prefs.showNextUpWhen == ShowNextUpWhen.DURING_CREDITS &&
                                    state.hasNext &&
                                    // At the kids autoplay cap no next episode is offered (spec 037)
                                    !kidsRunAtCap() &&
                                    outroShownSegments.add(currentSegment.id)
                                ) {
                                    val nextItem = state.nextItem()
                                    if (nextItem is PlaylistItem.Media) {
                                        Timber.v("Setting next up during outro to ${nextItem?.id}")
                                        _state.update { it.copy(nextUp = nextItem.item) }
                                    }
                                } else {
                                    val behavior =
                                        when (currentSegment.type) {
                                            MediaSegmentType.COMMERCIAL -> prefs.skipCommercials
                                            MediaSegmentType.PREVIEW -> prefs.skipPreviews
                                            MediaSegmentType.RECAP -> prefs.skipRecaps
                                            MediaSegmentType.OUTRO -> prefs.skipOutros
                                            MediaSegmentType.INTRO -> prefs.skipIntros
                                            MediaSegmentType.UNKNOWN -> SkipSegmentBehavior.IGNORE
                                        }
                                    withContext(PekeDispatchers.Main) {
                                        val newSegment =
                                            when (behavior) {
                                                SkipSegmentBehavior.AUTO_SKIP -> {
                                                    if (autoSkippedSegments.add(currentSegment.id)) {
                                                        onMain { player.seekTo(currentSegment.endTicks.ticks.inWholeMilliseconds + 1) }
                                                    }
                                                    MediaSegmentState(currentSegment, true)
                                                }

                                                SkipSegmentBehavior.ASK_TO_SKIP -> {
                                                    MediaSegmentState(
                                                        currentSegment,
                                                        autoSkippedSegments.contains(currentSegment.id),
                                                    )
                                                }

                                                else -> {
                                                    null
                                                }
                                            }
                                        _state.update { it.copy(currentSegment = newSegment) }
                                    }
                                }
                            } else if (currentSegment == null) {
                                _state.update { it.copy(currentSegment = null) }
                            }
                        }
                    }
                }
        }

        fun updateSegment(
            segmentId: UUID?,
            dismissed: Boolean,
        ) {
            viewModelScope.launchDefault {
                val segment = state.value.currentSegment?.segment
                if (segment != null && segment.id == segmentId) {
                    autoSkippedSegments.add(segment.id)
                    if (dismissed) {
                        _state.update { it.copy(currentSegment = it.currentSegment?.copy(interacted = true)) }
                    } else {
                        _state.update { it.copy(currentSegment = null) }
                        onMain { player.seekTo(segment.endTicks.ticks.inWholeMilliseconds + 1) }
                    }
                }
            }
        }

        private fun listenForTranscodeReason(): Job =
            viewModelScope.launchIO {
                state.map { it.currentPlayback }.collectLatest {
                    if (it != null && it.playMethod == PlayMethod.TRANSCODE && it.transcodeInfo == null) {
                        try {
                            var transcodeInfo = it.transcodeInfo
                            while (isActive && transcodeInfo == null) {
                                delay(2.seconds)
                                transcodeInfo =
                                    api.sessionApi
                                        // The id this kid's session runs under, not the install's (research R2)
                                        .getSessions(
                                            deviceId =
                                                serverRepository.currentUser?.let { deviceInfo.forKid(it.id).id } ?: api.deviceInfo.id,
                                        ).content
                                        .firstOrNull()
                                        ?.transcodingInfo
                                if (transcodeInfo == null) delay(3.seconds)
                            }
                            Timber.v("transcodeInfo=$transcodeInfo")
                            updateCurrentPlayback { current ->
                                current?.copy(transcodeInfo = transcodeInfo)
                            }
                        } catch (ex: Exception) {
                            if (ex !is CancellationException) {
                                Timber.w(ex, "Exception trying to get session info")
                                updateCurrentPlayback { current ->
                                    current?.copy(transcodeInfo = null)
                                }
                            }
                        }
                    }
                }
            }

        // Kids mode: what has played in this run of the player, for the autoplay cap (spec 037). A run is this view
        // model's life: it starts when a kid plays something from a page and ends when they leave the player.
        @Volatile
        private var episodesInRunCount = 0
        private var lastCountedItemId: UUID? = null

        /**
         * Episodes played in this run of the player, the one playing included and however each was reached (autoplay,
         * Play now, Next, Previous). Playing the same one again right away (watch again) isn't another episode.
         */
        val episodesInRun: Int get() = episodesInRunCount

        @Synchronized
        private fun countInRun(itemId: UUID) {
            if (itemId != lastCountedItemId) {
                lastCountedItemId = itemId
                episodesInRunCount++
            }
        }

        /**
         * Every key pressed in the player reports here. It must not touch the kids autoplay cap: before spec 037 it
         * restarted the count, so pausing or seeking in each episode made the cap never hold.
         */
        fun reportInteraction() = Unit

        /**
         * Autoplay follows only the kid's profile from the plugin (on/off and the cap); grown-ups don't watch in Peke
         */
        fun shouldAutoPlayNextUp(): Boolean =
            kidsModeService.state.value.profile
                ?.let { profile -> KidsAutoplayPolicy.allowNext(profile, episodesInRun) }
                ?: false

        /**
         * Whether a kid with autoplay on has watched as many episodes in this run as the cap allows: the end screen
         * shows in place of the next episode. With autoplay off there is no cap, and the next episode is offered.
         */
        private fun kidsRunAtCap(): Boolean =
            kidsModeService.state.value.profile
                ?.let { profile -> profile.autoplayEnabled && !KidsAutoplayPolicy.allowNext(profile, episodesInRun) }
                ?: false

        /**
         * Play the next item because the next up countdown finished, as opposed to the user choosing to. The countdown
         * decided to run when next-up appeared; the cap is asked again here, in case the count or the cap changed since.
         */
        fun autoPlayNextUp() {
            if (shouldAutoPlayNextUp()) playNextUp()
        }

        /**
         * Kids mode end screen: play the current item again. It is the same episode, so the run's count stays and it
         * ends on the same screen.
         */
        fun kidsWatchAgain() {
            _state.update { it.copy(kidsEndScreen = false) }
            viewModelScope.launch(PekeDispatchers.Main + ExceptionHandler()) {
                player.seekTo(0)
                player.play()
            }
        }

        fun playNextUp() {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    val state = state.value
                    if (state.hasNext) {
                        cancelUpNextEpisode()
                        val nextIndex = state.playlistIndex + 1
                        val item = state.playlist.items[nextIndex]
                        _state.update { it.copy(playlistIndex = nextIndex) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(item, 0)
                                if (!played) {
                                    playNextUp()
                                }
                            }
                    } else {
                        Timber.w("Attempting to play next, but there are no more items")
                        return@launchDefault
                    }
                }
            }
        }

        fun playPrevious() {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    val state = state.value
                    if (state.hasPrevious) {
                        cancelUpNextEpisode()
                        val previousIndex = state.playlistIndex - 1
                        val item = state.playlist.items[previousIndex]
                        _state.update { it.copy(playlistIndex = previousIndex) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(item, 0, backwards = true)
                                if (!played) {
                                    playPrevious()
                                }
                            }
                    } else {
                        Timber.w("Attempting to play previous, but there is none")
                        return@launchDefault
                    }
                }
            }
        }

        private var continueQueueJob: Job? = null

        /**
         * An in-order queue of episodes holds a window of them: the next window is read while an item at most
         * [QUEUE_CONTINUE_AT] from its end plays, well before autoplay or the next up card look for the next one
         */
        private fun continueQueueIfNearEnd() {
            val state = state.value
            if (state.playlist.continuation == null) return
            if (state.playlist.items.size - 1 - state.playlistIndex > QUEUE_CONTINUE_AT) return
            continueQueue(untilFull = false)
        }

        /**
         * The queue row shows: read the windows left, up to [Playlist.MAX_SIZE] items, so it lists the episodes to come
         * as it did before the queue held windows
         */
        fun onQueueShown() {
            if (state.value.playlist.continuation == null) return
            continueQueue(untilFull = true)
        }

        private fun continueQueue(untilFull: Boolean) {
            if (continueQueueJob?.isActive == true && !untilFull) return
            val previous = continueQueueJob
            continueQueueJob =
                viewModelScope.launchIO {
                    previous?.join()
                    do {
                        if (untilFull && state.value.playlist.items.size >= Playlist.MAX_SIZE) return@launchIO
                        val continuation = state.value.playlist.continuation ?: return@launchIO
                        val more =
                            try {
                                playlistCreator.continueEpisodes(continuation)
                            } catch (ex: Exception) {
                                if (ex is CancellationException) throw ex
                                // Tried again when the next item plays
                                Timber.w(ex, "Could not continue the queue")
                                return@launchIO
                            }
                        _state.update {
                            if (it.playlist.continuation != continuation) {
                                it
                            } else {
                                it.copy(playlist = more.copy(items = it.playlist.items + more.items))
                            }
                        }
                    } while (untilFull && state.value.playlist.items.size < Playlist.MAX_SIZE)
                }
        }

        suspend fun cancelUpNextEpisode() {
            _state.update { it.copy(nextUp = null) }
        }

        fun playItemInPlaylist(item: BaseItem) {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    val state = state.value
                    val index = state.playlist.items.indexOfFirst { it.id == item.id }
                    if (index in state.playlist.items.indices) {
                        cancelUpNextEpisode()
                        val toPlay = state.playlist.items[index]
                        _state.update { it.copy(playlistIndex = index) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(toPlay, 0)
                                if (!played) {
                                    playNextUp()
                                }
                            }
                    } else {
                        Timber.w("Item not found in playlist %s", item.id)
                        return@launchDefault
                    }
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            updateCurrentPlayback {
                it?.copy(
                    tracks = checkForSupport(tracks),
                )
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            _state.update { it.copy(subtitleCues = cueGroup.cues) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Timber.e(error, "Playback error")
            val failed = streamRequest
            viewModelScope.launch(PekeDispatchers.Main + ExceptionHandler()) {
                if (failed !== streamRequest) return@launch
                // The Kids plugin refused the stream: its kids screen replaces playback, so no error and no fallback
                val refusal = KidsPlaybackRefusal.of(error)
                if (refusal != null && kidsRefused(refusal.reason)) {
                    Timber.i("Kids playback stream refused by the server")
                    return@launch
                }
                state.value.currentPlayback?.let {
                    when (it.playMethod) {
                        PlayMethod.TRANSCODE -> {
                            _state.update {
                                it.copy(
                                    loading =
                                        LoadingState.Error(
                                            "Error during playback",
                                            error,
                                        ),
                                )
                            }
                        }

                        PlayMethod.DIRECT_STREAM, PlayMethod.DIRECT_PLAY -> {
                            Timber.w("Playback error during ${it.playMethod}, falling back to transcoding")
                            changeStreams(
                                request = beginRequest(),
                                startPlayback = true,
                                item = it.item,
                                sourceId = it.mediaSourceInfo.id,
                                audioIndex = it.audioIndex,
                                subtitleIndex = it.subtitleIndex,
                                positionMs = player.currentPosition,
                                enableDirectPlay = false,
                                enableDirectStream = false,
                            )
                        }
                    }
                }
            }
        }

        /**
         * In kids mode, tell the time limits that the server refused playback, with the Kids plugin's [reason] if it
         * gave one
         *
         * A live TV refusal is not about time: a channel the kid may not watch, or a recording, which kids mode hides.
         * Playback is left for a page that says so, or a short message, without a retry or a playback error.
         *
         * @return whether a kids screen or message shows for it instead of an error
         */
        private suspend fun kidsRefused(reason: String?): Boolean {
            if (!kidsModeService.isActive) return false
            when (KidsPlaybackRefusal.kindOf(reason)) {
                KidsPlaybackRefusal.Kind.TIME -> {
                    return kidsAllowanceService.refused(reason)
                }

                KidsPlaybackRefusal.Kind.LIVE_TV_CHANNEL -> {
                    // Not on the kid's list: a page that says so, with Grown-ups, in place of the player (spec 006 FR-016)
                    Timber.i("Kids live TV channel refused: %s", reason)
                    withContext(PekeDispatchers.Main) {
                        navigationManager.goBack()
                        navigationManager.navigateTo(Destination.KidsChannelRefused)
                    }
                }

                KidsPlaybackRefusal.Kind.LIVE_TV_RECORDING -> {
                    Timber.i("Kids live TV playback refused: %s", reason)
                    showToast(context, context.getString(R.string.kids_not_available), Toast.LENGTH_SHORT)
                    withContext(PekeDispatchers.Main) { navigationManager.goBack() }
                }
            }
            return true
        }

        fun release() {
            Timber.v("release")
            initJob.cancel()
            playlistJob?.cancel()
            beginRequest()
            disconnectPlayer()
            activityListener = null
        }

        fun subscribeToWebSocket() {
            subscribeJob?.cancel()
            try {
                subscribeJob =
                    viewModelScope.launch {
                        coroutineScope {
                            api.webSocket
                                .subscribe<PlaystateMessage>()
                                .onEach { message ->
                                    message.data?.let { request ->
                                        Timber.v("Received playstate request: %s", request)
                                        withContext(PekeDispatchers.Main) {
                                            handlePlaystateRequest(request)
                                        }
                                    }
                                }.catch { ex ->
                                    Timber.e(ex, "Error in websocket subscription")
                                }.launchIn(this)
                        }
                    }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.e(ex, "Error in playback websocket subscription")
                if (viewModelScope.isActive) {
                    subscribeToWebSocket()
                }
            }
        }

        private suspend fun handlePlaystateRequest(request: PlaystateRequest) =
            withContext(PekeDispatchers.Main) {
                when (request.command) {
                    PlaystateCommand.STOP -> {
                        release()
                        navigationManager.goBack()
                    }

                    PlaystateCommand.PAUSE -> {
                        player.pause()
                    }

                    PlaystateCommand.UNPAUSE -> {
                        player.play()
                    }

                    PlaystateCommand.NEXT_TRACK -> {
                        playNextUp()
                    }

                    PlaystateCommand.PREVIOUS_TRACK -> {
                        playPrevious()
                    }

                    PlaystateCommand.SEEK -> {
                        request.seekPositionTicks?.ticks?.let {
                            player.seekTo(it.inWholeMilliseconds)
                        }
                    }

                    PlaystateCommand.REWIND -> {
                        player.seekBack(
                            preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                        )
                    }

                    PlaystateCommand.FAST_FORWARD -> {
                        player.seekForward(
                            preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                        )
                    }

                    PlaystateCommand.PLAY_PAUSE -> {
                        Util.handlePlayPauseButtonAction(player)
                    }
                }
            }

        /**
         * Atomically update [currentMediaInfo]
         */
        internal suspend fun updateCurrentMedia(block: (CurrentMediaInfo) -> CurrentMediaInfo) =
            withContext(PekeDispatchers.Default) {
                _state.update {
                    it.copy(currentMediaInfo = block.invoke(it.currentMediaInfo))
                }
            }

        private fun updateDecoder(
            decoderName: String,
            type: MediaType,
        ) {
            viewModelScope.launchDefault {
                val codecInfo =
                    MediaCodecList(MediaCodecList.ALL_CODECS)
                        .codecInfos
                        .firstOrNull { !it.isEncoder && it.name == decoderName }
                val decoderString =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (codecInfo?.isHardwareAccelerated == true) {
                            "$decoderName (HW)"
                        } else {
                            decoderName
                        }
                    } else {
                        decoderName
                    }
                updateCurrentPlayback {
                    when (type) {
                        MediaType.VIDEO -> it?.copy(videoDecoder = decoderString)
                        MediaType.AUDIO -> it?.copy(audioDecoder = decoderString)
                        else -> throw IllegalArgumentException("Unsupported type: $type")
                    }
                }
            }
        }

        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Timber.v("onVideoDecoderInitialized: decoder=$decoderName")
            updateDecoder(decoderName, MediaType.VIDEO)
        }

        override fun onVideoDisabled(
            eventTime: AnalyticsListener.EventTime,
            decoderCounters: DecoderCounters,
        ) {
            Timber.d("onVideoDisabled")
            updateCurrentPlayback { it?.copy(videoDecoder = null) }
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            decoderReuseEvaluation?.let { decoder ->
                if (decoder.result != DecoderReuseEvaluation.REUSE_RESULT_NO) {
                    Timber.d("onVideoInputFormatChanged: decoder=${decoder.decoderName}")
                    updateDecoder(decoder.decoderName, MediaType.VIDEO)
                }
            }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Timber.d("decoder: onAudioDecoderInitialized: decoder=$decoderName")
            updateDecoder(decoderName, MediaType.AUDIO)
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            decoderReuseEvaluation?.let { decoder ->
                if (decoder.result != DecoderReuseEvaluation.REUSE_RESULT_NO) {
                    Timber.d("decoder: onAudioInputFormatChanged: decoder=${decoder.decoderName}")
                    updateDecoder(decoder.decoderName, MediaType.AUDIO)
                }
            }
        }

        override fun onAudioDisabled(
            eventTime: AnalyticsListener.EventTime,
            decoderCounters: DecoderCounters,
        ) {
            Timber.d("decoder: onAudioDisabled")
            updateCurrentPlayback { it?.copy(audioDecoder = null) }
        }

        private var subtitleDelaySaveJob: Job? = null

        fun updateSubtitleDelay(delta: Duration) {
            subtitleDelaySaveJob?.cancel()
            updateCurrentPlayback {
                it?.let {
                    val newDelay = it.subtitleDelay + delta
                    val result = it.copy(subtitleDelay = it.subtitleDelay + delta)
                    subtitleDelaySaveJob =
                        viewModelScope.launchIO {
                            // Debounce & save
                            state.value.currentItemPlayback?.let { item ->
                                delay(1500)
                                itemPlaybackRepository.saveTrackModifications(
                                    item.itemId,
                                    item.subtitleIndex,
                                    newDelay,
                                )
                            }
                        }
                    result
                }
            }
        }

        suspend fun loadSubtitleDelay() {
            state.value.currentPlayback?.let {
                if (it.subtitleIndexEnabled) {
                    val result =
                        itemPlaybackRepository.getTrackModifications(it.item.id, it.subtitleIndex)
                    if (result != null) {
                        Timber.v(
                            "Loading subtitle delay %s for track=%s, itemId=%s",
                            result.delayMs,
                            it.subtitleIndex,
                            it.item.id,
                        )
                        updateCurrentPlayback { it?.copy(subtitleDelay = result.delayMs.milliseconds) }
                    }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            screensaverService.keepScreenOn(isPlaying)
            // The kids end screen never stays over playing video: playback can resume without the page, from the
            // remote's media keys or a seek from another device. When it ends again the end screen comes back.
            if (isPlaying) _state.update { if (it.kidsEndScreen) it.copy(kidsEndScreen = false) else it }
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            val player = this@PlaybackViewModel.player
            if (availableCommands.contains(Player.COMMAND_PREPARE) && player is MpvPlayer) {
                // MpvPlayer is initialized, so configure subtitles
                Timber.i("Applying subtitle config to MPV")
                viewModelScope.launchDefault {
                    val configuration = context.resources.configuration
                    val density = Density(context.resources.displayMetrics.density)
                    preferences.appPreferences.interfacePreferences.subtitlesPreferences.applyToMpv(
                        configuration,
                        density,
                    )
                }
            }
        }

        fun updateDensity(density: Density) {
            Timber.d("Density changed")
            viewModelScope.launchDefault {
                val availableCommands = onMain { player.availableCommands }
                if (availableCommands.contains(Player.COMMAND_PREPARE) && player is MpvPlayer) {
                    Timber.i("Applying density change for subtitle config to MPV")
                    val configuration = context.resources.configuration
                    preferences.appPreferences.interfacePreferences.subtitlesPreferences.applyToMpv(
                        configuration,
                        density,
                    )
                }
            }
        }

        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            totalLoadTimeMs: Int,
            totalBytesLoaded: Long,
            bitrateEstimate: Long,
        ) {
            Timber.v(
                "onBandwidthEstimate: totalLoadTimeMs=%s, totalBytesLoaded=%s, bitrateEstimate=%s",
                totalLoadTimeMs,
                totalBytesLoaded,
                bitrateEstimate,
            )
            if (totalLoadTimeMs > 0 && totalBytesLoaded > 0) {
                _state.update {
                    it.copy(
                        analyticsState =
                            it.analyticsState.copy(
                                bitrate = formatBitrate((totalBytesLoaded.toDouble() / (totalLoadTimeMs / 1000.0) * 8).roundToInt()),
                                bitrateEstimate = formatBitrate(bitrateEstimate.toInt()),
                            ),
                    )
                }
            }
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long,
        ) {
            _state.update {
                it.copy(
                    analyticsState =
                        it.analyticsState.copy(
                            droppedFrames = it.analyticsState.droppedFrames + droppedFrames,
                        ),
                )
            }
        }
    }
