package gg.vossis.nickroller

import java.util.Locale

/** Words that make a nick read like a real (often OG) Minecraft name, from nick-words.txt. Lower case, letters only. */
object NickWords {
    val themes: Map<String, List<String>> by lazy {
        val text = NickWords::class.java.getResourceAsStream("/assets/nickroller/nick-words.txt")?.bufferedReader()?.use { it.readText() } ?: ""
        text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") && ':' in it }
            .associate { line -> line.substringBefore(':').trim() to line.substringAfter(':').trim().split(Regex("\\s+")) }
    }
    val words: Set<String> by lazy { themes.values.flatten().filter { it.matches(Regex("^[a-z]{2,12}$")) }.toSet() }
    val names: Set<String> by lazy { themes["names"].orEmpty().toSet() }

    fun isWord(s: String) = s.lowercase(Locale.ROOT) in words
    fun isName(s: String) = s.lowercase(Locale.ROOT) in names

    /** Splits [s] (lower case letters) entirely into known words, fewest parts first; null if it can't. */
    fun segment(s: String, maxParts: Int = 3): List<String>? {
        val n = s.length
        val best = arrayOfNulls<List<String>>(n + 1)
        best[0] = emptyList()
        for (i in 0 until n) {
            val cur = best[i] ?: continue
            if (cur.size >= maxParts) continue
            for (j in minOf(n, i + 12) downTo i + 2) {
                val w = s.substring(i, j)
                if (w !in words) continue
                val cand = cur + w
                if (best[j] == null || cand.size < best[j]!!.size) best[j] = cand
            }
        }
        return best[n]
    }
}

/**
 * The shapes a rolled Hypixel nick can have, ranked by how much they read like a real (or OG)
 * account, plus the "tells" that make a nick obvious. The examples come from Hypixel forum threads
 * on /nick formats and real rolled nicks.
 */
object NickStyles {
    class Style(val id: String, val name: String, val tier: Char, val examples: List<String>, val test: (String) -> Boolean)
    class Tell(val id: String, val label: String, val unless: List<String> = emptyList(), val test: (String) -> Boolean)

    private val LETTERS = Regex("^[A-Za-z]+$")
    private fun lettersOnly(n: String) = LETTERS.matches(n)
    private fun wordish(s: String) = NickWords.isWord(s) || NickWords.isName(s)
    private val CAMEL = Regex("[A-Z]?[a-z]+|[A-Z]+(?![a-z])")

    /** "FluffyTea" -> [Fluffy, Tea]; "Fluffy_Kitty" -> [Fluffy, Kitty]; lower-case runs split by the dictionary. */
    fun parts(n: String): List<String> {
        if ('_' in n) return n.split('_')
        val camel = CAMEL.findAll(n).map { it.value }.toList().ifEmpty { listOf(n) }
        if (camel.size > 1) return camel
        return NickWords.segment(n.lowercase(Locale.ROOT)) ?: listOf(n)
    }

    private val SUFFIXES = listOf("ies" to "y", "es" to "", "s" to "", "ing" to "", "ing" to "e", "er" to "", "er" to "e", "ers" to "", "y" to "", "ie" to "", "ey" to "")
    private val DOUBLE_END = Regex("(.)\\1$")

    /** A word with a "semi-OG" ending (Ravens, Glitching, Frosty, Hunter) -> its base word, or null. */
    fun semiBase(w: String): String? {
        val l = w.lowercase(Locale.ROOT)
        for ((suf, add) in SUFFIXES) {
            if (l.length > suf.length + 2 && l.endsWith(suf)) {
                val base = l.dropLast(suf.length) + add
                if (NickWords.isWord(base)) return base
                if (DOUBLE_END.containsMatchIn(base) && NickWords.isWord(base.dropLast(1))) return base.dropLast(1)
            }
        }
        return null
    }

