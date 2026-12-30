package dev.aldoborrero.peke.services

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.aldoborrero.peke.BuildConfig
import dev.aldoborrero.peke.R
import dev.aldoborrero.peke.preferences.UpdateChannel
import dev.aldoborrero.peke.services.UpdateChecker.Companion.ASSET_NAME
import dev.aldoborrero.peke.services.hilt.StandardOkHttpClient
import dev.aldoborrero.peke.ui.isNotNullOrBlank
import dev.aldoborrero.peke.ui.showToast
import dev.aldoborrero.peke.util.PekeDispatchers
import dev.aldoborrero.peke.util.Version
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

/**
 * Checks if an app update is available
 */
@Singleton
class UpdateChecker
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:StandardOkHttpClient private val okHttpClient: OkHttpClient,
    ) {
        companion object {
            const val ASSET_NAME = "Peke"
            const val APK_NAME = "$ASSET_NAME.apk"

            private const val RELEASES = "https://api.github.com/repos/aldoborrero/peke/releases"

            private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

            val ACTIVE = BuildConfig.UPDATING_ENABLED
        }

        /**
         * If the app hasn't recently checked, check for any updates and if there is one, show a toast message
         *
         * This is safe to call many times because it will only show the toast at most once every 12 hours
         */
        suspend fun maybeShowUpdateToast(channel: UpdateChannel) {
            if (!ACTIVE) return
            val pref = PreferenceManager.getDefaultSharedPreferences(context)
            val now = Date()
            val lastUpdateCheckThreshold =
                pref
                    .getLong(context.getString(R.string.pref_key_update_last_check_threshold), 12)
                    .hours
            val lastUpdateCheck =
                pref.getLong(
                    context.getString(R.string.pref_key_update_last_check),
                    0,
                )
            val timeSince = (now.time - lastUpdateCheck).milliseconds
            Timber.v("Last successful update check was $timeSince ago")
            if (timeSince <= lastUpdateCheckThreshold) return
            val release = getUpdate(channel) ?: return
            pref.edit { putLong(context.getString(R.string.pref_key_update_last_check), now.time) }
            showToast(context, "${context.getString(R.string.update_available)}: ${release.version}", Toast.LENGTH_LONG)
        }

        /**
         * Get the currently installed version
         */
        fun getInstalledVersion(): Version {
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            return Version.fromString(pkgInfo.versionName!!)
        }

        suspend fun getRelease(version: Version): Release? {
            if (!ACTIVE) return null
            return withContext(PekeDispatchers.IO) {
                val rolling = (version.numCommits ?: 0) > 0
                val tag = if (rolling) "develop" else version.tag
                val channel = if (rolling) UpdateChannel.DEVELOPMENT else UpdateChannel.BETA
                fetch("/tags/$tag")
                    .jsonObject
                    .readRelease(channel, BuildConfig.DEBUG, Build.SUPPORTED_ABIS.toList())
                    ?.takeIf { if (rolling) it.version == version else it.version.compareTo(version) == 0 }
            }
        }

        suspend fun getUpdate(channel: UpdateChannel): Release? {
            if (!ACTIVE) return null
            return withContext(PekeDispatchers.IO) {
                val installed = getInstalledVersion()
                val abis = Build.SUPPORTED_ABIS.toList()

                fun parse(item: JsonObject) = item.readRelease(channel, BuildConfig.DEBUG, abis)
                when (channel) {
                    UpdateChannel.BETA -> {
                        var best: Release? = null
                        var page = 1
                        do {
                            val items = fetch("?per_page=100&page=${page++}").jsonArray
                            val candidate =
                                items
                                    .filterIsInstance<JsonObject>()
                                    .mapNotNull(
                                        ::parse,
                                    ).newestUpdate(best?.version ?: installed)
                            if (candidate != null) best = candidate
                        } while (items.size == 100)
                        best
                    }

                    else -> {
                        val endpoint = if (channel == UpdateChannel.DEVELOPMENT) "/tags/develop" else "/latest"
                        listOfNotNull(parse(fetch(endpoint).jsonObject)).newestUpdate(installed)
                    }
                }
            }
        }

        private fun fetch(path: String) =
            okHttpClient.newCall(Request.Builder().url("$RELEASES$path").build()).execute().use {
                check(it.isSuccessful) { "Update check failed: HTTP ${it.code}" }
                Json.parseToJsonElement(it.body.string())
            }

        /**
         * Download and install an update
         */
        @SuppressLint("RequestInstallPackagesPolicy")
        suspend fun installRelease(
            release: Release,
            callback: DownloadCallback,
        ) {
            withContext(PekeDispatchers.IO) {
                check(ACTIVE && release.version > getInstalledVersion())
                val url = requireNotNull(release.downloadUrl)
                cleanup()
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .get()
                        .build()
                okHttpClient.newCall(request).execute().use {
                    if (it.isSuccessful) {
                        Timber.v("Request successful for ${release.downloadUrl}")
                        callback.contentLength(it.body.contentLength())
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val contentValues =
                                ContentValues().apply {
                                    put(MediaStore.MediaColumns.DISPLAY_NAME, APK_NAME)
                                    put(MediaStore.MediaColumns.MIME_TYPE, APK_MIME_TYPE)
                                    put(
                                        MediaStore.MediaColumns.RELATIVE_PATH,
                                        Environment.DIRECTORY_DOWNLOADS,
                                    )
                                }
                            val resolver = context.contentResolver
                            val uri =
                                resolver.insert(
                                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                    contentValues,
                                )
                            if (uri != null) {
                                it.body.byteStream().use { input ->
                                    resolver.openOutputStream(uri).use { output ->
                                        copyTo(input, output!!, callback = callback)
                                    }
                                }

                                val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                intent.data = uri
                                context.startActivity(intent)
                            } else {
                                Timber.e("Resolver URI is null, trying fallback")
//                                showToast(context, "Unable to download the apk")
                                val targetFile = fallbackDownload(it, callback)
                                val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                intent.data =
                                    FileProvider.getUriForFile(
                                        context,
                                        context.packageName + ".provider",
                                        targetFile,
                                    )
                                context.startActivity(intent)
                            }
                        } else {
                            val targetFile = fallbackDownload(it, callback)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                intent.data =
                                    FileProvider.getUriForFile(
                                        context,
                                        context.packageName + ".provider",
                                        targetFile,
                                    )
                                context.startActivity(intent)
                            } else {
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.setDataAndType(Uri.fromFile(targetFile), APK_MIME_TYPE)
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        }
                    } else {
                        Timber.v("Request failed for ${release.downloadUrl}: ${it.code}")
                        showToast(context, "Error downloading the apk: ${it.code}")
                    }
                }
            }
        }

        private suspend fun fallbackDownload(
            response: Response,
            callback: DownloadCallback,
        ): File {
            val downloadDir =
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloadDir.mkdirs()
            val targetFile = File(downloadDir, APK_NAME)
            targetFile.outputStream().use { output ->
                response.body.byteStream().use { input ->
                    copyTo(input, output, callback = callback)
                }
            }
            return targetFile
        }

        /**
         * Check if the app has permission to write the download
         */
        fun hasPermissions(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                (
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ) == PackageManager.PERMISSION_GRANTED &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                        ) == PackageManager.PERMISSION_GRANTED
                )

        /**
         * Delete previously downloaded APKs
         */
        fun cleanup() {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver
                        .query(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            arrayOf(
                                MediaStore.MediaColumns._ID,
                                MediaStore.Files.FileColumns.DISPLAY_NAME,
                            ),
                            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?",
                            arrayOf(context.getString(R.string.app_name) + "%", APK_MIME_TYPE),
                            null,
                        )?.use { cursor ->
                            while (cursor.moveToNext()) {
                                val id = cursor.getString(0)
                                val displayName = cursor.getString(1)
                                Timber.v("id=$id, displayName=$displayName")
                            }
                        }
                    val deletedRows =
                        context.contentResolver.delete(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?",
                            arrayOf("$ASSET_NAME%", APK_MIME_TYPE),
                        )
                    Timber.i("Deleted $deletedRows rows")
                } else {
                    val downloadDir =
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    val targetFile = File(downloadDir, APK_NAME)
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Exception during cleanup")
            }
        }
    }

