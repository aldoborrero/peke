package dev.aldoborrero.peke.ui.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import dev.aldoborrero.peke.data.ItemPlaybackDao
import dev.aldoborrero.peke.data.ItemPlaybackRepository
import dev.aldoborrero.peke.data.ServerRepository
import dev.aldoborrero.peke.data.model.BaseItem
import dev.aldoborrero.peke.data.model.EpisodesContinuation
import dev.aldoborrero.peke.data.model.JellyfinServer
import dev.aldoborrero.peke.data.model.JellyfinUser
import dev.aldoborrero.peke.data.model.Playlist
import dev.aldoborrero.peke.data.model.SeriesTrackChoiceType
import dev.aldoborrero.peke.data.model.ServerUserConfig
import dev.aldoborrero.peke.kids.KidsModeState
import dev.aldoborrero.peke.kids.data.KidProfile
import dev.aldoborrero.peke.kids.playback.InARow
import dev.aldoborrero.peke.kids.playback.inARow
import dev.aldoborrero.peke.kids.timer.KidsAllowanceService
import dev.aldoborrero.peke.kids.ui.rules.RuleChange
import dev.aldoborrero.peke.preferences.AppPreferences
import dev.aldoborrero.peke.preferences.PlaybackPreferences
import dev.aldoborrero.peke.preferences.ShowNextUpWhen
import dev.aldoborrero.peke.preferences.SkipSegmentBehavior
import dev.aldoborrero.peke.preferences.UserPreferences
import dev.aldoborrero.peke.preferences.updatePlaybackPreferences
import dev.aldoborrero.peke.services.DatePlayedService
import dev.aldoborrero.peke.services.DeviceProfileService
import dev.aldoborrero.peke.services.ImageUrlService
import dev.aldoborrero.peke.services.NavigationManager
import dev.aldoborrero.peke.services.PlayerCreation
import dev.aldoborrero.peke.services.PlayerFactory
import dev.aldoborrero.peke.services.PlaylistCreationResult
import dev.aldoborrero.peke.services.PlaylistCreator
import dev.aldoborrero.peke.services.RefreshRateService
import dev.aldoborrero.peke.services.ScreensaverService
import dev.aldoborrero.peke.services.StreamChoiceReason
import dev.aldoborrero.peke.services.StreamChoiceResult
import dev.aldoborrero.peke.services.StreamChoiceService
import dev.aldoborrero.peke.services.UserPreferencesService
import dev.aldoborrero.peke.test.TestTracks
import dev.aldoborrero.peke.test.movie
import dev.aldoborrero.peke.test.playlist
import dev.aldoborrero.peke.ui.nav.Destination
import dev.aldoborrero.peke.ui.successResponse
import dev.aldoborrero.peke.util.LoadingState
import dev.aldoborrero.peke.util.PekeDispatchers
import dev.aldoborrero.peke.util.configure
import dev.aldoborrero.peke.util.reset
import io.mockk.Called
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.mediaSegmentsApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.api.operations.MediaInfoApi
import org.jellyfin.sdk.api.operations.MediaSegmentsApi
import org.jellyfin.sdk.api.operations.PlayStateApi
import org.jellyfin.sdk.api.operations.UserLibraryApi
import org.jellyfin.sdk.api.operations.VideosApi
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.api.MediaSegmentDtoQueryResult
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlaybackErrorCode
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.jellyfin.sdk.model.extensions.inWholeTicks
import org.jellyfin.sdk.model.extensions.ticks
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class PlaybackViewModelTests {
    private val testDispatcher = StandardTestDispatcher()

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockApi = mockk<ApiClient>(relaxed = true)
    private val mockNavigationManager = mockk<NavigationManager>(relaxed = true)
    private val mockPlaylistCreator = mockk<PlaylistCreator>(relaxed = true)
    private val mockItemPlaybackDao = mockk<ItemPlaybackDao>(relaxed = true)
    private val mockServerRepository = mockk<ServerRepository>(relaxed = true)
    private val mockItemPlaybackRepository = mockk<ItemPlaybackRepository>(relaxed = true)
    private val mockPlayerFactory = mockk<PlayerFactory>()
    private val mockDatePlayedService = mockk<DatePlayedService>(relaxed = true)
    private val mockDeviceInfo = mockk<DeviceInfo>(relaxed = true)
    private val mockDeviceProfileService = mockk<DeviceProfileService>(relaxed = true)
    private val mockRefreshRateService = mockk<RefreshRateService>(relaxed = true)
    private val mockStreamChoiceService = mockk<StreamChoiceService>(relaxed = true)
    private val mockUserPreferencesService = mockk<UserPreferencesService>(relaxed = true)
    private val mockImageUrlService = mockk<ImageUrlService>(relaxed = true)
    private val mockScreensaverService = mockk<ScreensaverService>(relaxed = true)

    private val mockUserLibraryApi = mockk<UserLibraryApi>()
    private val mockMediaInfoApi = mockk<MediaInfoApi>()
    private val mockVideosApi = mockk<VideosApi>()
    private val mockMediaSegmentsApi = mockk<MediaSegmentsApi>()
    private val mockPlayer = mockk<Player>(relaxed = true)

    // Who is watching: a grown-up unless a test makes it a kid
    private val allowance = mockk<KidsAllowanceService>(relaxed = true)
    private val kidsState = MutableStateFlow<KidsModeState>(KidsModeState.Inactive)

    fun create(destination: Destination): PlaybackViewModel =
        PlaybackViewModel(
            context = mockContext,
            api = mockApi,
            navigationManager = mockNavigationManager,
            playlistCreator = mockPlaylistCreator,
            itemPlaybackDao = mockItemPlaybackDao,
            serverRepository = mockServerRepository,
            itemPlaybackRepository = mockItemPlaybackRepository,
            playerFactory = mockPlayerFactory,
            datePlayedService = mockDatePlayedService,
            deviceInfo = mockDeviceInfo,
            deviceProfileService = mockDeviceProfileService,
            refreshRateService = mockRefreshRateService,
            streamChoiceService = mockStreamChoiceService,
            userPreferencesService = mockUserPreferencesService,
            imageUrlService = mockImageUrlService,
            screensaverService = mockScreensaverService,
            kidsModeService =
                mockk {
                    every { state } returns kidsState
                    every { isActive } answers { kidsState.value is KidsModeState.Active }
                },
            kidsAllowanceService = allowance,
            destination = destination,
        )

    private fun setupPreferences(block: PlaybackPreferences.Builder.() -> Unit) {
        val appPrefs = AppPreferences.getDefaultInstance().updatePlaybackPreferences(block)
        val prefs = UserPreferences(appPrefs, null)
        coEvery { mockUserPreferencesService.getCurrent() } returns prefs
    }

    private val serverId = UUID.randomUUID()
    private val userId = UUID.randomUUID()
    private val server =
        JellyfinServer(serverId, "test server", "http://localhost:8096", "10.11.11")
    private val user =
        JellyfinUser(
            rowId = 1,
            id = userId,
            serverId = serverId,
            name = "test-user",
            accessToken = "token",
            pin = "1234",
        )
    private val userDto =
        ServerUserConfig(
            id = userId,
            name = "test-user",
        )

    private val mediaSource =
        TestTracks
            .Builder()
            .addVideo()
            .addAudio()
            .addSubtitle()
            .buildMediaSourceInfo()

    private val playSessionId = "playsessionid12345"
    private val videoStreamUrl = "http://localhost:8096/video/stream"

    @OptIn(ExperimentalCoroutinesApi::class)
    @Before
    fun setUp() {
        PekeDispatchers.configure(testDispatcher)

        every { mockApi.userLibraryApi } returns mockUserLibraryApi
        every { mockApi.mediaInfoApi } returns mockMediaInfoApi
        every { mockApi.videosApi } returns mockVideosApi
        every { mockApi.mediaSegmentsApi } returns mockMediaSegmentsApi
        // A queued item's details, read when it's about to play
        coEvery { mockUserLibraryApi.getItem(any(), any()) } answers { successResponse(movie(id = firstArg())) }

        coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } returns
            successResponse(
                PlaybackInfoResponse(
                    mediaSources = listOf(mediaSource),
                    playSessionId = playSessionId,
                ),
            )

        every {
            mockVideosApi.getVideoStreamUrl(
                itemId = any(),
                mediaSourceId = mediaSource.id,
                static = true,
                tag = mediaSource.eTag,
                playSessionId = playSessionId,
            )
        } returns videoStreamUrl

        coEvery { mockServerRepository.currentUser } returns user
        coEvery { mockServerRepository.currentUserDto } returns userDto

        coEvery { mockItemPlaybackDao.getItem(user, any()) } returns null
        coEvery { mockStreamChoiceService.chooseSource(any(), any()) } returns mediaSource
        coEvery {
            mockStreamChoiceService.getSeriesTrackChoices(
                any<BaseItemDto>(),
                any<SeriesTrackChoiceType>(),
            )
        } returns emptyList()
        coEvery { mockPlayerFactory.createVideoPlayer(any(), any()) } returns
            PlayerCreation(mockPlayer)
        every { mockPlayerFactory.createMediaSession(any()) } returns mockk(relaxed = true)

        coEvery {
            mockStreamChoiceService.chooseAudioStream(
                source = mediaSource,
                any(),
                any(),
                any(),
                any(),
            )
        } returns
            StreamChoiceResult(
                mediaSource.mediaStreams!!.first { it.type == MediaStreamType.AUDIO },
                StreamChoiceReason.Unknown,
            )

        coEvery {
            mockStreamChoiceService.chooseSubtitleStream(
                item = any(),
                source = mediaSource,
                audioStream = any(),
                itemPlayback = any(),
                stc = any(),
                prefs = any(),
            )
        } returns
            StreamChoiceResult(
                mediaSource.mediaStreams!!.first { it.type == MediaStreamType.SUBTITLE },
                StreamChoiceReason.Unknown,
            )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @After
    fun tearDown() {
        PekeDispatchers.reset()
    }

    // Test data
    val playlist = playlist()
    val movie = movie(name = "Test Movie 1")
    val movie2 = movie(name = "Test Movie 2")
    val movie3 = movie(name = "Test Movie 3")
    val playlistItems =
        Playlist.fromMedia(listOf(BaseItem(movie), BaseItem(movie2), BaseItem(movie3)))
    val introSegmentMovie2 =
        MediaSegmentDto(
            id = UUID.randomUUID(),
            itemId = movie2.id,
            type = MediaSegmentType.INTRO,
            startTicks = 5.seconds.inWholeTicks,
            endTicks = 10.seconds.inWholeTicks,
        )
    val segments =
        MediaSegmentDtoQueryResult(
            items = listOf(introSegmentMovie2),
            totalRecordCount = 1,
            startIndex = 0,
        )
    // END test data

    /**
     * Create the [PlaybackViewModel] and wait for its init job to complete
     *
     * Throws an exception if the job throws one
     */
    @OptIn(InternalCoroutinesApi::class)
    private suspend fun TestScope.createViewModel(destination: Destination): PlaybackViewModel {
        val viewModel = create(destination)
        testScheduler.advanceUntilIdle()
        viewModel.initJob.join()
        viewModel.initJob
            .getCancellationException()
            .cause
            ?.let { throw it }
        return viewModel
    }

    private fun verifyStarts(count: Int) {
        verify(exactly = count) { mockPlayer.setMediaItem(any(), any<Long>()) }
        verify(exactly = count) { mockPlayer.prepare() }
        verify(exactly = count) { mockPlayer.play() }
    }

    @Test
    fun `detail timeout ends loading and reopening can play`() =
        runTest(testDispatcher) {
            coEvery { mockUserLibraryApi.getItem(movie.id) } throws SocketTimeoutException()
            val destination = Destination.Playback(movie.id, 0L)
            Assert.assertTrue(createViewModel(destination).state.value.loading is LoadingState.Error)
            verifyStarts(0)
            coEvery { mockUserLibraryApi.getItem(movie.id) } returns successResponse(movie)
            Assert.assertEquals(LoadingState.Success, createViewModel(destination).state.value.loading)
            verifyStarts(1)
        }

    @Test
    fun `source missing with no next item ends loading`() =
        runTest(testDispatcher) {
            coEvery { mockStreamChoiceService.chooseSource(any(), any()) } returns null
            val vm = createViewModel(Destination.Playback(movie.id, 0L))
            Assert.assertTrue(vm.state.value.loading is LoadingState.Error)
            verifyStarts(0)
        }

    @Test
    fun `missing sources skip only while another item remains`() =
        runTest(testDispatcher) {
            coEvery { mockStreamChoiceService.chooseSource(any(), any()) } returns null
            val vm = playQueue(3)
            Assert.assertEquals(2, vm.state.value.playlistIndex)
            Assert.assertTrue(vm.state.value.loading is LoadingState.Error)
            verifyStarts(0)
        }

    @Test
    fun `failed negotiations never start playback`() =
        runTest(testDispatcher) {
            val destination = Destination.Playback(movie.id, 0L)
            for (response in listOf(
                PlaybackInfoResponse(mediaSources = emptyList()),
                PlaybackInfoResponse(mediaSources = listOf(mediaSource), errorCode = PlaybackErrorCode.NOT_ALLOWED),
                PlaybackInfoResponse(mediaSources = listOf(mediaSource.copy(supportsDirectPlay = false, transcodingUrl = null))),
            )) {
                coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } returns successResponse(response)
                Assert.assertTrue(createViewModel(destination).state.value.loading is LoadingState.Error)
            }
            for (failure in listOf(
                SocketTimeoutException(),
                mockk<InvalidStatusException>(relaxed = true) { every { status } returns 403 },
                mockk<InvalidStatusException>(relaxed = true) { every { status } returns 503 },
            )) {
                coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } throws failure
                Assert.assertTrue(createViewModel(destination).state.value.loading is LoadingState.Error)
            }
            verifyStarts(0)
        }

    @Test
    fun `cancelled negotiation stays cancelled without an error`() =
        runTest(testDispatcher) {
            coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } throws CancellationException()
            val vm = create(Destination.Playback(movie.id, 0L))
            vm.initJob.join()
            Assert.assertTrue(vm.initJob.isCancelled)
            Assert.assertFalse(vm.state.value.loading is LoadingState.Error)
            verifyStarts(0)
        }

    @Test
    fun `rejected decoder fallback never restarts the previous media`() =
        runTest(testDispatcher) {
            val vm = createViewModel(Destination.Playback(movie.id, 0L))
            coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } returns
                successResponse(PlaybackInfoResponse(mediaSources = emptyList(), errorCode = PlaybackErrorCode.NOT_ALLOWED))
            vm.onPlayerError(PlaybackException("decoder", null, PlaybackException.ERROR_CODE_DECODING_FAILED))
            testScheduler.advanceUntilIdle()
            Assert.assertTrue(vm.state.value.loading is LoadingState.Error)
            verifyStarts(1)
        }

    @Test
    fun `kids refusal of next item never restarts the previous one`() =
        runTest(testDispatcher) {
            asKid()
            val vm = playQueue(2)
            coEvery { allowance.refused(null) } returns true
            coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } throws
                mockk<InvalidStatusException>(relaxed = true) { every { status } returns 403 }
            vm.playNextUp()
            testScheduler.advanceUntilIdle()
            coVerify(exactly = 1) { allowance.refused(null) }
            verify(exactly = 1) { mockPlayer.pause() }
            verifyStarts(1)
        }

    @Test
    fun `an older fallback cannot replace a later episode`() =
        runTest(testDispatcher) {
            val vm = playQueue(2)
            val first =
                vm.state.value.currentPlayback!!
                    .itemId
            coEvery { mockMediaInfoApi.getPostedPlaybackInfo(first, any()) } coAnswers {
                delay(1_000)
                successResponse(PlaybackInfoResponse(mediaSources = listOf(mediaSource), playSessionId = playSessionId))
            }
            vm.onPlayerError(PlaybackException("decoder", null, PlaybackException.ERROR_CODE_DECODING_FAILED))
            testScheduler.runCurrent()
            vm.playNextUp()
            testScheduler.advanceUntilIdle()
            coVerify(exactly = 2) { mockMediaInfoApi.getPostedPlaybackInfo(first, any()) }
            Assert.assertNotEquals(
                first,
                vm.state.value.currentPlayback!!
                    .itemId,
            )
            verifyStarts(2)
        }

    @Test
    fun `rapid audio and subtitle changes use the latest pair`() =
        runTest(testDispatcher) {
            val vm = createViewModel(Destination.Playback(movie.id, 0L))
            every { mockPlayer.currentTracks } returns
                TestTracks
                    .Builder()
                    .addVideo()
                    .buildForExoPlayer()
                    .toTracks()
            every { mockPlayer.trackSelectionParameters } returns TrackSelectionParameters.Builder().build()
            coEvery { mockStreamChoiceService.resolveSubtitleIndex(any(), any(), any(), any(), any()) } answers { arg(3) }
            vm.changeAudioStream(3)
            vm.changeSubtitleStream(4)
            testScheduler.advanceUntilIdle()
            coVerify(exactly = 1) {
                mockMediaInfoApi.getPostedPlaybackInfo(movie.id, match { it.audioStreamIndex == 3 && it.subtitleStreamIndex == 4 })
            }
            coVerify(exactly = 2) { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) }
            verify(exactly = 1) { mockPlayer.prepare() }
        }

    @Test
    fun `audio change reuses the attached external subtitle but not a different delivery`() =
        runTest(testDispatcher) {
            val builder =
                TestTracks
                    .Builder()
                    .addVideo()
                    .addAudio()
                    .addExternalSubtitle()
                    .addAudio()
            val source =
                builder.buildMediaSourceInfo().let { source ->
                    source.copy(
                        mediaStreams =
                            source.mediaStreams!!.map {
                                if (it.isExternal) it.copy(deliveryUrl = "/text") else it
                            },
                    )
                }
            coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } returns
                successResponse(PlaybackInfoResponse(mediaSources = listOf(source), playSessionId = playSessionId))
            coEvery { mockStreamChoiceService.resolveSubtitleIndex(any(), any(), any(), any(), any()) } returns 2
            every { mockApi.createUrl("/text") } returns "http://localhost/text"
            every { mockPlayer.currentTracks } returns builder.buildForExoPlayer().toTracks()
            every { mockPlayer.trackSelectionParameters } returns TrackSelectionParameters.Builder().build()
            val attached = slot<MediaItem>()
            every { mockPlayer.setMediaItem(capture(attached), any<Long>()) } returns Unit
            every { mockPlayer.currentMediaItem } answers { attached.captured }
            val vm = createViewModel(Destination.Playback(movie.id, 0L))
            vm.changeAudioStream(3)
            testScheduler.advanceUntilIdle()
            verify(exactly = 1) { mockPlayer.trackSelectionParameters = any() }
            coVerify(exactly = 1) { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) }
            verifyStarts(1)

            every { mockApi.createUrl("/text") } returns "http://localhost/different"
            vm.changeAudioStream(1)
            testScheduler.advanceUntilIdle()
            coVerify(exactly = 2) { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) }
            verify(exactly = 2) { mockPlayer.setMediaItem(any(), any<Long>()) }
        }

    @Test
    fun `late external text is selected after only one retry`() = checkExternalRetry(supported = true)

    @Test
    fun `unsupported external text after fallback cannot restart playback`() = checkExternalRetry(supported = false)

    private fun checkExternalRetry(supported: Boolean) =
        runTest(testDispatcher) {
            val source =
                mediaSource.copy(
                    mediaStreams =
                        mediaSource.mediaStreams!!.map {
                            if (it.type == MediaStreamType.SUBTITLE) it.copy(isExternal = true, deliveryUrl = "/text") else it
                        },
                )
            coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } returns
                successResponse(PlaybackInfoResponse(mediaSources = listOf(source), playSessionId = playSessionId))
            every { mockApi.createUrl("/text") } returns "http://localhost/text"
            val listener = slot<TracksChangedListener>()
            every { mockPlayer.addListener(capture(listener)) } returns Unit
            val av =
                TestTracks
                    .Builder()
                    .addVideo()
                    .addAudio()
                    .buildForExoPlayer()
                    .toTracks()
            every { mockPlayer.currentTracks } returns av
            every { mockPlayer.trackSelectionParameters } returns TrackSelectionParameters.Builder().build()
            createViewModel(Destination.Playback(movie.id, 0L))
            repeat(2) {
                listener.captured.onTracksChanged(av)
                testScheduler.advanceUntilIdle()
            }
            val retry = listener.captured
            verify(exactly = 0) { mockPlayer.removeListener(retry) }
            val format = if (supported) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_TYPE
            val late =
                TestTracks
                    .Builder()
                    .addVideo()
                    .addAudio()
                    .addTrack(
                        1,
                        MediaStreamType.SUBTITLE,
                        true,
                        format,
                    ).buildForExoPlayer()
                    .toTracks()
            every { mockPlayer.currentTracks } returns late
            retry.onTracksChanged(late)
            testScheduler.advanceUntilIdle()
            verify(exactly = 1) { mockPlayer.removeListener(retry) }
            verify(exactly = if (supported) 1 else 0) { mockPlayer.trackSelectionParameters = any() }
            coVerify(exactly = 2) { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) }
            verify(exactly = 2) { mockPlayer.setMediaItem(any(), any<Long>()) }
        }

    private fun assertPlaybackUri(expected: String) {
        val item = slot<MediaItem>()
        verify(exactly = 1) { mockPlayer.setMediaItem(capture(item), any<Long>()) }
        val uri = item.captured.localConfiguration?.uri
        Assert.assertEquals(expected, uri.toString())
    }

    @Test
    fun `Direct play uses each opened channel stream for playback and stop`() =
        runTest(testDispatcher) {
            val playState = mockk<PlayStateApi>()
            every { mockApi.playStateApi } returns playState
            coEvery { playState.reportPlaybackStopped(any()) } returns successResponse(Unit)

            for (number in 1..3) {
                val channel = movie().copy(type = BaseItemKind.TV_CHANNEL)
                val streamId = "opened-stream-$number"
                val sessionId = "session-$number"
                val source = mediaSource.copy(liveStreamId = streamId)
                val url = "$videoStreamUrl?liveStreamId=$streamId"
                coEvery { mockUserLibraryApi.getItem(channel.id) } returns successResponse(channel)
                coEvery { mockMediaInfoApi.getPostedPlaybackInfo(channel.id, any()) } returns
                    successResponse(PlaybackInfoResponse(mediaSources = listOf(source), playSessionId = sessionId))
                every {
                    mockVideosApi.getVideoStreamUrl(
                        itemId = channel.id,
                        mediaSourceId = source.id,
                        liveStreamId = streamId,
                        static = true,
                        tag = source.eTag,
                        playSessionId = sessionId,
                    )
                } returns url

                val viewModel = createViewModel(Destination.Playback(channel.id, 0L))

                assertPlaybackUri(url)
                viewModel.release()
                testScheduler.advanceUntilIdle()
                coVerify(exactly = 1) {
                    playState.reportPlaybackStopped(
                        match { it.itemId == channel.id && it.liveStreamId == streamId && it.playSessionId == sessionId },
                    )
                }
                clearMocks(mockPlayer, answers = false)
            }
        }

    @Test
    fun `Direct play of a movie requests a static URL without a live stream ID`() =
        runTest(testDispatcher) {
            coEvery { mockUserLibraryApi.getItem(movie.id) } returns successResponse(movie)

            createViewModel(Destination.Playback(movie.id, 0L))

            verify(exactly = 1) {
                mockVideosApi.getVideoStreamUrl(
                    itemId = movie.id,
                    mediaSourceId = mediaSource.id,
                    liveStreamId = null,
                    static = true,
                    tag = mediaSource.eTag,
                    playSessionId = playSessionId,
                )
            }
            assertPlaybackUri(videoStreamUrl)
        }

    @Test
    fun `Remote direct play keeps the original URL even with a live stream ID`() =
        runTest(testDispatcher) {
            val url = "https://example.org/live.ts?channel=1&format=a%2Bb"
            val source = mediaSource.copy(isRemote = true, path = url, liveStreamId = "opened-stream")
            coEvery { mockUserLibraryApi.getItem(movie.id) } returns successResponse(movie)
            coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } returns
                successResponse(PlaybackInfoResponse(mediaSources = listOf(source), playSessionId = playSessionId))

            createViewModel(Destination.Playback(movie.id, 0L))

            verify { mockVideosApi wasNot Called }
            assertPlaybackUri(url)
        }

    @Test
    fun `Never play intros`() =
        runTest(testDispatcher) {
            val movie = movie()
            coEvery { mockUserLibraryApi.getItem(movie.id) } returns successResponse(movie)

            val viewModel = createViewModel(Destination.Playback(movie.id, 0L))

            coVerify(exactly = 0) { mockUserLibraryApi.getIntros(any(), any()) }
            val mediaItem = slot<MediaItem>()
            verify(exactly = 1) { mockPlayer.setMediaItem(capture(mediaItem), any<Long>()) }
            Assert.assertEquals(movie.id.toString(), mediaItem.captured.mediaId)
            viewModel.state.value.also { state ->
                Assert.assertEquals(LoadingState.Success, state.loading)
                Assert.assertEquals(mediaSource.id, state.currentMediaInfo.sourceId)
            }
        }

    private fun setupForPlaylist() {
        coEvery { mockUserLibraryApi.getItem(playlist.id, any()) } returns
            successResponse(playlist)
        coEvery {
            mockPlaylistCreator.createFrom(
                item = playlist,
                startIndex = any(),
                sortAndDirection = any(),
                shuffled = any(),
                recursive = any(),
                filter = any(),
            )
        } returns PlaylistCreationResult.Success(playlistItems)
    }

    @Test
    fun `Play next up`() =
        runTest(testDispatcher) {
            setupForPlaylist()

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertEquals(playlistItems.items, state.playlist.items)
                Assert.assertEquals(0, state.playlistIndex)
            }

            viewModel.playNextUp()
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals(1, state.playlistIndex)
            }

            val mediaItem = slot<MediaItem>()
            val mediaItem2 = slot<MediaItem>()
            verifyOrder {
                mockPlayer.setMediaItem(capture(mediaItem), any<Long>())
                mockPlayer.setMediaItem(capture(mediaItem2), any<Long>())
            }
            Assert.assertEquals(movie.id.toString(), mediaItem.captured.mediaId)
            Assert.assertEquals(movie2.id.toString(), mediaItem2.captured.mediaId)
        }

    @Test
    fun `Play previous`() =
        runTest(testDispatcher) {
            setupForPlaylist()

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertEquals(playlistItems.items, state.playlist.items)
                Assert.assertEquals(0, state.playlistIndex)
            }

            viewModel.playNextUp()
            testScheduler.advanceUntilIdle()
            viewModel.playNextUp()
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals(2, state.playlistIndex)
            }

            viewModel.playPrevious()
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals(1, state.playlistIndex)
            }

            val mediaItems = mutableListOf<MediaItem>()
            verify(exactly = 4) {
                mockPlayer.setMediaItem(withArg { mediaItems.add(it) }, any<Long>())
            }
            Assert.assertEquals(4, mediaItems.size)
            Assert.assertEquals(movie.id.toString(), mediaItems[0].mediaId)
            Assert.assertEquals(movie2.id.toString(), mediaItems[1].mediaId)
            Assert.assertEquals(movie3.id.toString(), mediaItems[2].mediaId)
            Assert.assertEquals(movie2.id.toString(), mediaItems[3].mediaId)
        }

    @OptIn(InternalCoroutinesApi::class)
    @Test
    fun `Show next up at end of playback`() =
        runTest(testDispatcher) {
            setupForPlaylist()
            setupPreferences {
                showNextUpWhen = ShowNextUpWhen.END_OF_PLAYBACK
            }

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertEquals(playlistItems.items, state.playlist.items)
                Assert.assertEquals(0, state.playlistIndex)
                Assert.assertNull(state.nextUp)
            }

            viewModel.onPlaybackStateChanged(Player.STATE_ENDED)
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals(movie2, state.nextUp?.data)
            }
        }

    @Test
    fun `Show next up never`() =
        runTest(testDispatcher) {
            setupForPlaylist()
            setupPreferences {
                showNextUpWhen = ShowNextUpWhen.NEXT_UP_NEVER
            }

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertEquals(playlistItems.items, state.playlist.items)
                Assert.assertEquals(0, state.playlistIndex)
                Assert.assertNull(state.nextUp)
            }

            viewModel.onPlaybackStateChanged(Player.STATE_ENDED)
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertNull(state.nextUp)
                Assert.assertTrue(state.hasNext)
            }
            verify(exactly = 1) { mockNavigationManager.goBack() }
        }

    @Test
    fun `Playback ends with no next up`() =
        runTest(testDispatcher) {
            setupForPlaylist()
            setupPreferences {
                showNextUpWhen = ShowNextUpWhen.END_OF_PLAYBACK
            }

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertEquals(playlistItems.items, state.playlist.items)
                Assert.assertEquals(0, state.playlistIndex)
                Assert.assertNull(state.nextUp)
            }
            viewModel.playNextUp()
            viewModel.playNextUp()
            testScheduler.advanceUntilIdle()

            viewModel.onPlaybackStateChanged(Player.STATE_ENDED)
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertNull(state.nextUp)
                Assert.assertFalse(state.hasNext)
            }
            verify(exactly = 1) { mockNavigationManager.goBack() }
        }

    @Test
    fun `An episode queue goes on near its end`() =
        runTest(testDispatcher) {
            val movie4 = movie(name = "Test Movie 4")
            val continuation = EpisodesContinuation(UUID.randomUUID(), null, movie3.id)
            coEvery { mockUserLibraryApi.getItem(playlist.id, any()) } returns successResponse(playlist)
            coEvery {
                mockPlaylistCreator.createFrom(
                    item = playlist,
                    startIndex = any(),
                    sortAndDirection = any(),
                    shuffled = any(),
                    recursive = any(),
                    filter = any(),
                )
            } returns PlaylistCreationResult.Success(playlistItems.copy(continuation = continuation))
            coEvery { mockPlaylistCreator.continueEpisodes(continuation) } returns
                Playlist.fromMedia(listOf(BaseItem(movie4)))

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals(
                    listOf(movie.id, movie2.id, movie3.id, movie4.id),
                    state.playlist.items.map { it.id },
                )
                Assert.assertNull(state.playlist.continuation)
            }

            viewModel.playNextUp()
            testScheduler.advanceUntilIdle()
            coVerify(exactly = 1) { mockPlaylistCreator.continueEpisodes(any()) }
            Assert.assertTrue(viewModel.state.value.hasNext)
        }

    @Test
    fun `A queued item that can't be read shows an error instead of skipping the queue`() =
        runTest(testDispatcher) {
            setupForPlaylist()
            coEvery { mockUserLibraryApi.getItem(movie2.id, any()) } throws IOException("no network")

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))
            viewModel.playNextUp()
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals(1, state.playlistIndex)
                Assert.assertTrue(state.loading is LoadingState.Error)
            }
            verify(exactly = 1) { mockPlayer.setMediaItem(any(), any<Long>()) }
        }

    @Test
    fun `The queue row lists the episodes to come`() =
        runTest(testDispatcher) {
            val first = Playlist.fromMedia(List(Playlist.EPISODES_WINDOW) { BaseItem(movie(name = "Episode $it")) })
            val second = Playlist.fromMedia(List(Playlist.EPISODES_WINDOW) { BaseItem(movie(name = "Episode 1$it")) })
            val third = Playlist.fromMedia(List(3) { BaseItem(movie(name = "Episode 2$it")) })
            val afterFirst = EpisodesContinuation(UUID.randomUUID(), null, first.items.last().id)
            val afterSecond = afterFirst.copy(afterEpisodeId = second.items.last().id)
            coEvery { mockUserLibraryApi.getItem(playlist.id, any()) } returns successResponse(playlist)
            coEvery {
                mockPlaylistCreator.createFrom(
                    item = playlist,
                    startIndex = any(),
                    sortAndDirection = any(),
                    shuffled = any(),
                    recursive = any(),
                    filter = any(),
                )
            } returns PlaylistCreationResult.Success(first.copy(continuation = afterFirst))
            coEvery { mockPlaylistCreator.continueEpisodes(afterFirst) } returns second.copy(continuation = afterSecond)
            coEvery { mockPlaylistCreator.continueEpisodes(afterSecond) } returns third

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))
            Assert.assertEquals(Playlist.EPISODES_WINDOW - 1, viewModel.state.value.upcomingItems.size)

            viewModel.onQueueShown()
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals((first.items + second.items + third.items).map { it.id }, state.playlist.items.map { it.id })
                Assert.assertNull(state.playlist.continuation)
            }
        }

    @Test
    fun playItemInPlaylist() =
        runTest(testDispatcher) {
            setupForPlaylist()
            setupPreferences {
            }

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertEquals(playlistItems.items, state.playlist.items)
                Assert.assertEquals(0, state.playlistIndex)
                Assert.assertNull(state.nextUp)
            }

            viewModel.playItemInPlaylist(BaseItem(movie3))
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals(2, state.playlistIndex)
                Assert.assertNull(state.nextUp)
            }
            val mediaItem = slot<MediaItem>()
            val mediaItem2 = slot<MediaItem>()
            verifyOrder {
                mockPlayer.setMediaItem(capture(mediaItem), any<Long>())
                mockPlayer.setMediaItem(capture(mediaItem2), any<Long>())
            }
            Assert.assertEquals(movie.id.toString(), mediaItem.captured.mediaId)
            Assert.assertEquals(movie3.id.toString(), mediaItem2.captured.mediaId)
        }

    @Test
    fun `Media segments auto skip`() =
        runTest(testDispatcher, timeout = 8.seconds) {
            setupForPlaylist()
            setupPreferences {
                skipIntros = SkipSegmentBehavior.AUTO_SKIP
            }

            coEvery { mockMediaSegmentsApi.getItemSegments(movie.id) } returns
                successResponse(MediaSegmentDtoQueryResult(emptyList(), 0, 0))
            coEvery { mockMediaSegmentsApi.getItemSegments(movie2.id) } returns
                successResponse(segments)

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertNull(state.currentSegment)
            }

            every { mockPlayer.currentPosition } returns 5.5.seconds.inWholeMilliseconds

            try {
                // TODO better testability
                // This will start an infinite loop
                viewModel.playNextUp()
                testScheduler.advanceTimeBy(1500.milliseconds)

                viewModel.state.value.also { state ->
                    Assert.assertEquals(introSegmentMovie2, state.currentSegment?.segment)
                    Assert.assertTrue(state.currentSegment?.interacted == true)
                }
                verify(exactly = 1) {
                    // Verify only skipping a single time
                    mockPlayer.seekTo(introSegmentMovie2.endTicks.ticks.inWholeMilliseconds + 1)
                }
            } finally {
                viewModel.segmentJob?.cancel()
            }
        }

    @Test
    fun `Media segment ask to skip`() =
        runTest(testDispatcher, timeout = 8.seconds) {
            setupForPlaylist()
            setupPreferences {
                skipIntros = SkipSegmentBehavior.ASK_TO_SKIP
            }

            coEvery { mockMediaSegmentsApi.getItemSegments(movie.id) } returns
                successResponse(MediaSegmentDtoQueryResult(emptyList(), 0, 0))
            coEvery { mockMediaSegmentsApi.getItemSegments(movie2.id) } returns
                successResponse(segments)

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertNull(state.currentSegment)
            }

            every { mockPlayer.currentPosition } returns 5.5.seconds.inWholeMilliseconds

            try {
                // TODO better testability
                // This will start an infinite loop
                viewModel.playNextUp()
                testScheduler.advanceTimeBy(1000.milliseconds)

                viewModel.state.value.also { state ->
                    Assert.assertEquals(introSegmentMovie2, state.currentSegment?.segment)
                    Assert.assertTrue(state.currentSegment?.interacted == false)
                }
                verify(exactly = 0) { mockPlayer.seekTo(any()) }
            } finally {
                viewModel.segmentJob?.cancel()
            }
        }

    @Test
    fun `Media segment ask to skip and clicked`() =
        runTest(testDispatcher, timeout = 8.seconds) {
            setupForPlaylist()
            setupPreferences {
                skipIntros = SkipSegmentBehavior.ASK_TO_SKIP
            }

            coEvery { mockMediaSegmentsApi.getItemSegments(movie.id) } returns
                successResponse(MediaSegmentDtoQueryResult(emptyList(), 0, 0))
            coEvery { mockMediaSegmentsApi.getItemSegments(movie2.id) } returns
                successResponse(segments)

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertNull(state.currentSegment)
            }

            every { mockPlayer.currentPosition } returns 5.5.seconds.inWholeMilliseconds

            try {
                // TODO better testability
                // This will start an infinite loop
                viewModel.playNextUp()
                testScheduler.advanceTimeBy(1000.milliseconds)

                viewModel.state.value.also { state ->
                    Assert.assertEquals(introSegmentMovie2, state.currentSegment?.segment)
                    Assert.assertTrue(state.currentSegment?.interacted == false)
                }
                verify(exactly = 0) { mockPlayer.seekTo(any()) }

                viewModel.updateSegment(introSegmentMovie2.id, false)
                every { mockPlayer.currentPosition } returns introSegmentMovie2.endTicks.ticks.inWholeMilliseconds + 1
                testScheduler.advanceTimeBy(10.milliseconds)
                viewModel.state.value.also { state ->
                    Assert.assertNull(state.currentSegment)
                }
                verify(exactly = 1) {
                    // Verify only skipping a single time
                    mockPlayer.seekTo(introSegmentMovie2.endTicks.ticks.inWholeMilliseconds + 1)
                }
            } finally {
                viewModel.segmentJob?.cancel()
            }
        }

    @Test
    fun `Media segment ask to skip and dismissed`() =
        runTest(testDispatcher, timeout = 8.seconds) {
            setupForPlaylist()
            setupPreferences {
                skipIntros = SkipSegmentBehavior.ASK_TO_SKIP
            }

            coEvery { mockMediaSegmentsApi.getItemSegments(movie.id) } returns
                successResponse(MediaSegmentDtoQueryResult(emptyList(), 0, 0))
            coEvery { mockMediaSegmentsApi.getItemSegments(movie2.id) } returns
                successResponse(segments)

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertNull(state.currentSegment)
            }

            every { mockPlayer.currentPosition } returns 5.5.seconds.inWholeMilliseconds

            try {
                // TODO better testability
                // This will start an infinite loop
                viewModel.playNextUp()
                testScheduler.advanceTimeBy(1000.milliseconds)

                viewModel.state.value.also { state ->
                    Assert.assertEquals(introSegmentMovie2, state.currentSegment?.segment)
                    Assert.assertTrue(state.currentSegment?.interacted == false)
                }

                viewModel.updateSegment(introSegmentMovie2.id, true)
                testScheduler.advanceTimeBy(10.milliseconds)
                viewModel.state.value.also { state ->
                    Assert.assertEquals(introSegmentMovie2, state.currentSegment?.segment)
                    Assert.assertTrue(state.currentSegment?.interacted == true)
                }

                // Never skipped
                verify(exactly = 0) { mockPlayer.seekTo(any()) }
            } finally {
                viewModel.segmentJob?.cancel()
            }
        }

    @Test
    fun `Media segment ignore`() =
        runTest(testDispatcher, timeout = 8.seconds) {
            setupForPlaylist()
            setupPreferences {
                skipIntros = SkipSegmentBehavior.IGNORE
            }

            coEvery { mockMediaSegmentsApi.getItemSegments(movie.id) } returns
                successResponse(MediaSegmentDtoQueryResult(emptyList(), 0, 0))
            coEvery { mockMediaSegmentsApi.getItemSegments(movie2.id) } returns
                successResponse(segments)

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertNull(state.currentSegment)
            }

            every { mockPlayer.currentPosition } returns 5.5.seconds.inWholeMilliseconds

            try {
                // TODO better testability
                // This will start an infinite loop
                viewModel.playNextUp()
                testScheduler.advanceTimeBy(1000.milliseconds)

                viewModel.state.value.also { state ->
                    Assert.assertNull(state.currentSegment)
                }
                verify(exactly = 0) { mockPlayer.seekTo(any()) }
            } finally {
                viewModel.segmentJob?.cancel()
            }
        }

    @Test
    fun `Media segment not at current position`() =
        runTest(testDispatcher, timeout = 8.seconds) {
            setupForPlaylist()
            setupPreferences {
                skipIntros = SkipSegmentBehavior.AUTO_SKIP
            }

            coEvery { mockMediaSegmentsApi.getItemSegments(movie.id) } returns
                successResponse(MediaSegmentDtoQueryResult(emptyList(), 0, 0))
            coEvery { mockMediaSegmentsApi.getItemSegments(movie2.id) } returns
                successResponse(segments)

            val viewModel = createViewModel(Destination.PlaybackList(playlist.id))

            viewModel.state.value.also { state ->
                Assert.assertNull(state.currentSegment)
            }

            every { mockPlayer.currentPosition } returns 2.5.seconds.inWholeMilliseconds

            try {
                // TODO better testability
                // This will start an infinite loop
                viewModel.playNextUp()
                testScheduler.advanceTimeBy(1000.milliseconds)

                viewModel.state.value.also { state ->
                    Assert.assertNull(state.currentSegment)
                }
                verify(exactly = 0) { mockPlayer.seekTo(any()) }
            } finally {
                viewModel.segmentJob?.cancel()
            }
        }

    // The kids autoplay cap counts the episodes of a run, the first one included (spec 037)

    private fun asKid(
        autoplayEnabled: Boolean = true,
        autoplayCap: Int = 3,
    ) {
        kidsState.value =
            KidsModeState.Active(KidProfile(userId = 1, autoplayEnabled = autoplayEnabled, autoplayCap = autoplayCap), user)
    }

    /**
     * A queue of [size] episodes, played from the first
     */
    private suspend fun TestScope.playQueue(size: Int = 14): PlaybackViewModel {
        val queue = Playlist.fromMedia(List(size) { BaseItem(movie(name = "Episode ${it + 1}")) })
        coEvery { mockUserLibraryApi.getItem(playlist.id, any()) } returns successResponse(playlist)
        coEvery {
            mockPlaylistCreator.createFrom(
                item = playlist,
                startIndex = any(),
                sortAndDirection = any(),
                shuffled = any(),
                recursive = any(),
                filter = any(),
            )
        } returns PlaylistCreationResult.Success(queue)
        return createViewModel(Destination.PlaybackList(playlist.id))
    }

    private fun TestScope.endEpisode(viewModel: PlaybackViewModel) {
        viewModel.onPlaybackStateChanged(Player.STATE_ENDED)
        testScheduler.advanceUntilIdle()
    }

    /**
     * What the next-up countdown does when it finishes, as [PlaybackPage] runs it: only with next-up offered and
     * autoplay allowed
     *
     * @return whether the next episode started
     */
    private fun TestScope.countdownFinishes(viewModel: PlaybackViewModel): Boolean {
        if (viewModel.state.value.nextUp == null || !viewModel.shouldAutoPlayNextUp()) return false
        viewModel.autoPlayNextUp()
        testScheduler.advanceUntilIdle()
        return true
    }

    /**
     * Watch without touching the remote until playback stops by itself
     *
     * @param onEpisode called while each episode plays and again after it ended
     * @return how many episodes played, the first one included
     */
    private fun TestScope.watchUntilItStops(
        viewModel: PlaybackViewModel,
        onEpisode: () -> Unit = {},
    ): Int {
        var episodes = 1
        while (episodes < 30) {
            onEpisode()
            endEpisode(viewModel)
            onEpisode()
            if (!countdownFinishes(viewModel)) break
            episodes++
        }
        return episodes
    }

    private fun assertStoppedAtTheCap(viewModel: PlaybackViewModel) {
        viewModel.state.value.also { state ->
            Assert.assertTrue("the end screen shows", state.kidsEndScreen)
            Assert.assertNull("no next episode on offer", state.nextUp)
        }
        Assert.assertFalse("no countdown", viewModel.shouldAutoPlayNextUp())
    }

    @Test
    fun `A cap of N plays N episodes, the first one included, then the end screen`() =
        runTest(testDispatcher) {
            listOf(1, 3, 10).forEach { cap ->
                asKid(autoplayCap = cap)
                val viewModel = playQueue()

                Assert.assertEquals("cap $cap", cap, watchUntilItStops(viewModel))
                Assert.assertEquals(cap - 1, viewModel.state.value.playlistIndex)
                assertStoppedAtTheCap(viewModel)
            }
        }

    @Test
    fun `No limit plays past ten without a chip but still ends at the end of the queue`() =
        runTest(testDispatcher) {
            val profile = RuleChange.Autoplay(KidProfile.UNLIMITED_AUTOPLAY_CAP).apply(KidProfile(userId = 1))
            kidsState.value = KidsModeState.Active(profile, user)
            val viewModel = playQueue(size = 12)

            repeat(11) { index ->
                endEpisode(viewModel)
                Assert.assertEquals(index + 1, viewModel.episodesInRun)
                Assert.assertFalse(viewModel.state.value.kidsEndScreen)
                Assert.assertNull(inARow(viewModel.episodesInRun, profile.validAutoplayCap))
                Assert.assertTrue(countdownFinishes(viewModel))
            }
            endEpisode(viewModel)
            Assert.assertEquals(12, viewModel.episodesInRun)
            Assert.assertNull(viewModel.state.value.nextUp)
            Assert.assertTrue(viewModel.state.value.kidsEndScreen)
        }

    @Test
    fun `Off overrides remembered no limit and restoring a finite cap counts the whole run`() =
        runTest(testDispatcher) {
            val unlimited = RuleChange.Autoplay(0).apply(KidProfile(userId = 1))
            kidsState.value = KidsModeState.Active(unlimited, user)
            val viewModel = playQueue()
            endEpisode(viewModel)
            Assert.assertTrue(countdownFinishes(viewModel))
            endEpisode(viewModel)
            Assert.assertTrue(viewModel.shouldAutoPlayNextUp())

            val off = RuleChange.Autoplay(null).apply(unlimited)
            Assert.assertEquals(0, off.autoplayCap)
            kidsState.value = KidsModeState.Active(off, user)
            viewModel.autoPlayNextUp()
            testScheduler.advanceUntilIdle()
            Assert.assertEquals(2, viewModel.episodesInRun)
            Assert.assertFalse(viewModel.shouldAutoPlayNextUp())
            Assert.assertNotNull(viewModel.state.value.nextUp)
            viewModel.playNextUp()
            testScheduler.advanceUntilIdle()
            kidsState.value = KidsModeState.Active(RuleChange.Autoplay(3).apply(off), user)
            endEpisode(viewModel)
            Assert.assertEquals(3, viewModel.episodesInRun)
            assertStoppedAtTheCap(viewModel)
        }

    @Test
    fun `Keys during and between episodes don't restart the cap`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()

            // Pause, seek, showing the controls, audio or subtitles: every key reports an interaction
            val episodes = watchUntilItStops(viewModel, onEpisode = { repeat(3) { viewModel.reportInteraction() } })

            Assert.assertEquals(3, episodes)
            assertStoppedAtTheCap(viewModel)
        }

    @Test
    fun `Episodes started with Play now count`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()

            repeat(2) {
                endEpisode(viewModel)
                Assert.assertNotNull(viewModel.state.value.nextUp)
                // "Ver ya" on the next-up panel, a key press like any other
                viewModel.reportInteraction()
                viewModel.playNextUp()
                testScheduler.advanceUntilIdle()
            }
            endEpisode(viewModel)

            Assert.assertEquals(2, viewModel.state.value.playlistIndex)
            assertStoppedAtTheCap(viewModel)
        }

    @Test
    fun `Episodes reached with the player's Next count, and Next still works past the cap`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()

            repeat(2) {
                viewModel.reportInteraction()
                viewModel.playNextUp()
                testScheduler.advanceUntilIdle()
            }
            endEpisode(viewModel)
            assertStoppedAtTheCap(viewModel)

            // Past the cap, Next plays one more episode, which ends on the same screen
            viewModel.reportInteraction()
            viewModel.playNextUp()
            testScheduler.advanceUntilIdle()
            Assert.assertEquals(3, viewModel.state.value.playlistIndex)
            Assert.assertFalse(viewModel.state.value.kidsEndScreen)
            endEpisode(viewModel)
            assertStoppedAtTheCap(viewModel)
        }

    @Test
    fun `Previous doesn't lower the count`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()

            endEpisode(viewModel)
            Assert.assertTrue(countdownFinishes(viewModel))
            // The second episode plays; back to the first, which is the third to play
            viewModel.reportInteraction()
            viewModel.playPrevious()
            testScheduler.advanceUntilIdle()
            Assert.assertEquals(0, viewModel.state.value.playlistIndex)
            endEpisode(viewModel)

            assertStoppedAtTheCap(viewModel)
        }

    @Test
    fun `Watch again replays the last episode and ends on the same screen`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()
            watchUntilItStops(viewModel)

            viewModel.reportInteraction()
            viewModel.kidsWatchAgain()
            testScheduler.advanceUntilIdle()
            Assert.assertFalse(viewModel.state.value.kidsEndScreen)
            Assert.assertEquals(2, viewModel.state.value.playlistIndex)
            verify { mockPlayer.seekTo(0) }
            endEpisode(viewModel)

            assertStoppedAtTheCap(viewModel)
        }

    @Test
    fun `Leaving the player and starting again begins a new run`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            Assert.assertEquals(3, watchUntilItStops(playQueue()))

            // From the home or a series page: a new player, so a new view model
            Assert.assertEquals(3, watchUntilItStops(playQueue()))
        }

    @Test
    fun `With autoplay off the next episode is offered without a countdown, however many were watched`() =
        runTest(testDispatcher) {
            asKid(autoplayEnabled = false, autoplayCap = 3)
            val viewModel = playQueue()

            repeat(5) {
                endEpisode(viewModel)
                viewModel.state.value.also { state ->
                    Assert.assertNotNull(state.nextUp)
                    Assert.assertFalse(state.kidsEndScreen)
                }
                Assert.assertFalse(viewModel.shouldAutoPlayNextUp())
                viewModel.playNextUp()
                testScheduler.advanceUntilIdle()
            }
            Assert.assertEquals(5, viewModel.state.value.playlistIndex)
        }

    @Test
    fun `A film ends on the end screen whatever the cap`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val film = movie()
            coEvery { mockUserLibraryApi.getItem(film.id) } returns successResponse(film)
            val viewModel = createViewModel(Destination.Playback(film.id, 0L))

            endEpisode(viewModel)

            viewModel.state.value.also { state ->
                Assert.assertTrue(state.kidsEndScreen)
                Assert.assertNull(state.nextUp)
            }
        }

    @Test
    fun `A grown-up's queue has no cap and no end screen`() =
        runTest(testDispatcher) {
            setupPreferences { showNextUpWhen = ShowNextUpWhen.END_OF_PLAYBACK }
            val viewModel = playQueue()

            repeat(5) {
                endEpisode(viewModel)
                viewModel.state.value.also { state ->
                    Assert.assertNotNull(state.nextUp)
                    Assert.assertFalse(state.kidsEndScreen)
                }
                viewModel.playNextUp()
                testScheduler.advanceUntilIdle()
            }
        }

    @Test
    fun `The in-a-row chip on next-up counts the episodes of the run, no number twice`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()
            val chips = mutableListOf<InARow?>()

            // The chip is drawn with next-up only, so not for the episode the cap stops on. Keys are pressed on the way.
            do {
                viewModel.reportInteraction()
                endEpisode(viewModel)
                if (viewModel.state.value.nextUp != null) chips += inARow(viewModel.episodesInRun, 3)
            } while (countdownFinishes(viewModel))

            Assert.assertEquals(listOf(InARow(1, 3), InARow(2, 3)), chips)
            Assert.assertEquals(3, viewModel.episodesInRun)
        }

    @Test
    fun `An episode that ends while the next one is starting does nothing`() =
        runTest(testDispatcher) {
            // At the cap it would put the end screen over the new episode, under it the next-up card
            listOf(2, 5).forEach { cap ->
                asKid(autoplayCap = cap)
                val viewModel = playQueue()
                // The next stream takes a second to negotiate; the first episode keeps playing meanwhile
                coEvery { mockMediaInfoApi.getPostedPlaybackInfo(any(), any()) } coAnswers {
                    delay(1000)
                    successResponse(PlaybackInfoResponse(mediaSources = listOf(mediaSource), playSessionId = playSessionId))
                }
                clearMocks(mockPlayer, answers = false)

                // Next, or Play now, in the last second of the first episode, which then reaches its end
                viewModel.playNextUp()
                testScheduler.advanceTimeBy(100.milliseconds)
                verify(exactly = 0) { mockPlayer.setMediaItem(any(), any<Long>()) }
                viewModel.onPlaybackStateChanged(Player.STATE_ENDED)
                testScheduler.advanceUntilIdle()

                verify(exactly = 1) { mockPlayer.setMediaItem(any(), any<Long>()) }
                viewModel.state.value.also { state ->
                    Assert.assertEquals(1, state.playlistIndex)
                    Assert.assertFalse("cap $cap: no end screen over the new episode", state.kidsEndScreen)
                    Assert.assertNull("cap $cap: no next-up over the new episode", state.nextUp)
                }
                Assert.assertEquals(2, viewModel.episodesInRun)

                // The new episode ends as any other
                endEpisode(viewModel)
                Assert.assertEquals(cap == 2, viewModel.state.value.kidsEndScreen)
            }
        }

    @Test
    fun `The end screen goes when playback resumes by any route, and comes back at the end`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()
            watchUntilItStops(viewModel)
            assertStoppedAtTheCap(viewModel)

            // The remote's Play or Rewind key, or a seek from another device: the session plays, not the page
            viewModel.onIsPlayingChanged(true)
            Assert.assertFalse(viewModel.state.value.kidsEndScreen)
            Assert.assertEquals(3, viewModel.episodesInRun)
            viewModel.onIsPlayingChanged(false)
            endEpisode(viewModel)
            assertStoppedAtTheCap(viewModel)

            // Pausing under the end screen, or stopping, isn't playing again
            viewModel.onIsPlayingChanged(false)
            assertStoppedAtTheCap(viewModel)
        }

    @Test
    fun `Playing up to the very end, or watching again, doesn't lose the end screen`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 1)
            val viewModel = playQueue()

            // The episode plays, stalls and plays again in its last second, then ends
            viewModel.onIsPlayingChanged(true)
            viewModel.onIsPlayingChanged(false)
            viewModel.onIsPlayingChanged(true)
            viewModel.onIsPlayingChanged(false)
            endEpisode(viewModel)
            assertStoppedAtTheCap(viewModel)

            viewModel.kidsWatchAgain()
            testScheduler.advanceUntilIdle()
            viewModel.onIsPlayingChanged(true)
            Assert.assertFalse(viewModel.state.value.kidsEndScreen)
            viewModel.onIsPlayingChanged(false)
            endEpisode(viewModel)
            assertStoppedAtTheCap(viewModel)
        }

    @Test
    fun `The countdown asks the cap again when it fires`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()
            endEpisode(viewModel)
            Assert.assertTrue(viewModel.shouldAutoPlayNextUp())

            // A grown-up lowers the cap while the countdown runs
            asKid(autoplayCap = 1)
            viewModel.autoPlayNextUp()
            testScheduler.advanceUntilIdle()

            Assert.assertEquals(0, viewModel.state.value.playlistIndex)
            Assert.assertEquals(1, viewModel.episodesInRun)
        }

    @Test
    fun `Choosing an episode from the queue clears next-up`() =
        runTest(testDispatcher) {
            asKid(autoplayCap = 3)
            val viewModel = playQueue()
            endEpisode(viewModel)
            Assert.assertNotNull(viewModel.state.value.nextUp)

            viewModel.playItemInPlaylist(
                viewModel.state.value.playlist.items[2]
                    .item,
            )
            testScheduler.advanceUntilIdle()

            viewModel.state.value.also { state ->
                Assert.assertEquals(2, state.playlistIndex)
                Assert.assertNull(state.nextUp)
            }
            Assert.assertEquals(2, viewModel.episodesInRun)
        }

    /**
     * A kid's second episode of the run, playing inside its credits, with the next episode offered during credits
     */
    private suspend fun TestScope.creditsOfSecondEpisode(cap: Int): PlaybackViewModel {
        setupPreferences { showNextUpWhen = ShowNextUpWhen.DURING_CREDITS }
        asKid(autoplayCap = cap)
        coEvery { mockMediaSegmentsApi.getItemSegments(any()) } returns
            successResponse(MediaSegmentDtoQueryResult(emptyList(), 0, 0))
        val viewModel = playQueue()
        coEvery { mockMediaSegmentsApi.getItemSegments(any()) } answers {
            val credits =
                MediaSegmentDto(
                    id = UUID.randomUUID(),
                    itemId = firstArg(),
                    type = MediaSegmentType.OUTRO,
                    startTicks = 5.seconds.inWholeTicks,
                    endTicks = 10.seconds.inWholeTicks,
                )
            successResponse(MediaSegmentDtoQueryResult(listOf(credits), 1, 0))
        }
        every { mockPlayer.currentPosition } returns 5.5.seconds.inWholeMilliseconds
        viewModel.playNextUp()
        testScheduler.advanceTimeBy(1600.milliseconds)
        Assert.assertEquals(2, viewModel.episodesInRun)
        return viewModel
    }

    @Test
    fun `Credits under the cap offer the next episode`() =
        runTest(testDispatcher, timeout = 8.seconds) {
            val viewModel = creditsOfSecondEpisode(cap = 3)
            try {
                viewModel.state.value.also { state ->
                    Assert.assertNotNull(state.nextUp)
                    Assert.assertFalse(state.kidsEndScreen)
                }
                Assert.assertTrue(viewModel.shouldAutoPlayNextUp())
            } finally {
                viewModel.segmentJob?.cancel()
            }
        }

    @Test
    fun `Credits at the cap offer nothing, and the end screen waits for the episode to end`() =
        runTest(testDispatcher, timeout = 8.seconds) {
            val viewModel = creditsOfSecondEpisode(cap = 2)
            try {
                viewModel.state.value.also { state ->
                    Assert.assertNull(state.nextUp)
                    Assert.assertFalse(state.kidsEndScreen)
                }
                viewModel.segmentJob?.cancel()
                endEpisode(viewModel)
                assertStoppedAtTheCap(viewModel)
            } finally {
                viewModel.segmentJob?.cancel()
            }
        }
}
