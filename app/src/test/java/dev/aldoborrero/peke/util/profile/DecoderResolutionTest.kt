package dev.aldoborrero.peke.util.profile

import android.media.MediaFormat
import android.util.Size
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodecList

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class DecoderResolutionTest {
    private val probe = MediaCodecCapabilitiesTest(RuntimeEnvironment.getApplication())

    private fun addCodec(
        mime: String,
        width: Int,
        height: Int,
        softwareOnly: Boolean = false,
        encoder: Boolean = false,
    ) {
        val format = MediaFormat.createVideoFormat(mime, 0, 0)
        format.setInteger(MediaFormat.KEY_MAX_WIDTH, width)
        format.setInteger(MediaFormat.KEY_MAX_HEIGHT, height)
        val capabilities =
            MediaCodecInfoBuilder.CodecCapabilitiesBuilder
                .newBuilder()
                .setMediaFormat(format)
                .setColorFormats(intArrayOf())
                .setIsEncoder(encoder)
                .build()
        ShadowMediaCodecList.addCodec(
            MediaCodecInfoBuilder
                .newBuilder()
                .setName("$mime-$width-$height")
                .setIsEncoder(encoder)
                .setIsSoftwareOnly(softwareOnly)
                .setCapabilities(capabilities)
                .build(),
        )
    }

    @Test
    fun largerSoftwareBoundsDoNotInflateTheSharedVideoProfileLimits() {
        val types = listOf(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H265, MimeTypes.VIDEO_AV1, MimeTypes.VIDEO_VC1)
        for (mime in types) {
            addCodec(mime, 2048, 2048, softwareOnly = true)
            addCodec(mime, 1920, 1088)
        }
        for (mime in types) {
            assertEquals(mime, Size(1920, 1088), probe.getMaxResolution(mime))
        }
    }

    @Test
    fun unsupportedMimeDoesNotHideLaterDecodersOrPreventSoftwareFallback() {
        addCodec(MimeTypes.VIDEO_H264, 1920, 1080)
        addCodec(MimeTypes.VIDEO_H265, 2048, 2048, softwareOnly = true)
        assertEquals(Size(2048, 2048), probe.getMaxResolution(MimeTypes.VIDEO_H265))
        assertEquals(Size(0, 0), probe.getMaxResolution(MimeTypes.VIDEO_AV1))
    }

    @Test
    fun missingHardwareHeightFallsBackToAllDecoders() {
        addCodec(MimeTypes.VIDEO_H265, 1920, 0)
        addCodec(MimeTypes.VIDEO_H265, 2048, 2048, softwareOnly = true)
        assertEquals(Size(2048, 2048), probe.getMaxResolution(MimeTypes.VIDEO_H265))
    }

    @Test
    fun encodersDoNotCountAsDecoders() {
        addCodec(MimeTypes.VIDEO_H264, 3840, 2160, encoder = true)
        assertEquals(Size(0, 0), probe.getMaxResolution(MimeTypes.VIDEO_H264))
    }

    @Test
    @Config(sdk = [28])
    fun beforeQUsesIndependentMaximaAcrossAllDecoders() {
        addCodec(MimeTypes.VIDEO_H264, 3840, 1080)
        addCodec(MimeTypes.VIDEO_H264, 2048, 2048, softwareOnly = true)
        assertEquals(Size(3840, 2048), probe.getMaxResolution(MimeTypes.VIDEO_H264))
    }
}
