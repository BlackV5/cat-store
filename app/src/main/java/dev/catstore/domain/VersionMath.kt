package dev.catstore.domain

/**
 * Small, deterministic version comparison used for release tags. It intentionally does not try
 * to be a full semver library: it only needs to answer "is the candidate newer than installed".
 */
object VersionMath {
    private val PREFIX = Regex(
        """^(?:refs/tags/)?(?:version|release|app|build|ver)?[\s._/-]*""",
        RegexOption.IGNORE_CASE,
    )
    private val CALVER = Regex("""^((?:19|20)\d{2})-(\d{1,2})-(\d{1,2})(.*)$""")

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var value = raw.trim().removePrefix("refs/tags/").trim()
        value = value.substringBefore('+').trim()
        value = value.removePrefix("v").removePrefix("V").trim()
        value = PREFIX.replace(value, "").trim().trimStart('-', '_', '.')
        CALVER.matchEntire(value)?.let { match ->
            value = "${match.groupValues[1]}.${match.groupValues[2]}.${match.groupValues[3]}${match.groupValues[4]}"
        }
        return value
    }

    fun compare(a: String?, b: String?): Int {
        val left = normalize(a).lowercase()
        val right = normalize(b).lowercase()
        if (left == right) return 0

        val parsedLeft = parse(left)
        val parsedRight = parse(right)
        if (parsedLeft != null && parsedRight != null) {
            val max = maxOf(parsedLeft.numbers.size, parsedRight.numbers.size)
            for (index in 0 until max) {
                val l = parsedLeft.numbers.getOrElse(index) { 0L }
                val r = parsedRight.numbers.getOrElse(index) { 0L }
                if (l != r) return l.compareTo(r)
            }
            return comparePreRelease(parsedLeft.preRelease, parsedRight.preRelease)
        }
        return left.compareTo(right)
    }

    fun isNewer(candidate: String?, current: String?): Boolean {
        if (candidate.isNullOrBlank() || current.isNullOrBlank()) return false
        if (!isComparable(candidate) || !isComparable(current)) return false
        return compare(candidate, current) > 0
    }

    fun isComparable(raw: String?): Boolean = parse(normalize(raw).lowercase()) != null

    fun tagsEqual(a: String?, b: String?): Boolean {
        val left = normalize(a).lowercase()
        val right = normalize(b).lowercase()
        return left.isNotEmpty() && left == right
    }

    private data class Parsed(val numbers: List<Long>, val preRelease: String?)

    private fun parse(value: String): Parsed? {
        if (value.isEmpty()) return null
        val hyphen = value.indexOf('-')
        val core = if (hyphen >= 0) value.substring(0, hyphen) else value
        val pre = if (hyphen >= 0 && hyphen < value.length - 1) value.substring(hyphen + 1) else null
        val parts = core.split('.', '_')
        if (parts.isEmpty()) return null
        val numbers = parts.map { it.toLongOrNull() ?: return null }
        return Parsed(numbers, pre)
    }

    private fun comparePreRelease(a: String?, b: String?): Int {
        return when {
            a == null && b == null -> 0
            a == null -> 1
            b == null -> -1
            else -> {
                val left = a.split('.')
                val right = b.split('.')
                for (index in 0 until minOf(left.size, right.size)) {
                    val l = left[index]
                    val r = right[index]
                    val lNum = l.toLongOrNull()
                    val rNum = r.toLongOrNull()
                    val result = when {
                        lNum != null && rNum != null -> lNum.compareTo(rNum)
                        lNum != null -> -1
                        rNum != null -> 1
                        else -> l.compareTo(r)
                    }
                    if (result != 0) return result
                }
                left.size.compareTo(right.size)
            }
        }
    }
}