    private val STRETCHED = Regex("^([A-Za-z]*?)([A-Za-z])\\2{2,}$")
    /** Capitalised, letters only, one vowel held 3+ times anywhere: Cooool, Yeeeet, Sleeeepy. */
    private val VOWEL_STRETCH = Regex("^[A-Z][a-z]*?([aeiouy])\\1{2,}[a-z]*$")
    private val SHORT = Regex("^[A-Za-z]{3,4}$")
    private val ECHO = Regex("^([A-Za-z]{2,6})\\1{1,3}$", RegexOption.IGNORE_CASE)
    private val WRAPPED = Regex("^(_{1,2})[A-Za-z][A-Za-z0-9]{1,11}\\1$")
    private val SHORT_DIGIT = Regex("^[A-Za-z]{3,6}\\d$")
    private val XX = Regex("^xX[A-Za-z0-9]{2,12}Xx$")
    private val NAME_YEAR = Regex("^[A-Za-z]{3,11}_?(?:19[89]\\d|20[0-2]\\d)$")
    private val NAME_NUM = Regex("^[A-Za-z]{3,12}_?\\d{2,3}$")

    val STYLES: List<Style> = listOf(
        Style("og", "OG word", 'S', listOf("Frost", "Raven", "Glacier")) { n -> lettersOnly(n) && n.length >= 3 && NickWords.isWord(n) },
        Style("stretched", "Stretched word", 'S', listOf("Eagleeee", "Snakeeeee", "Frostttt")) { n ->
            val m = STRETCHED.find(n)
            m != null && m.groupValues[1].length >= 2 && (wordish(m.groupValues[1] + m.groupValues[2]) || wordish(m.groupValues[1] + m.groupValues[2] + m.groupValues[2]))
        },
        Style("short", "Short", 'S', listOf("Cube", "Zyx", "Mako")) { n -> SHORT.matches(n) },
        // Stretched word only takes a real word held at the end; this takes any held vowel, mid-name too.
        Style("vowel_stretch", "Vowel stretch", 'A', listOf("Cooool", "Yeeeet", "Sleeeepy", "Baaark")) { n -> VOWEL_STRETCH.matches(n) },
        Style("echo", "Echo", 'A', listOf("BlueBlueBlue", "ByeBye", "Toto")) { n -> ECHO.matches(n) },
        Style("word_word", "Word_Word", 'A', listOf("Nice_Night", "Fluffy_Kitty", "Lazy_Panda")) { n ->
            val p = n.split('_'); p.size == 2 && p.all { it.length >= 2 && lettersOnly(it) && wordish(it) }
        },
        Style("two_words", "TwoWords", 'A', listOf("FluffyTea", "DeadlyKen", "CoolBoy")) { n ->
            lettersOnly(n) && parts(n).let { p -> p.size == 2 && p.all { it.length >= 2 && wordish(it) } }
        },
        Style("semi_og", "Semi-OG", 'A', listOf("Ravens", "Glitching", "Frosty")) { n -> lettersOnly(n) && n.length >= 4 && !NickWords.isWord(n) && semiBase(n) != null },
        Style("wrapped", "__wrapped__", 'B', listOf("__kfir__", "_oCats_", "__Frost__")) { n -> WRAPPED.matches(n) },
        Style("short_digit", "Short + digit", 'B', listOf("Tony9", "ruby8", "Kai7")) { n -> SHORT_DIGIT.matches(n) },
        Style("xx", "xX classic Xx", 'B', listOf("xXPsychoKidXx", "xXFrostXx")) { n -> XX.matches(n) },
        Style("name_year", "NameYear", 'C', listOf("Jake2009", "EdwardG2008", "Lily_2011")) { n -> NAME_YEAR.matches(n) },
        Style("name_num", "Name + numbers", 'C', listOf("Rory417", "Max_22")) { n -> NAME_NUM.matches(n) },
    )
    private val BY_ID = STYLES.associateBy { it.id }

    /** A style from a settings label: today's "OG word · Frost" or 0.3's "OG word (S)". */
    fun byLabel(label: String): Style? {
        val name = label.substringBefore(" · ").substringBefore(" (").trim()
        return STYLES.firstOrNull { it.name == name }
    }

