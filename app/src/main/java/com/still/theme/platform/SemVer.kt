package com.still.theme.platform

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        return when {
            preRelease == null && other.preRelease == null -> 0
            preRelease == null -> 1
            other.preRelease == null -> -1
            else -> preRelease.compareTo(other.preRelease)
        }
    }

    override fun toString(): String = buildString {
        append("$major.$minor.$patch")
        if (!preRelease.isNullOrBlank()) append("-$preRelease")
    }

    companion object {
        private val regex = Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.\-]+))?$""")

        fun parse(raw: String): SemVer? {
            val match = regex.matchEntire(raw.trim()) ?: return null
            val (maj, min, pat, pre) = match.destructured
            return SemVer(
                major = maj.toIntOrNull() ?: return null,
                minor = min.toIntOrNull() ?: return null,
                patch = pat.toIntOrNull() ?: return null,
                preRelease = pre.takeIf { it.isNotBlank() },
            )
        }
    }
}
