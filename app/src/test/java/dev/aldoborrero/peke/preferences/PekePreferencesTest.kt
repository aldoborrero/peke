package dev.aldoborrero.peke.preferences

import dev.aldoborrero.peke.BuildConfig
import dev.aldoborrero.peke.R
import dev.aldoborrero.peke.kids.ui.isGrownUp
import dev.aldoborrero.peke.ui.preferences.PreferenceGroup
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PekePreferencesTest {
    private fun PreferenceGroup<AppPreferences>.all() = preferences + conditionalPreferences.flatMap { it.preferences }

    /**
     * Everything Settings shows, in all its sections (spec 021 D8)
     */
    private val updateRows =
        if (BuildConfig.UPDATING_ENABLED) {
            arrayOf(AppPreference.Update, AppPreference.UpdateChannelPref, AppPreference.AutoCheckForUpdates)
        } else {
            emptyArray()
        }

    @Test
    fun channelDefaultsToStableAndSurvivesSerialization() {
        val old = AppPreferences.parseFrom(byteArrayOf())
        val pref = AppPreference.UpdateChannelPref
        assertEquals(UpdateChannel.STABLE, pref.getter(old))
        assertEquals(0, pref.valueToIndex(UpdateChannel.UNRECOGNIZED))
        for (channel in listOf(UpdateChannel.STABLE, UpdateChannel.BETA, UpdateChannel.DEVELOPMENT)) {
            val updated = pref.setter(old, pref.indexToValue(pref.valueToIndex(channel)))
            assertEquals(channel, AppPreferences.parseFrom(updated.toByteArray()).updateChannel)
        }
    }

    private val shown = PekeSettingsSection.entries.flatMap { section -> section.groups.flatMap { it.all() } }

    @Test
    fun legacyPhotosNeverMakeTheScreensaverRequestUnfilteredMedia() {
        val photo = BaseItemKind.PHOTO.serialName
        assertEquals(listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES), ScreensaverPreference.videoTypesFor(listOf(photo)))
        assertEquals(listOf(BaseItemKind.SERIES), ScreensaverPreference.videoTypesFor(listOf(photo, BaseItemKind.SERIES.serialName)))
    }

    @Test
    fun grownUpsGetThePlaybackSwitchesAndSetupSettings() {
        val expected =
            listOf(
                AppPreference.PlayerBackendPref,
                AppPreference.FfmpegPreference,
                AppPreference.DecodeAv1,
                AppPreference.MaxBitrate,
                AppPreference.MaxResolutionPref,
                AppPreference.RefreshRateSwitching,
                AppPreference.ResolutionSwitching,
                AppPreference.PlaybackDebugInfo,
                ExperimentalPreference.Enable,
                ExperimentalPreference.ExperimentalSettings,
                AppPreference.InstalledVersion,
                *updateRows,
                AppPreference.UserInterfaceLanguage,
                AppPreference.SubtitleStyle,
                AppPreference.ScreensaverSettings,
                AppPreference.OssLicenseInfo,
            )
        expected.forEach { assertTrue("missing ${it.title}", it in shown) }
    }

    @Test
    fun legacyMediaManagementFlagIsUnknownEvenWhenEnabled() {
        // InterfacePreferences: show_clock = true, enable_media_management = true, show_logos = true.
        val legacy = InterfacePreferences.parseFrom(byteArrayOf(0x30, 1, 0x60, 1, 0x68, 1))
        val restored =
            InterfacePreferences.parseFrom(
                legacy
                    .toBuilder()
                    .setShowClock(false)
                    .build()
                    .toByteArray(),
            )
        assertTrue(legacy.showClock && restored.showLogos)
        assertTrue(
            InterfacePreferences::class.java.fields.none {
                it.name.endsWith("_FIELD_NUMBER") && it.getInt(null) == 12
            },
        )
    }

    @Test
    fun settingsForGrownUpViewingAreLeftOut() {
        val excluded =
            listOf(
                AppPreference.DisplayTogglesPref,
                AppPreference.ShowLogos,
                AppPreference.BackdropStylePref,
                AppPreference.RememberSelectedTab,
                AppPreference.ShowNextUpTiming,
                AppPreference.UserProfileSettings,
                AppPreference.KidsMode,
            )
        excluded.forEach { assertTrue("unexpected ${it.title}", it !in shown) }
    }

    @Test
    fun aFreshInstallGetsItsDefaultsFromTheSerializer() {
        val defaults = AppPreferencesSerializer().defaultValue
        assertEquals(
            ScreensaverPreference.DimPercentage.defaultValue.toInt(),
            defaults.interfacePreferences.screensaverPreference.dimPercent,
        )
        assertEquals(AppPreference.MpvGpuNext.defaultValue, defaults.playbackPreferences.mpvOptions.useGpuNext)
    }

    @Test
    fun theLicenseAndResetAreInSettings() {
        // About has the version, the update check and the license (constitution VII), for the guarded Settings page
        val about = pekePreferences.single { it.title == R.string.about }.preferences
        assertEquals(
            listOf(
                AppPreference.InstalledVersion,
                *updateRows,
                AppPreference.OssLicenseInfo,
            ),
            about,
        )
        assertTrue(AppPreference.OssLicenseInfo.destination.isGrownUp())
        // Reset this TV comes last, in a group of its own
        assertEquals(listOf(AppPreference.ResetThisTv), pekePreferences.last().preferences)
        assertTrue(pekePreferences.last().conditionalPreferences.isEmpty())
        assertEquals(1, shown.count { it == AppPreference.OssLicenseInfo })
    }

    @Test
    fun settingsKeepEveryItemInItsGroupOrSubScreen() {
        // Every item Settings had before the regrouping
        val before =
            listOf(
                AppPreference.UserInterfaceLanguage,
                AppPreference.SubtitleStyle,
                AppPreference.ScreensaverSettings,
                AppPreference.ShowClock,
                AppPreference.KidsVoiceSearch,
                AppPreference.ServerAddress,
                AppPreference.SkipForward,
                AppPreference.SkipBack,
                AppPreference.SkipBackOnResume,
                AppPreference.OneClickPause,
                AppPreference.ControllerTimeout,
                AppPreference.DpadSeekModePref,
                AppPreference.SkipSegments,
                AppPreference.GlobalContentScale,
                AppPreference.MaxResolutionPref,
                AppPreference.MaxBitrate,
                AppPreference.RefreshRateSwitching,
                AppPreference.ResolutionSwitching,
                AppPreference.PlaybackDebugInfo,
                AppPreference.PlayerBackendPref,
                AppPreference.ExoPlayerSettings,
                AppPreference.MpvSettings,
                AppPreference.FfmpegPreference,
                AppPreference.DecodeAv1,
                AppPreference.InstalledVersion,
                *updateRows,
                AppPreference.OssLicenseInfo,
                AppPreference.SendAppLogs,
                AppPreference.SendCrashReports,
                AppPreference.DebugLogging,
                AppPreference.ImageDiskCacheSize,
                AppPreference.ClearImageCache,
                ExperimentalPreference.Enable,
                ExperimentalPreference.ExperimentalSettings,
                AppPreference.ResetThisTv,
            )
        before.forEach { assertTrue("missing ${it.title}", it in shown) }
        // Each item shows once
        assertEquals(shown.distinct(), shown)
    }

    @Test
    fun settingsAreGroupedInDesignsSections() {
        assertEquals(
            listOf(
                R.string.peke_settings_household,
                R.string.peke_settings_this_tv,
                R.string.about,
                R.string.peke_this_tv_start_over,
            ),
            pekePreferences.map { it.title },
        )
        // The household's parent code, then this TV, with its kids, the timer bar (spec 006 FR-019) and where its time sits (spec 022) and the theme (spec 007)
        assertEquals(listOf(AppPreference.ChangeParentCode), pekePreferences.first().all())
        assertEquals(
            listOf(
                AppPreference.ServerAddress,
                AppPreference.KidsOnThisTv,
                AppPreference.KidsVoiceSearch,
                AppPreference.KidsTimerBar,
                AppPreference.KidsTimerPlacement,
                AppPreference.ThemeColors,
                AppPreference.ScreensaverSettings,
                AppPreference.ShowClock,
                AppPreference.UserInterfaceLanguage,
                AppPreference.SubtitleStyle,
            ),
            pekePreferences[1].all(),
        )
        // Board 12's sections, in DESIGN's order: Playback and Advanced are sections now, not sub-screens
        assertEquals(
            listOf(
                listOf(pekePreferences[0]),
                listOf(pekePreferences[1]),
                pekePlaybackPreferences,
                pekeAdvancedPreferences,
                listOf(pekePreferences[2]),
                listOf(pekePreferences[3]),
            ),
            PekeSettingsSection.entries.map { it.groups },
        )
        assertEquals(PekeSettingsSection.RESET, PekeSettingsSection.entries.last())
        // Playback and player: the playback group, then the backend with its Exo or MPV settings
        assertEquals(listOf(R.string.playback, R.string.player_backend), pekePlaybackPreferences.map { it.title })
        assertEquals(3, pekePlaybackPreferences.last().conditionalPreferences.size)
        // Advanced: logs, crash reports, the image cache and experimental, with its settings when on
        assertEquals(
            listOf(
                AppPreference.SendAppLogs,
                AppPreference.SendCrashReports,
                AppPreference.DebugLogging,
                AppPreference.ImageDiskCacheSize,
                AppPreference.ClearImageCache,
                ExperimentalPreference.Enable,
                ExperimentalPreference.ExperimentalSettings,
            ),
            pekeAdvancedPreferences.single().all(),
        )
    }
}
