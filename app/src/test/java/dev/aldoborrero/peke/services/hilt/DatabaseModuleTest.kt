package dev.aldoborrero.peke.services.hilt

import android.content.Context
import androidx.datastore.dataStoreFile
import androidx.test.core.app.ApplicationProvider
import dev.aldoborrero.peke.preferences.AppPreferences
import dev.aldoborrero.peke.preferences.AppPreferencesSerializer
import dev.aldoborrero.peke.preferences.ThemeMigration
import dev.aldoborrero.peke.preferences.updatePlaybackOverrides
import dev.aldoborrero.peke.preferences.updatePlaybackPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class DatabaseModuleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val serializer = AppPreferencesSerializer()
    private val file = context.dataStoreFile("app_preferences.pb")

    private suspend fun read(bytes: ByteArray? = null): AppPreferences {
        if (bytes != null) {
            file.parentFile!!.mkdirs()
            file.writeBytes(bytes)
        }
        return DatabaseModule.userPreferencesDataStore(context, serializer).data.first()
    }

    @Test
    fun `missing preferences use installation defaults`() =
        runTest {
            assertEquals(serializer.defaultValue, read())
        }

    @Test
    fun `corrupt preferences are replaced on disk with safe installation defaults`() =
        runTest {
            val recovered = read(byteArrayOf(0x0a, 0x7f))
            assertEquals(serializer.defaultValue, recovered)
            assertEquals(recovered, AppPreferences.parseFrom(file.readBytes()))
            assertFalse(recovered.interfacePreferences.searchPreferences.kidsVoiceSearch)
            with(recovered.playbackPreferences) {
                assertEquals(30_000L, skipForwardMs)
                assertEquals(10_000L, skipBackMs)
                assertEquals(5_000L, controllerTimeoutMs)
                assertTrue(overrides.ac3Supported)
                assertTrue(overrides.directPlayPgs)
                assertFalse(overrides.decodeAv1)
            }
        }

    @Test
    fun `empty valid message receives only the theme migration`() =
        runTest {
            assertEquals(ThemeMigration.migrate(AppPreferences.getDefaultInstance()), read(byteArrayOf()))
        }

    @Test
    fun `valid partial message preserves zero and false playback settings`() =
        runTest {
            val partial =
                AppPreferences
                    .getDefaultInstance()
                    .updatePlaybackPreferences {
                        skipForwardMs = 0
                        skipBackMs = 7000
                        controllerTimeoutMs = 0
                    }.updatePlaybackOverrides {
                        ac3Supported = false
                        directPlayPgs = false
                    }
            assertEquals(ThemeMigration.migrate(partial), read(partial.toByteArray()))
        }
}