    /** Substrings that make a name read as offensive (short and generic on purpose). */
    private val OFFENSIVE = Regex("f[a4]n?gg?[o0]t|fag|n[i1]gg|n[i1]qq|n[i1]c?kh+err|retard|rape|nazi|hitler|kys|porn|slut|whore|pussy|cock|dick|cum(?!b)|sex", RegexOption.IGNORE_CASE)
    private val THE = Regex("^the(?:[A-Z_]|[a-z]{5,})", RegexOption.IGNORE_CASE)
    private val IM_ITS = Regex("^(?:i_?m|its|iam)(?:_|[A-Z]|[a-z]{3,}\\d)", RegexOption.IGNORE_CASE)
    private val LEET = Regex("[A-Za-z][0-9]+[A-Za-z]")
    private val MANY_DIGITS = Regex("\\d{3,}$")
    private val FULL_NAME_YEAR = Regex("^[a-z]{8,}(?:19|20)\\d\\d$")

    /** Shapes that make experienced players (and snipers) think "nick" at a glance. */
    val TELLS: List<Tell> = listOf(
        Tell("the", "starts with \"The\"") { n -> THE.containsMatchIn(n) && !NickWords.isWord(n) && !NickWords.isName(n) },
        Tell("im_its", "starts with \"Im\"/\"Its\"") { n -> IM_ITS.containsMatchIn(n) && !NickWords.isWord(n) },
        Tell("leet", "numbers in place of letters") { n -> LEET.containsMatchIn(n) },
        Tell("many_digits", "ends in 3+ digits", unless = listOf("name_year", "name_num")) { n -> MANY_DIGITS.containsMatchIn(n) },
        Tell("full_name_year", "firstname+lastname+year") { n -> FULL_NAME_YEAR.matches(n) },
        // Hypixel's generator really has produced names that read as slurs when run together.
        Tell("offensive", "reads as offensive") { n -> OFFENSIVE.containsMatchIn(n) },
    )

    /** The enabled styles a name has (all styles when [enabled] is null). */
    fun stylesOf(name: String, enabled: Collection<String>? = null): List<Style> =
        (enabled?.mapNotNull { BY_ID[it] } ?: STYLES).filter { it.test(name) }

    /** The tells a name shows, ignoring ones that come with a style you explicitly chose. */
    fun tellsOf(name: String, matchedStyleIds: Collection<String> = emptyList()): List<Tell> =
        TELLS.filter { t -> t.test(name) && t.unless.none { it in matchedStyleIds } }
}

/**
 * The Styles menu in settings: one entry per [NickStyles.STYLES], same order (best first), each with an
 * example so you can see what it means. Constants because annotation options have to be.
 */
object StyleMenu {
    const val OG = "OG word · Frost"
    const val STRETCHED = "Stretched word · Frostttt"
    const val SHORT = "Short · Mako"
    const val VOWEL = "Vowel stretch · Cooool"
    const val ECHO = "Echo · ByeBye"
    const val WORD_WORD = "Word_Word · Lazy_Panda"
    const val TWO_WORDS = "TwoWords · FluffyTea"
    const val SEMI_OG = "Semi-OG · Frosty"
    const val WRAPPED = "__wrapped__ · __Frost__"
    const val SHORT_DIGIT = "Short + digit · Kai7"
    const val XX = "xX classic Xx · xXFrostXx"
    const val NAME_YEAR = "NameYear · Jake2009"
    const val NAME_NUM = "Name + numbers · Rory417"

    val LABELS = listOf(OG, STRETCHED, SHORT, VOWEL, ECHO, WORD_WORD, TWO_WORDS, SEMI_OG, WRAPPED, SHORT_DIGIT, XX, NAME_YEAR, NAME_NUM)

    /** On by default: the ones that read like a real account (everything before __wrapped__). */
    fun defaults(): BooleanArray = BooleanArray(LABELS.size) { it < LABELS.indexOf(WRAPPED) }

    /** The style ids switched on in [on] (indexed like [LABELS]). */
    fun idsOn(on: BooleanArray): List<String> = NickStyles.STYLES.indices.filter { on.getOrElse(it) { false } }.map { NickStyles.STYLES[it].id }

    /** Old settings kept the chosen styles' labels ("OG word (S)"); the same choice as switches. */
    fun fromLabels(labels: Collection<String>): BooleanArray {
        val chosen = labels.mapNotNull { NickStyles.byLabel(it)?.id }.toSet()
        return BooleanArray(LABELS.size) { NickStyles.STYLES[it].id in chosen }
    }
}
