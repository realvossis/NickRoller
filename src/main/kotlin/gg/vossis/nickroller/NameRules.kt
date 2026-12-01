package gg.vossis.nickroller

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Name Watch rules, one per entry: plain text matches anywhere ignoring case (`Cat`), `^cat` only at
 * the start, `cat$` only at the end, `^cat$` the whole name, `/regex/flags` is a regular expression,
 * blank lines and `#` comments are ignored. Port of nameRules.js (plus the ^/$ shorthands).
 *
 * A badly written regex can take exponential time ("catastrophic backtracking"). Matching runs on
 * the game thread, so every rule gets a small time budget per name; a rule that blows it is switched
 * off and reported instead of freezing the game.
 */
class NameRules private constructor(private val rules: List<Rule>, errors: List<Pair<String, String>>) {
    private sealed class Rule(val source: String) {
        class Text(source: String, val needle: String, private val start: Boolean, private val end: Boolean) : Rule(source) {
            fun matches(lower: String) = when {
                start && end -> lower == needle
                start -> lower.startsWith(needle)
                end -> lower.endsWith(needle)
                else -> lower.contains(needle)
            }
        }
        class Pattern(source: String, val re: Regex) : Rule(source)
    }

    private val disabled = ConcurrentHashMap.newKeySet<String>()
    private val _errors = java.util.concurrent.CopyOnWriteArrayList(errors)
    val errors: List<Pair<String, String>> get() = _errors

    val size: Int get() = rules.size - disabled.size

    private class TimedOut : RuntimeException(null, null, false, false)

    /** A CharSequence that gives up once its deadline passes; the regex engine reads through it. */
    private class Deadline(private val s: CharSequence, private val until: Long) : CharSequence {
        override val length: Int get() = s.length
        override fun get(index: Int): Char {
            if (System.nanoTime() > until) throw TimedOut()
            return s[index]
        }
        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = Deadline(s.subSequence(startIndex, endIndex), until)
        override fun toString() = s.toString()
    }

    /** Source text of every rule the name matches; empty = no match. */
    fun match(name: String?): List<String> {
        val n = (name ?: "").take(32)
        if (n.isEmpty()) return emptyList()
        val lower = n.lowercase(Locale.ROOT)
        val hits = ArrayList<String>(1)
        for (r in rules) {
            if (r.source in disabled) continue
            when (r) {
                is Rule.Text -> if (r.matches(lower)) hits += r.source
                is Rule.Pattern -> try {
                    if (r.re.containsMatchIn(Deadline(n, System.nanoTime() + BUDGET_NS))) hits += r.source
                } catch (_: TimedOut) {
                    if (disabled.add(r.source)) _errors += r.source to "too slow (catastrophic backtracking) - switched off"
                } catch (_: StackOverflowError) {
                    if (disabled.add(r.source)) _errors += r.source to "too complex - switched off"
                }
            }
        }
        return hits
    }

    companion object {
        const val MAX_RULES = 500
        const val MAX_RULE_LENGTH = 200
        private const val BUDGET_NS = 15_000_000L // 15 ms per rule per name
        val EMPTY = NameRules(emptyList(), emptyList())
        private val REGEX_FORM = Regex("^/(.+)/([a-z]*)$")
        /** Plain text, optionally anchored: ^start, end$, ^whole$. */
        private val NAME_TEXT = Regex("^(\\^?)([A-Za-z0-9_]{1,16})(\\$?)$")

        fun compile(list: Iterable<String>?): NameRules {
            val rules = mutableListOf<Rule>()
            val errors = mutableListOf<Pair<String, String>>()
            val seen = HashSet<String>()
            for (raw in (list ?: emptyList()).take(MAX_RULES)) {
                val source = raw.trim()
                if (source.isEmpty() || source.startsWith("#") || !seen.add(source)) continue
                if (source.length > MAX_RULE_LENGTH) { errors += source to "longer than $MAX_RULE_LENGTH characters"; continue }
                val m = REGEX_FORM.find(source)
                if (m == null) {
                    // Plain text is searched for inside names, so anything that can't be in a name never matches.
                    val t = NAME_TEXT.matchEntire(source)
                    if (t == null) {
                        errors += source to if (source.startsWith("/")) "a pattern needs a closing slash: /tzi/i (or just tzi)"
                            else "can never match: names only have letters, numbers and _ (^ = starts with, $ = ends with)"
                        continue
                    }
                    val (start, text, end) = t.destructured
                    rules += Rule.Text(source, text.lowercase(Locale.ROOT), start.isNotEmpty(), end.isNotEmpty()); continue
                }
                val flags = m.groupValues[2]
                if (!flags.all { it in "imsu" }) { errors += source to "unsupported flag(s) \"$flags\" (use i, m, s, u)"; continue }
                val opts = buildSet {
                    if ('i' in flags) add(RegexOption.IGNORE_CASE)
                    if ('m' in flags) add(RegexOption.MULTILINE)
                    if ('s' in flags) add(RegexOption.DOT_MATCHES_ALL)
                }
                try {
                    rules += Rule.Pattern(source, Regex(m.groupValues[1], opts))
                } catch (e: Exception) {
                    errors += source to ("invalid regex: " + (e.message?.lineSequence()?.firstOrNull() ?: "?"))
                }
            }
            return NameRules(rules, errors)
        }
    }
}
