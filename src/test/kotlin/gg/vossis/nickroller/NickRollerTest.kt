package gg.vossis.nickroller

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NickRollerTest {
    @Test fun everyStyleMatchesItsOwnExamples() {
        for (s in NickStyles.STYLES) for (ex in s.examples) {
            assertTrue(s.test(ex), "${s.id} should match its example $ex")
        }
    }

    @Test fun wordsAndSegments() {
        assertTrue(NickWords.isWord("frost"))
        assertTrue(NickWords.isName("Ken"))
        assertEquals(listOf("fluffy", "kitty"), NickWords.segment("fluffykitty"))
        assertNull(NickWords.segment("xqzvbn"))
        assertEquals("raven", NickStyles.semiBase("Ravens"))
        assertEquals("glitch", NickStyles.semiBase("Glitching"))
    }

    @Test fun tellsSpotObviousNicks() {
        fun tells(n: String) = NickStyles.tellsOf(n).map { it.id }
        assertTrue("the" in tells("TheLegitPyro"))
        assertTrue("im_its" in tells("im_esme265"))
        assertTrue("leet" in tells("theluckysn4ke"))
        assertTrue("many_digits" in tells("Rory417"))
        assertTrue("full_name_year" in tells("teddycastro2006"))
        assertTrue(tells("Frost").isEmpty())
        // Choosing the Name + numbers style on purpose makes "ends in 3+ digits" fine.
        assertFalse("many_digits" in NickStyles.tellsOf("Rory417", listOf("name_num")).map { it.id })
    }

    @Test fun requirements() {
        val r = Requirements(listOf("og", "word_word"), emptyList())
        assertTrue(r.test("Frost").ok)
        assertTrue(r.test("Fluffy_Kitty").ok)
        assertFalse(r.test("Rory417").ok)
        assertFalse(r.test("TheLegitPyro").ok)
        assertFalse(Requirements(listOf("og"), emptyList(), noUnderscore = true).test("Nice_Night").ok)
        assertEquals("shorter than 6", Requirements(listOf("short"), emptyList(), minLength = 6).test("Cube").why)
        val rules = Requirements(emptyList(), listOf("frost", "/^[a-z]{4}$/i"))
        assertTrue(rules.test("Frosty_Cat").ok)
        assertTrue(rules.test("Mako").ok)
        assertFalse(rules.test("Glacier").ok)
        assertTrue(Requirements(emptyList(), emptyList()).empty)
        // Offensive names are skipped even with "Skip Obvious Nicks" off.
        assertFalse(Requirements(listOf("two_words"), emptyList(), avoidObvious = false).test("NaziCat").ok)
    }

    private val page = """{"text":"","extra":[
        {"text":"We've generated a random username for you:\n"},
        {"text":"Huxley_Saturn","bold":true},
        {"text":"\n\n"},
        {"text":"➤ USE NAME","color":"dark_green","clickEvent":{"action":"run_command","value":"/nick actuallyset Huxley_Saturn respawn"}},
        {"text":"\n"},
        {"text":"➤ TRY AGAIN","color":"red","clickEvent":{"action":"run_command","value":"/nick help setrandom"}},
        {"text":"\n\nOr enter a name to use."}]}"""

    @Test fun readsTheNickBook() {
        val p = NickBook.parse(listOf("""{"text":"Pick a rank"}""", page))!!
        assertEquals("Huxley_Saturn", p.name)
        assertEquals("/nick help setrandom", p.tryAgain)
        assertEquals("/nick actuallyset Huxley_Saturn respawn", p.useName)
    }

    @Test fun nameFromTextWhenUseNameIsMissing() {
        val noUse = page.replace("\"/nick actuallyset Huxley_Saturn respawn\"", "\"/nick help\"")
        assertEquals("Huxley_Saturn", NickBook.parse(listOf(noUse))!!.name)
    }

    @Test fun onlyNickCommandsAreEverRun() {
        val evil = page.replace("/nick help setrandom", "/pc hello everyone")
        assertNull(NickBook.parse(listOf(evil)))
        assertNull(NickBook.parse(listOf("""{"text":"Just a book"}""")))
        assertNull(NickBook.parse(listOf("not json")))
    }

    @Test fun onlyTheExactTwoNickBookCommandsAreAccepted() {
        // Another /nick sub-command behind TRY AGAIN isn't the nick book (it used to pass the "/nick " check).
        assertNull(NickBook.parse(listOf(page.replace("/nick help setrandom", "/nick reset"))))
        assertNull(NickBook.parse(listOf(page.replace("/nick help setrandom", "/nick actuallyset Evil respawn"))))
        assertNull(NickBook.parse(listOf(page.replace("/nick help setrandom", "/nick help setrandom extra"))))
        // A USE NAME that isn't exactly "/nick actuallyset <name> [respawn]" is never kept for auto-claim.
        val oddUse = NickBook.parse(listOf(page.replace("/nick actuallyset Huxley_Saturn respawn", "/nick actuallyset Huxley_Saturn now")))!!
        assertNull(oddUse.useName)
        assertEquals("Huxley_Saturn", oddUse.name) // still read from the book's text
        assertEquals("Abc_12", NickBook.nameFromCommand("/nick actuallyset Abc_12"))
        assertNull(NickBook.nameFromCommand("/nick actuallyset respawn Abc"))
    }

    @Test fun vowelStretchFromTheFriendsBot() {
        val r = Requirements(listOf("vowel_stretch"), emptyList())
        assertTrue(r.test("Cooool").ok)
        assertTrue(r.test("Sleeeepy").ok)
        assertFalse(r.test("Cool").ok)          // only two
        assertFalse(r.test("CoooL").ok)         // a second capital
        assertFalse(r.test("cooool").ok)        // not capitalised
        assertFalse(r.test("Shhhh").ok)         // not a vowel
        assertFalse(r.test("Cooool7").ok)       // letters only
    }

    @Test fun startsAndEndsWithRules() {
        val r = Requirements(emptyList(), listOf("^ice", "cat$", "^Zed$"))
        assertTrue(r.test("Icewolf").ok)
        assertFalse(r.test("Slice").ok)
        assertTrue(r.test("Lazy_Cat").ok)
        assertFalse(r.test("Catnip").ok)
        assertTrue(r.test("zed").ok)
        assertFalse(r.test("Zedd").ok)
        assertTrue(NameRules.compile(listOf("^")).errors.isNotEmpty())
        assertTrue(NameRules.compile(listOf("a b")).errors.isNotEmpty())
    }

    @Test fun rollingAgainOnAMatchRollsPastIt() {
        // Your 20:07 log: R on the Wild_Liam match gave "Match after 1 roll: Wild_Liam" again and again.
        assertTrue(Roller.rollsPast(Roller.State.MATCH, "Wild_Liam", "Wild_Liam"))
        // A different name on screen (you clicked TRY AGAIN yourself) is checked as normal.
        assertFalse(Roller.rollsPast(Roller.State.MATCH, "big_boss", "Wild_Liam"))
        // After a stop (no match), the name on screen didn't match anyway: check it as normal.
        assertFalse(Roller.rollsPast(Roller.State.STOPPED, "Wild_Liam", "Wild_Liam"))
        assertFalse(Roller.rollsPast(Roller.State.IDLE, "Wild_Liam", null))
    }

    @Test fun rollSpamIsRecognisedWithAChatStackingCounter() {
        assertTrue(Roller.isRollSpam("Generating a unique random name. Please wait..."))
        assertTrue(Roller.isRollSpam("§eGenerating a unique random name. Please wait... §7(31)"))
        assertFalse(Roller.isRollSpam("Generating a unique random name. Please wait... and also something else"))
        assertFalse(Roller.isRollSpam("[Nick Roller] Match after 31 rolls: Wild_Liam"))
    }

    @Test fun styleMenuLinesUpWithTheStylesAndItsExamplesMatch() {
        assertEquals(NickStyles.STYLES.size, StyleMenu.LABELS.size)
        for ((i, label) in StyleMenu.LABELS.withIndex()) {
            val style = NickStyles.STYLES[i]
            assertEquals(style.name, label.substringBefore(" · "), "menu entry $i")
            val example = label.substringAfter(" · ")
            assertTrue(style.test(example), "\"$label\": $example should be a ${style.name}")
            assertEquals(style.id, NickStyles.byLabel(label)?.id)
        }
        // Best first: every S-tier style comes before any lower tier.
        val ranks = NickStyles.STYLES.map { "SABC".indexOf(it.tier) }
        assertTrue(ranks.all { it >= 0 } && ranks.zipWithNext().all { (a, b) -> a <= b }, "styles out of tier order: $ranks")
        // On by default: S and A tiers.
        assertEquals(listOf("og", "stretched", "short", "vowel_stretch", "echo", "word_word", "two_words", "semi_og"), StyleMenu.idsOn(StyleMenu.defaults()))
    }

    @Test fun oldSolarSettingsCarryOver() {
        // A real 0.3 "Solar Nick Roller" settings file.
        val old = OldSettings.parse("""{"avoidObvious": true, "noUnderscore": false, "delayMax": 2200.0, "backOff": true,
            "minLength": 3.0, "sound": true, "hideSpam": true, "rules": "frost\n^ice", "delayMin": 1200.0, "maxRolls": 300.0,
            "noDigits": false, "styles": ["OG word (S)", "Stretched word (S)", "Short (S)", "Echo (A)", "Word_Word (A)", "TwoWords (A)", "Semi-OG (A)"],
            "autoClaim": false, "key": 2, "maxLength": 16.0}""")!!
        assertEquals(listOf("og", "stretched", "short", "echo", "word_word", "two_words", "semi_og"), StyleMenu.idsOn(old.styleOn()!!))
        assertEquals(2, old.int("key"))
        assertEquals(1200f, old.num("delayMin"))
        assertEquals("frost\n^ice", old.str("rules"))
        assertEquals(true, old.bool("backOff"))
        // Wrong types are skipped, not guessed; junk files are ignored.
        val odd = OldSettings.parse("""{"key": "R", "sound": 1, "styles": "OG word (S)", "maxRolls": "lots"}""")!!
        assertNull(odd.int("key")); assertNull(odd.bool("sound")); assertNull(odd.styleOn()); assertNull(odd.num("maxRolls"))
        assertNull(OldSettings.parse("not json"))
        assertNull(OldSettings.parse("[1, 2]"))
    }

    @Test fun phoneticSlursAreAlwaysSkipped() {
        val r = Requirements(emptyList(), listOf("nick", "nik"), avoidObvious = false)
        assertFalse(r.test("Nickherr").ok)
        assertFalse(r.test("xNikherrx").ok)
        assertTrue(r.test("NickHarper").ok)
        assertTrue(r.test("Snickers").ok)
    }
}
