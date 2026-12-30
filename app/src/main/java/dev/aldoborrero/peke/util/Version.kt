package dev.aldoborrero.peke.util

import kotlinx.serialization.Serializable

/** A release tag, optionally followed by git describe's commit distance and hash. */
@Serializable
data class Version(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val numCommits: Int? = null,
    val hash: String? = null,
    val stage: Stage = Stage.STABLE,
    val sequence: Int = 0,
) : Comparable<Version> {
    enum class Stage { BETA, RC, STABLE }

    // A tag and its -0-gSHA build have the same precedence. Hashes are not ordered.
    override fun compareTo(other: Version): Int =
        compareValuesBy(
            this,
            other,
            Version::major,
            Version::minor,
            Version::patch,
            Version::stage,
            Version::sequence,
            { it.numCommits ?: 0 },
        )

    fun isAtLeast(version: Version): Boolean = this >= version

    fun isGreaterThan(version: Version): Boolean = this > version

    fun isLessThan(version: Version): Boolean = this < version

    fun isEqualOrBefore(version: Version): Boolean = this <= version

    val tag: String
        get() = "v$major.$minor.$patch" + if (stage == Stage.STABLE) "" else "-${stage.name.lowercase()}.$sequence"

    override fun toString(): String = if (numCommits != null && numCommits > 0 && hash != null) "$tag-$numCommits-g$hash" else tag

    companion object {
        private val VERSION_REGEX = Regex("""v?(\d+)\.(\d+)\.(\d+)(?:-(beta|rc)\.([1-9]\d*))?(?:-(\d+)-g([a-zA-Z0-9]+))?""")

        fun fromString(version: String): Version = tryFromString(version) ?: throw IllegalArgumentException(version)

        fun tryFromString(version: String?): Version? {
            val groups = VERSION_REGEX.matchEntire(version ?: return null)?.groups ?: return null
            return Version(
                major = groups[1]!!.value.toIntOrNull() ?: return null,
                minor = groups[2]!!.value.toIntOrNull() ?: return null,
                patch = groups[3]!!.value.toIntOrNull() ?: return null,
                stage =
                    when (groups[4]?.value) {
                        "beta" -> Stage.BETA
                        "rc" -> Stage.RC
                        else -> Stage.STABLE
                    },
                sequence = groups[5]?.let { it.value.toIntOrNull() ?: return null } ?: 0,
                numCommits = groups[6]?.let { it.value.toIntOrNull() ?: return null },
                hash = groups[7]?.value,
            )
        }
    }
}
