package dev.aldoborrero.peke.test

import dev.aldoborrero.peke.preferences.UpdateChannel
import dev.aldoborrero.peke.services.newestUpdate
import dev.aldoborrero.peke.services.readRelease
import dev.aldoborrero.peke.util.Version
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateChannelsTest {
    private val abis = listOf("arm64-v8a", "armeabi-v7a")

    private fun release(
        tag: String,
        preview: Boolean = false,
        draft: Boolean = false,
        apk: String = "Peke.apk",
        title: String = "v99.0.0",
    ) = Json
        .parseToJsonElement(
            """{"tag_name":"$tag","name":"$title","prerelease":$preview,"draft":$draft,
            "assets":[null,{"name":"$apk","browser_download_url":"https://github.com/aldoborrero/peke/releases/download/$tag/$apk"}]}""",
        ).jsonObject

    @Test
    fun previewsAndGitDistancesHaveNumericPrecedence() {
        val versions =
            listOf(
                "v0.2.1-100-gabc",
                "v0.3.0-beta.2",
                "0.3.0-beta.10",
                "v0.3.0-beta.10-7-gabc",
                "v0.3.0-rc.1",
                "0.3.0-rc.2-0-g123",
                "v0.3.0",
                "0.3.0-1-gdef",
            ).map(Version::fromString)
        versions.zipWithNext { a, b -> assertTrue(a < b) }
        assertEquals("v0.3.0-beta.10-7-gabc", versions[3].toString())
        assertEquals("v0.3.0-rc.2", versions[5].tag)
        assertEquals(0, Version.fromString("v0.3.0-rc.2").compareTo(versions[5]))
        for (invalid in listOf("v1.0.0-rc", "1.0.0-beta.0", "1.0.0-beta.99999999999", "99999999999.0.0", "1.0.0-alpha.1")) {
            assertNull(Version.tryFromString(invalid))
        }
    }

    @Test
    fun stableAndUnknownChannelsIgnoreAllPreviews() {
        for (channel in listOf(UpdateChannel.STABLE, UpdateChannel.UNRECOGNIZED)) {
            assertNull(release("v0.3.0-rc.1", true).readRelease(channel, false, abis))
            assertNull(release("v0.3.0-beta.1").readRelease(channel, false, abis))
            assertNull(release("v0.3.0", true).readRelease(channel, false, abis))
            assertEquals("v0.3.0", release("v0.3.0").readRelease(channel, false, abis)?.version?.tag)
        }
    }

    @Test
    fun betaSelectsHighestCompatiblePublishedVersionAndNeverDowngrades() {
        val candidates =
            listOf(
                release("v0.4.0", draft = true),
                release("develop", true),
                release("v0.4.0-beta.1", true, apk = "Peke-x86_64.apk"),
                release("v0.3.0-rc.1", true),
                release("v0.3.0-beta.10", true),
                release("v0.2.1"),
                release("v0.4.0-5-gabc"),
            ).mapNotNull { it.readRelease(UpdateChannel.BETA, false, abis) }
        val rc = Version.fromString("v0.3.0-rc.1")
        assertEquals(rc, candidates.newestUpdate(Version.fromString("v0.2.1"))?.version)
        assertNull(candidates.newestUpdate(Version.fromString("0.3.0-rc.1-0-gabc")))
        val stable = release("v0.3.0").readRelease(UpdateChannel.BETA, false, abis)!!
        assertEquals(stable, (candidates + stable).newestUpdate(rc))
        assertNull(listOf(stable).newestUpdate(Version.fromString("0.4.0-beta.1")))
    }

    @Test
    fun developmentRequiresTheMatchingVersionedAssetAndMainTag() {
        val build = "0.3.0-rc.1-8-gabc"
        val apk = "Peke-release-$build-3-armeabi-v7a.apk"
        val rolling = release("develop", true, apk = apk, title = "v$build")
        val candidate = rolling.readRelease(UpdateChannel.DEVELOPMENT, false, abis)!!
        assertEquals(Version.fromString(build), candidate.version)
        assertTrue(candidate.downloadUrl!!.endsWith("/develop/$apk"))
        assertNull(rolling.readRelease(UpdateChannel.BETA, false, abis))
        assertNull(rolling.readRelease(UpdateChannel.DEVELOPMENT, true, abis)?.downloadUrl)
        assertNull(release("develop-test", true, apk = apk, title = build).readRelease(UpdateChannel.DEVELOPMENT, false, abis))
        assertNull(
            release(
                "develop",
                true,
                apk = "Peke-release.apk",
                title = build,
            ).readRelease(UpdateChannel.DEVELOPMENT, false, abis)?.downloadUrl,
        )
    }
}
