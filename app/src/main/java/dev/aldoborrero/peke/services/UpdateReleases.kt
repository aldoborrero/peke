package dev.aldoborrero.peke.services

import dev.aldoborrero.peke.preferences.UpdateChannel
import dev.aldoborrero.peke.util.Version
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

private val notePattern = Regex("<!-- app-note:(.+) -->")

private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.flag(key: String) = (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

/** Only the rolling release uses its title as a version. Never trust a stable-looking title on a preview. */
internal fun JsonObject.readRelease(
    channel: UpdateChannel,
    debug: Boolean,
    abis: List<String>,
): Release? {
    if (flag("draft") != false) return null
    val preview = flag("prerelease") ?: return null
    val tag = text("tag_name") ?: return null
    val development = channel == UpdateChannel.DEVELOPMENT
    val version = Version.tryFromString(if (development) text("name") else tag) ?: return null
    if (development) {
        if (tag != "develop" || !preview || version.numCommits == null) return null
    } else {
        if (version.tag != tag || preview != (version.stage != Version.Stage.STABLE)) return null
        if (preview && channel != UpdateChannel.BETA) return null
    }
    val assets = this["assets"] as? JsonArray ?: JsonArray(emptyList())
    // Pin rolling downloads to the advertised build, not a mutable Peke-release.apk alias.
    val build = if (development) text("name")!!.removePrefix("v") else null
    val url = getDownloadUrl(assets, debug, abis, tag, build)
    val body = text("body")
    val notes = notePattern.findAll(body.orEmpty()).map { it.groupValues[1] }.toList()
    return Release(version, url, text("published_at"), body, notes)
}

internal fun Iterable<Release>.newestUpdate(installed: Version): Release? =
    filter { it.downloadUrl != null && it.version > installed }.maxByOrNull { it.version }
