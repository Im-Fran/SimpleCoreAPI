package cl.franciscosolis.simplecoreapi.modules.update

import java.math.BigInteger

private val CORE = Regex("""^(\d+(?:\.\d+)*)(.*)$""", RegexOption.DOT_MATCHES_ALL)
private val DIGITS = Regex("""\d+""")

/**
 * Compares two versions following semantic versioning, leniently: a leading `v` is ignored, missing
 * segments count as zero, build metadata (`+...`) is ignored and a prerelease (`1.0-beta`,
 * `1.0rc1`) is older than its final release.
 */
public fun compareVersions(first: String, second: String): Int {
    val (firstCore, firstPre) = parse(first)
    val (secondCore, secondPre) = parse(second)
    for (i in 0 until maxOf(firstCore.size, secondCore.size)) {
        val result = firstCore.getOrElse(i) { BigInteger.ZERO }.compareTo(secondCore.getOrElse(i) { BigInteger.ZERO })
        if (result != 0) return result
    }
    if (firstPre.isEmpty() || secondPre.isEmpty()) return secondPre.size.coerceAtMost(1) - firstPre.size.coerceAtMost(1)
    firstPre.zip(secondPre).forEach { (a, b) ->
        val aNumber = DIGITS.matches(a)
        val bNumber = DIGITS.matches(b)
        val result = when {
            aNumber && bNumber -> a.toBigInteger().compareTo(b.toBigInteger())
            aNumber != bNumber -> if (aNumber) -1 else 1
            else -> a.compareTo(b)
        }
        if (result != 0) return result
    }
    return firstPre.size - secondPre.size
}

/** Splits a version into its numeric segments and its prerelease identifiers. */
private fun parse(version: String): Pair<List<BigInteger>, List<String>> {
    val plain = version.trim().removePrefix("v").removePrefix("V").substringBefore('+')
    val match = CORE.matchEntire(plain)
    val core = match?.groupValues?.get(1)?.split('.')?.map { it.toBigInteger() } ?: emptyList()
    val rest = (match?.groupValues?.get(2) ?: plain).removePrefix("-").removePrefix(".")
    return core to if (rest.isEmpty()) emptyList() else rest.split('.', '-')
}