@Serializable
data class Release(
    val version: Version,
    val downloadUrl: String?,
    val publishedAt: String?,
    val body: String?,
    val notes: List<String>,
) {
    val content =
        "# ${version}\n" +
            (
                (notes.joinToString("\n").takeIf { it.isNotNullOrBlank() } ?: "") +
                    (body ?: "")
            ).replace(
                Regex("https://github.com/\\w*/\\w+/pull/(\\d+)"),
                "#$1",
            )
                // Remove the last line for full changelog since it's just a link
                .replace(Regex("\\*\\*Full Changelog\\*\\*.*"), "")
}

interface DownloadCallback {
    fun contentLength(contentLength: Long)

    fun bytesDownloaded(bytes: Long)
}

suspend fun copyTo(
    input: InputStream,
    out: OutputStream,
    bufferSize: Int = 64 * 1024,
    callback: DownloadCallback,
): Long =
    withContext(PekeDispatchers.IO) {
        var bytesCopied: Long = 0
        val buffer = ByteArray(bufferSize)
        var bytes = input.read(buffer)
        while (bytes >= 0) {
            out.write(buffer, 0, bytes)
            bytesCopied += bytes
            callback.bytesDownloaded(bytesCopied)
            bytes = input.read(buffer)
        }
        return@withContext bytesCopied
    }

fun getDownloadUrl(
    assets: JsonArray,
    debug: Boolean,
    supportedABIs: List<String> = Build.SUPPORTED_ABIS.toList(),
    tag: String? = null,
    build: String? = null,
): String? {
    val variant = if (debug) "debug" else "release"
    val prefix = "$ASSET_NAME-$variant"
    val versioned = build?.let { Regex("${Regex.escape(prefix + "-" + it)}-[0-9]+(.*)") }
    val urls = mutableMapOf<String, String>()
    for (asset in assets.filterIsInstance<JsonObject>()) {
        val name = (asset["name"] as? JsonPrimitive)?.content ?: continue
        val url = (asset["browser_download_url"] as? JsonPrimitive)?.content ?: continue
        if (tag != null && url != "https://github.com/aldoborrero/peke/releases/download/$tag/$name") continue
        val key = if (versioned == null) name else prefix + (versioned.matchEntire(name)?.groupValues?.get(1) ?: continue)
        urls[key] = url
    }
    for (abi in supportedABIs + "") {
        val suffix = if (abi.isEmpty()) ".apk" else "-$abi.apk"
        urls[prefix + suffix]?.let { return it }
        if (!debug) urls[ASSET_NAME + suffix]?.let { return it }
    }
    return null
}
