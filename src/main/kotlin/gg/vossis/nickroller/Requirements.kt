package gg.vossis.nickroller

/**
 * What a rolled name has to be: the basic checks you turned on, AND (if you chose any) at least one of
 * your styles or rules, AND - with [avoidObvious] - none of the "obvious nick" tells. A name that reads
 * as offensive is never accepted.
 */
class Requirements(
    styleIds: Collection<String>,
    rules: List<String>,
    private val minLength: Int = 3,
    private val maxLength: Int = 16,
    private val noDigits: Boolean = false,
    private val noUnderscore: Boolean = false,
    private val avoidObvious: Boolean = true,
) {
    data class Verdict(val ok: Boolean, val why: String = "", val hits: List<String> = emptyList())

    private val styles = styleIds.filter { id -> NickStyles.STYLES.any { it.id == id } }.distinct()
    private val compiled = NameRules.compile(rules)
    val ruleErrors: List<Pair<String, String>> get() = compiled.errors

    private val checks: List<(String) -> String?> = buildList {
        if (minLength > 3) add { n -> if (n.length >= minLength) null else "shorter than $minLength" }
        if (maxLength in 1..15) add { n -> if (n.length <= maxLength) null else "longer than $maxLength" }
        if (noDigits) add { n -> if (n.any(Char::isDigit)) "has digits" else null }
        if (noUnderscore) add { n -> if ('_' in n) "has an underscore" else null }
    }

    /** Nothing to look for: rolling would stop at the first name. */
    val empty: Boolean get() = styles.isEmpty() && compiled.size == 0 && checks.isEmpty()

    fun test(name: String): Verdict {
        for (c in checks) c(name)?.let { return Verdict(false, it) }
        val matched = if (styles.isNotEmpty()) NickStyles.stylesOf(name, styles) else emptyList()
        val tells = NickStyles.tellsOf(name, matched.map { it.id }).filter { avoidObvious || it.id == "offensive" }
        if (tells.isNotEmpty()) return Verdict(false, "looks like a nick: " + tells.first().label)
        if (styles.isEmpty() && compiled.size == 0) return Verdict(true)
        val hits = (if (compiled.size > 0) compiled.match(name) else emptyList()) + matched.map { it.name + " style" }
        return if (hits.isNotEmpty()) Verdict(true, hits = hits)
        else Verdict(false, if (compiled.size > 0) "no style or rule matched" else "not one of your styles")
    }
}
