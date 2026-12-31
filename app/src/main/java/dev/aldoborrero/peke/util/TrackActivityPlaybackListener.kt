package dev.aldoborrero.peke.util

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.annotation.VisibleForTesting
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import dev.aldoborrero.peke.ui.launchIO
import dev.aldoborrero.peke.ui.playback.CurrentPlayback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.extensions.inWholeTicks
import timber.log.Timber
import java.util.Timer
import java.util.TimerTask
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Listens to playback and periodically saves playback activity to the server
 */
@OptIn(UnstableApi::class)
class TrackActivityPlaybackListener(
    private val api: ApiClient,
    private val player: Player,
    private val getState: () -> PlaybackItemState?,
) : Player.Listener {
    private val coroutineScope = CoroutineScope(PekeDispatchers.Main)
    private val task: TimerTask =
        object : TimerTask() {
            override fun run() {
                try {
                    reportFromTimer()
                } catch (ex: Exception) {
                    Timber.w(ex, "Exception during track activity timer")
                }
            }
        }

    @Volatile
    private var initialized = false

    /** When progress was last reported, in [SystemClock.elapsedRealtime] */
    @Volatile
    private var lastReported = 0L

    private var startJob: Job? = null

    @Volatile
    private var released = false

    @Synchronized
    fun init() {
        if (released || initialized || startJob?.isActive == true) return
        startJob =
            launch("reportPlaybackStart") {
                getState.invoke()?.let { state ->
                    Timber.v("reportPlaybackStart for ${state.itemId}")
                    api.playStateApi.reportPlaybackStart(
                        PlaybackStartInfo(
                            canSeek = true,
                            itemId = state.itemId,
                            isPaused = withContext(PekeDispatchers.Main) { !player.isPlaying },
                            playMethod = state.playMethod,
                            repeatMode = RepeatMode.REPEAT_NONE,
                            playbackOrder = PlaybackOrder.DEFAULT,
                            isMuted = false,
                            audioStreamIndex = state.audioStreamIndex,
                            subtitleStreamIndex = state.subtitleStreamIndex,
                            playSessionId = state.playSessionId,
                            liveStreamId = state.liveStreamId,
                        ),
                    )

                    val delay = 5.seconds.inWholeMilliseconds
                    // Every x seconds, check if the video is playing
                    synchronized(this@TrackActivityPlaybackListener) {
                        if (!released) {
                            TIMER.schedule(task, delay, delay)
                            initialized = true
                        }
                    }
                }
            }
    }

    @Synchronized
    fun release() {
        if (released) return
        released = true
        val start = startJob
        task.cancel()
        TIMER.purge()
        val position = player.currentPosition.milliseconds
        launch("reportPlaybackStopped") {
            start?.join()
            getState.invoke()?.let { state ->
                Timber.v("reportPlaybackStopped for ${state.itemId} at $position")
                if (position < Duration.ZERO) {
                    Timber.w("Negative position when reporting playback stopped: %s", position)
                }
                api.playStateApi.reportPlaybackStopped(
                    PlaybackStopInfo(
                        itemId = state.itemId,
                        positionTicks = position.inWholeTicks.takeIf { it >= 0 },
                        failed = false,
                        playSessionId = state.playSessionId,
                        liveStreamId = state.liveStreamId,
                    ),
                )
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (initialized) {
            saveActivity(-1)
        } else if (isPlaying) {
            init()
        }
    }

    /**
     * A seek while paused is reported at once: the timer reports only once a minute while paused
     */
    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (initialized && reason == Player.DISCONTINUITY_REASON_SEEK && !player.playWhenReady) {
            saveActivity(-1)
        }
    }

    /** The timer's report, every 5 s */
    @VisibleForTesting
    internal fun reportFromTimer() = saveActivity(-1L, fromTimer = true)

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) {
            Timber.v("onPlaybackStateChanged STATE_ENDED")
            saveActivity(player.duration)
        }
    }

    /**
     * Report the progress. The timer's reports while paused are sent only every [PAUSED_REPORT_INTERVAL], enough to
     * keep the session alive on the server: pausing, resuming and seeking report straight away. Buffering isn't a
     * pause: the player isn't playing then, but is to play, and its reports go on.
     */
    private fun saveActivity(
        position: Long,
        fromTimer: Boolean = false,
    ) {
        if (released) return
        launch("saveActivity") {
            getState.invoke()?.let { state ->
                val calcPosition =
                    withContext(PekeDispatchers.Main) {
                        (if (position >= 0) position else player.currentPosition)
                    }
                if (calcPosition > 0) {
                    val (isPaused, pausedByUser) =
                        withContext(PekeDispatchers.Main) { !player.isPlaying to !player.playWhenReady }
                    val now = SystemClock.elapsedRealtime()
                    if (fromTimer && pausedByUser && now - lastReported < PAUSED_REPORT_INTERVAL.inWholeMilliseconds) {
                        return@let
                    }
                    lastReported = now
                    Timber.v("saveActivity: itemId=${state.itemId}, pos=$calcPosition")
                    api.playStateApi.reportPlaybackProgress(
                        PlaybackProgressInfo(
                            itemId = state.itemId,
                            positionTicks = calcPosition.milliseconds.inWholeTicks,
                            canSeek = true,
                            isPaused = isPaused,
                            isMuted = false,
                            playMethod = state.playMethod,
                            repeatMode = RepeatMode.REPEAT_NONE,
                            playbackOrder = PlaybackOrder.DEFAULT,
                            audioStreamIndex = state.audioStreamIndex,
                            subtitleStreamIndex = state.subtitleStreamIndex,
                            playSessionId = state.playSessionId,
                            liveStreamId = state.liveStreamId,
                        ),
                    )
                }
            }
        }
    }

    private fun launch(
        name: String,
        block: suspend CoroutineScope.() -> Unit,
    ): Job =
        coroutineScope.launchIO {
            try {
                block.invoke(this)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Exception during %s", name)
            }
        }

    companion object {
        private const val TAG = "TrackActivityPlaybackListener"

        private val TIMER by lazy { Timer("$TAG-timer", true) }

        /** Well under the time after which Jellyfin stops a playing session that doesn't check in */
        private val PAUSED_REPORT_INTERVAL = 60.seconds
    }
}

data class PlaybackItemState(
    val itemId: UUID,
    val playMethod: PlayMethod,
    val audioStreamIndex: Int? = null,
    val subtitleStreamIndex: Int? = null,
    val playSessionId: String? = null,
    val liveStreamId: String? = null,
) {
    constructor(
        playback: CurrentPlayback,
    ) : this(
        itemId = playback.item.id,
        playMethod = playback.playMethod,
        audioStreamIndex = playback.audioIndex.takeIf { it >= 0 },
        subtitleStreamIndex = playback.subtitleIndex.takeIf { it >= 0 },
        playSessionId = playback.playSessionId,
        liveStreamId = playback.liveStreamId,
    )
}
