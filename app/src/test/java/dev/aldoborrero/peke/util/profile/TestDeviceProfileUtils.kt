package dev.aldoborrero.peke.util.profile

import dev.aldoborrero.peke.preferences.ExperimentalPreferences
import dev.aldoborrero.peke.preferences.enabled
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.model.api.CodecType
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.DlnaProfileType
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.ProfileConditionValue
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class TestDeviceProfileUtils {
    private fun unsupportedRangeTypes(
        profile: DeviceProfile,
        codec: String,
    ): Set<String> =
        profile.codecProfiles
            .filter { it.type == CodecType.VIDEO && it.codec == codec }
            .firstNotNullOf { codecProfile ->
                codecProfile.applyConditions.firstOrNull { it.property == ProfileConditionValue.VIDEO_RANGE_TYPE }?.value
            }.split("|")
            .toSet()

    private fun buildProfile(
        mediaTest: MediaCodecCapabilitiesTest,
        jellyfinTenEleven: Boolean = false,
        decodeAv1: Boolean = false,
        forceEnabledHdr: Set<String> = emptySet(),
        forceDisabledHdr: Set<String> = emptySet(),
        experimental: ExperimentalPreferences = ExperimentalPreferences.getDefaultInstance(),
        ac3Enabled: Boolean = true,
        downMixAudio: Boolean = false,
    ): DeviceProfile =
        createDeviceProfile(
            mediaTest = mediaTest,
            maxBitrate = 100_000_000,
            isAC3Enabled = ac3Enabled,
            downMixAudio = downMixAudio,
            assDirectPlay = true,
            pgsDirectPlay = true,
            decodeAv1 = decodeAv1,
            jellyfinTenEleven = jellyfinTenEleven,
            preferAc3ForSurround = experimental.enabled { preferAc3Surround },
            forceEnabledHdr = forceEnabledHdr,
            forceDisabledHdr = forceDisabledHdr,
            maxResolution = 0,
        )

    private fun preferAc3(enabled: Boolean) =
        ExperimentalPreferences
            .newBuilder()
            .setEnabled(enabled)
            .setPreferAc3Surround(true)
            .build()

    private fun assertAudioProfiles(
        profile: DeviceProfile,
        allowed: String,
        videoAudio: String = allowed,
        audioOnly: String = Codec.Audio.AAC,
    ) {
        val video = profile.transcodingProfiles.single { it.type == DlnaProfileType.VIDEO }
        Assert.assertEquals(MediaStreamProtocol.HLS, video.protocol)
        Assert.assertEquals(Codec.Container.TS, video.container)
        Assert.assertEquals(videoAudio, video.audioCodec)

        val audio = profile.transcodingProfiles.single { it.type == DlnaProfileType.AUDIO }
        Assert.assertEquals(audioOnly, audio.audioCodec)
        Assert.assertNull(audio.maxAudioChannels)
        for (type in listOf(DlnaProfileType.VIDEO, DlnaProfileType.AUDIO)) {
            Assert.assertEquals(allowed, profile.directPlayProfiles.single { it.type == type }.audioCodec)
        }
    }

    @Test
    fun `Video advertises allowed codecs in order by default and with experiments disabled`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        val allowed = supportedAudioCodecs.joinToString(",")
        assertAudioProfiles(buildProfile(mediaTest), allowed)
        assertAudioProfiles(buildProfile(mediaTest, experimental = preferAc3(false)), allowed)
    }

    @Test
    fun `Video prefers AC3 only when enabled without restricting direct play`() {
        val profile = buildProfile(mockk(relaxed = true), experimental = preferAc3(true))
        assertAudioProfiles(profile, supportedAudioCodecs.joinToString(","), videoAudio = Codec.Audio.AC3, audioOnly = Codec.Audio.AC3)
    }

    @Test
    fun `Video excludes AC3 and EAC3 when unsupported`() {
        val allowed = supportedAudioCodecs.filterNot { it == Codec.Audio.AC3 || it == Codec.Audio.EAC3 }.joinToString(",")
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        assertAudioProfiles(buildProfile(mediaTest, ac3Enabled = false), allowed)
        val stalePreference = buildProfile(mediaTest, ac3Enabled = false, experimental = preferAc3(true))
        assertAudioProfiles(stalePreference, allowed, audioOnly = Codec.Audio.AC3)
    }

    @Test
    fun `Downmix limits video to stereo and preserves downmix codec order`() {
        val profile = buildProfile(mockk(relaxed = true), downMixAudio = true)
        assertAudioProfiles(profile, "aac,mp2,mp3")
    }

    @Test
    fun `Video channel limit matches the codec condition with and without downmix`() {
        for ((downMix, channels) in listOf(false to "8", true to "2")) {
            val profile = buildProfile(mockk(relaxed = true), downMixAudio = downMix)
            val video = profile.transcodingProfiles.single { it.type == DlnaProfileType.VIDEO }
            Assert.assertEquals(channels, video.maxAudioChannels)
            val general = profile.codecProfiles.single { it.type == CodecType.VIDEO_AUDIO && it.codec.isNullOrEmpty() }
            Assert.assertEquals(channels, general.conditions.single { it.property == ProfileConditionValue.AUDIO_CHANNELS }.value)
        }
    }

    @Test
    fun `Test HEVC Profile 7 unsupported when device does not support it`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns false
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile = buildProfile(mediaTest, jellyfinTenEleven = true)
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(PekeVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test force enable overrides HEVC Profile 7 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns false
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile =
            buildProfile(
                mediaTest,
                jellyfinTenEleven = true,
                forceEnabledHdr =
                    setOf(
                        PekeVideoRangeType.DOVI_WITH_EL.serialName,
                        PekeVideoRangeType.DOVI_WITH_EL_HDR10_PLUS.serialName,
                    ),
            )
        Assert.assertFalse(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(PekeVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test force disable overrides HEVC Profile 7 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns true
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile =
            buildProfile(
                mediaTest,
                jellyfinTenEleven = true,
                forceDisabledHdr =
                    setOf(
                        PekeVideoRangeType.DOVI_WITH_EL.serialName,
                        PekeVideoRangeType.DOVI_WITH_EL_HDR10_PLUS.serialName,
                    ),
            )
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(PekeVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test AV1 Profile 5 unsupported when device does not support it`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns false

        val profile = buildProfile(mediaTest, decodeAv1 = false)
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(PekeVideoRangeType.DOVI.serialName))
    }

    @Test
    fun `Test force enable overrides AV1 Profile 5 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns false

        val profile =
            buildProfile(
                mediaTest,
                decodeAv1 = false,
                forceEnabledHdr = setOf(PekeVideoRangeType.DOVI.serialName),
            )
        Assert.assertFalse(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(PekeVideoRangeType.DOVI.serialName))
    }

    @Test
    fun `Test force disable overrides AV1 Profile 5 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns true

        val profile =
            buildProfile(
                mediaTest,
                decodeAv1 = false,
                forceDisabledHdr = setOf(PekeVideoRangeType.DOVI.serialName),
            )
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(PekeVideoRangeType.DOVI.serialName))
    }
}
