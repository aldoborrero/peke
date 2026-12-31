package dev.aldoborrero.peke.ui.playback

import androidx.media3.common.Player
import androidx.media3.common.Tracks
import org.jellyfin.sdk.model.api.MediaSourceInfo
import timber.log.Timber

class TracksChangedListener(
    val player: Player,
    val audioIndex: Int?,
    val subtitleIndex: Int?,
    val source: MediaSourceInfo,
    val onFailure: () -> Unit,
    private val waitForExternal: Boolean = false,
    private val isCurrent: () -> Boolean = { true },
) : Player.Listener {
    override fun onTracksChanged(tracks: Tracks) {
        Timber.v("onTracksChanged: $tracks")
        if (!isCurrent()) return
        if (tracks.groups.isNotEmpty()) {
            val result =
                TrackSelectionUtils.createTrackSelections(
                    player.trackSelectionParameters,
                    player.currentTracks,
                    audioIndex,
                    subtitleIndex,
                    source,
                )
            Timber.v("onTracksChanged: %s", result)
            // After the one fallback, A/V may arrive before the sidecar. Wait for a
            // later tracks event without requesting another stream or restarting playback.
            if (waitForExternal && result.subtitle == TrackSelected.NOT_FOUND && result.audioSelected) return
            player.removeListener(this)
            if (result.bothSelected) {
                player.trackSelectionParameters =
                    result.trackSelectionParameters
            } else {
                Timber.w(
                    "Failed to select tracks: %s",
                    result,
                )
                onFailure.invoke()
            }
        }
    }
}
