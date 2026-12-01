package gg.vossis.nickroller

import gg.vossis.nickroller.mixins.GuiScreenBookAccessor
import net.minecraft.client.Minecraft
import net.minecraft.client.audio.PositionedSoundRecord
import net.minecraft.client.gui.GuiScreenBook
import net.minecraft.util.ChatComponentText
import net.minecraft.util.ResourceLocation
import org.lwjgl.input.Keyboard
import kotlin.random.Random

/**
 * The roller. You open Hypixel's random-name book yourself (/nick -> rank -> skin -> "Use a random
 * name") and press the roll key. It reads the rolled name, checks it against your styles and rules,
 * and runs the book's TRY AGAIN link until a name matches. On a match it stops with the book open:
 * picking USE NAME is your click, unless you turned on Auto Claim.
 *
 * Everything is read from the book's data, not the screen, so GUI scale, window size, resource packs
 * and the Unicode font make no difference to rolling. Only the status panel's layout depends on the
 * screen, and it shows as many lines as there's room for.
 *
 * When a new name doesn't come within 7 s (Hypixel limiting rolls) it backs off and tries again a few
 * times before giving up. It stops when the book is closed, the roll limit is reached, you leave the
 * world, or you press the key again.
 */
object Roller {
    enum class State { IDLE, WAITING, ROLLING, MATCH, STOPPED }

    private const val NEW_NAME_TIMEOUT_MS = 7_000L
    private const val MIN_DELAY_MS = 700L
    private const val MAX_BACKOFFS = 3
    private const val MAX_PAGES = 8

    var state = State.IDLE; private set
    var rolls = 0; private set
    var lastName: String? = null; private set
    var lastWhy: String = ""; private set
    private var matchHits: String = ""
    private var claimed = false
    private var stopReason: String = ""
    val history = ArrayDeque<Pair<String, Boolean>>()

    private var req: Requirements? = null
    /** TRY AGAIN's command from the last nick page (already checked by NickBook to be exactly Hypixel's). */
    private var tryAgainCmd: String? = null
    private var backoffs = 0
    private var nextAt = 0L
    private var deadline = 0L
    private var prevName: String? = null
    private var keyWasDown = false
    private var hintAt = 0L

    private val mc: Minecraft get() = Minecraft.getMinecraft()
    private val running get() = state == State.WAITING || state == State.ROLLING

    // ------------------------------------------------------------------ the book on screen

    private var cachedFor: Any? = null
    private var cachedPage: NickBook.Page? = null
    private var cachedText: String = ""

    /** The nick page on screen (parsed once per book), or null if no book / not Hypixel's nick book. */
    fun currentPage(): NickBook.Page? {
        val book = mc.currentScreen as? GuiScreenBook ?: return null
        val pages = (book as GuiScreenBookAccessor).`nickroller$pages`() ?: return null
        if (cachedFor !== pages) {
            // Hypixel's nick book is one page; a server-sent book can be anything, so only look at the first few.
            val raw = (0 until minOf(pages.tagCount(), MAX_PAGES)).map { pages.getStringTagAt(it) }
            // Clear the old result first, so a book that fails to parse never leaves the previous book's
            // name and TRY AGAIN link in place (and isn't re-parsed every frame).
            cachedPage = null; cachedText = ""
            cachedFor = pages
            cachedPage = NickBook.parse(raw)
            cachedText = NickBook.text(raw)
        }
        return cachedPage
    }

    private val bookOpen get() = mc.currentScreen is GuiScreenBook

    /** What a book that isn't the nick page says (Hypixel answers "too fast" and the like with a book). */
    private fun otherBookText(): String? = if (bookOpen && currentPage() == null) cachedText.takeIf { it.isNotBlank() } else null

    // ------------------------------------------------------------------ requirements (rebuilt only when settings change)

    private var reqKey: Any? = null
    private var reqCache: Requirements? = null

    fun requirements(): Requirements {
        val key = listOf(RollerConfig.styleOn.contentHashCode(), RollerConfig.rules, RollerConfig.minLength, RollerConfig.maxLength,
            RollerConfig.noDigits, RollerConfig.noUnderscore, RollerConfig.avoidObvious)
        reqCache?.let { if (key == reqKey) return it }
        return Requirements(
            StyleMenu.idsOn(RollerConfig.styleOn),
            RollerConfig.rules.lines(),
            RollerConfig.minLength.toInt(), RollerConfig.maxLength.toInt(),
            RollerConfig.noDigits, RollerConfig.noUnderscore, RollerConfig.avoidObvious,
        ).also { reqCache = it; reqKey = key }
    }

    // ------------------------------------------------------------------ rolling

    fun tick() {
        pollKey()
        if (!running) return
        if (mc.theWorld == null || mc.thePlayer == null) { stop("You left the world."); return }
        val page = currentPage()
        val now = System.currentTimeMillis()
        when (state) {
            State.WAITING -> {
                if (page == null) {
                    // Nothing sent yet, so a closed book is you closing it.
                    if (!bookOpen) { stop("The book was closed."); return }
                    // Hypixel swapped in another book ("slow down" and the like): wait it out if backing off.
                    if (!RollerConfig.backOff) { stop(otherBookText()?.let { "Hypixel said: $it" } ?: "The nick book went away."); return }
                } else if (page.name != lastName) {
                    // You rolled one yourself in the meantime: check that one too.
                    evaluate(page); return
                }
                if (now < nextAt) return
                val cmd = page?.tryAgain ?: tryAgainCmd ?: run { stop("Lost the book's TRY AGAIN link."); return }
                prevName = page?.name ?: lastName
                deadline = now + NEW_NAME_TIMEOUT_MS
                state = State.ROLLING
                // Exactly what clicking TRY AGAIN does: the book's link runs this command.
                mc.thePlayer.sendChatMessage(cmd)
            }
            State.ROLLING -> when {
                page != null && page.name != prevName -> { backoffs = 0; evaluate(page) }
                now > deadline -> limited(page)
            }
            else -> Unit
        }
    }

    /** TRY AGAIN didn't bring a new name in time: back off and retry, or give up. */
    private fun limited(page: NickBook.Page?) {
        // Never reopen a book you closed: only retry while a book is still up.
        if (!bookOpen) { stop("The book was closed."); return }
        if (RollerConfig.backOff && backoffs < MAX_BACKOFFS) {
            backoffs++
            val wait = nextDelay() shl backoffs // 2x, 4x, 8x the normal wait
            lastWhy = "Hypixel is limiting rolls, backing off ($backoffs/$MAX_BACKOFFS)"
            state = State.WAITING
            nextAt = System.currentTimeMillis() + wait
            return
        }
        stop(otherBookText()?.let { "Hypixel said: $it" }
            ?: if (page == null) "The book didn't come back. Hypixel may be limiting rolls; try a longer wait."
            else "TRY AGAIN didn't give a new name in time. Try a longer wait.")
    }

    fun toggle() {
        if (running) { stop("Stopped."); return }
        val page = currentPage()
        if (page == null) {
            val now = System.currentTimeMillis()
            if (now - hintAt > 4_000) { hintAt = now; say("§7Open Hypixel's random-name book first: §f/nick §7→ rank → skin → §fUse a random name§7.") }
            return
        }
        val r = requirements()
        if (r.empty) { say("§cPick at least one style or rule first (Right Shift → Nick Roller)."); return }
        r.ruleErrors.firstOrNull()?.let { (rule, why) -> say("§eSkipped rule \"${rule.take(30)}\": $why") }
        // Rolling again from a match: the name on screen is the one that just matched, so roll past it
        // straight away instead of matching it again (0.2.0 re-checked it: "Match after 1 roll" forever).
        val again = rollsPast(state, page.name, lastName)
        req = r
        rolls = 0
        backoffs = 0
        history.clear()
        stopReason = ""
        matchHits = ""
        claimed = false
        tryAgainCmd = page.tryAgain
        if (again) {
            state = State.WAITING
            nextAt = System.currentTimeMillis() + MIN_DELAY_MS
            lastWhy = "rolling past the last match"
        } else evaluate(page)
    }

    private fun evaluate(page: NickBook.Page) {
        val r = req ?: return
        rolls++
        lastName = page.name
        tryAgainCmd = page.tryAgain
        val v = r.test(page.name)
        history.addLast(page.name to v.ok)
        while (history.size > 12) history.removeFirst()
        if (v.ok) {
            state = State.MATCH
            matchHits = if (v.hits.isEmpty()) "your requirements" else v.hits.joinToString(", ")
            val use = page.useName?.takeIf { RollerConfig.autoClaim && mc.thePlayer != null }
            claimed = use != null
            if (use != null) {
                // The book's own USE NAME link (NickBook only accepts exactly "/nick actuallyset <name> [respawn]").
                mc.thePlayer.sendChatMessage(use)
                say("§aMatch after $rolls ${plural(rolls)}: §f${page.name} §7($matchHits). §aClaimed it.")
            } else {
                say("§aMatch after $rolls ${plural(rolls)}: §f${page.name} §7($matchHits). Click §aUSE NAME§7 to take it." +
                    if (RollerConfig.autoClaim) " §8(No USE NAME link to auto-claim.)" else "")
            }
            if (RollerConfig.sound) sound("random.levelup", 1.2f)
            return
        }
        lastWhy = v.why
        if (rolls >= RollerConfig.maxRolls.toInt()) { stop("No match in $rolls rolls."); return }
        state = State.WAITING
        nextAt = System.currentTimeMillis() + nextDelay()
    }

    /** A random wait between your shortest and longest wait (never under [MIN_DELAY_MS]). */
    private fun nextDelay(): Long {
        val lo = maxOf(MIN_DELAY_MS, RollerConfig.delayMin.toLong())
        val hi = maxOf(lo, RollerConfig.delayMax.toLong())
        return if (hi > lo) Random.nextLong(lo, hi + 1) else lo
    }

    private fun stop(why: String) {
        if (!running) return
        state = State.STOPPED
        stopReason = why.take(120)
        say("§e$stopReason §7($rolls ${plural(rolls)}${lastName?.let { ", last: §f$it" } ?: ""}§7)")
        if (RollerConfig.sound) sound("random.click", 0.8f)
    }

    /** Starting on [onScreen] rolls past it instead of checking it: it's the name that just matched. */
    internal fun rollsPast(state: State, onScreen: String, last: String?): Boolean = state == State.MATCH && onScreen == last

    /** True to hide this chat line: Hypixel's per-roll "Generating..." line while rolling. */
    fun hideChat(plain: String): Boolean = running && RollerConfig.hideSpam && isRollSpam(plain)

    /** Hypixel's per-roll line, with or without a chat-stacking mod's " (2)" counter. */
    internal fun isRollSpam(plain: String): Boolean = plain.length < 80 && ROLL_SPAM.matches(plain.replace(COLOR_CODE, "").trim())

    private val COLOR_CODE = Regex("§.")
    private val ROLL_SPAM = Regex("Generating a unique random name\\. Please wait\\.\\.\\.(?: \\(\\d{1,4}\\))?")

    private fun plural(n: Int) = if (n == 1) "roll" else "rolls"
    private fun sound(id: String, pitch: Float) = try { mc.soundHandler.playSound(PositionedSoundRecord.create(ResourceLocation(id), pitch)) } catch (_: Exception) {}

    private val KEYS = intArrayOf(Keyboard.KEY_R, Keyboard.KEY_N, Keyboard.KEY_G, Keyboard.KEY_J, Keyboard.KEY_K)
    fun keyName(): String = Keyboard.getKeyName(KEYS.getOrElse(RollerConfig.key) { Keyboard.KEY_R })

    /** The roll key, only while the nick book is open (or a roll is running): never while writing in a book and quill. */
    private fun pollKey() {
        val code = KEYS.getOrElse(RollerConfig.key) { Keyboard.KEY_R }
        val down = (running || currentPage() != null) && try { Keyboard.isKeyDown(code) } catch (_: Throwable) { false }
        if (down && !keyWasDown) toggle()
        keyWasDown = down
    }

    private fun say(msg: String) { mc.thePlayer?.addChatMessage(ChatComponentText("§8[§dNick Roller§8] §7$msg")) }

    // ------------------------------------------------------------------ status panel

    private var idleFor: String? = null
    private var idleVerdict: Requirements.Verdict? = null

    /** "1.4s" without String.format (this runs every frame). */
    private fun seconds(ms: Long): String { val t = (ms.coerceAtLeast(0) + 50) / 100; return "${t / 10}.${t % 10}s" }

    /** Status panel under the nick book (see GuiScreenBookMixin); width/height are the screen's GUI size. */
    @JvmStatic
    fun drawOverlay(width: Int, height: Int) {
        val page = currentPage() ?: return
        val fr = mc.fontRendererObj
        val k = keyName()
        val showResult = (state == State.MATCH && lastName == page.name) || state == State.STOPPED
        // Each state: its colour, the full lines, and one short line for screens with room for just one.
        class View(val accent: Int, val lines: List<String>, val short: String)
        val view = when {
            running -> View(0xBC8CFF, listOfNotNull(
                "§dRolling §f$rolls§8/${RollerConfig.maxRolls.toInt()}  §7last §f${lastName ?: page.name}",
                if (state == State.WAITING) "§8${lastWhy.ifEmpty { "no match" }} · next in ${seconds(nextAt - System.currentTimeMillis())} · $k stops"
                else "§8Waiting for Hypixel · $k stops",
                recent(),
            ), "§dRolling §f$rolls §8· §7last §f${lastName ?: page.name} §8· $k stops")
            showResult && state == State.MATCH && claimed -> View(0x56D364, listOfNotNull(
                "§aClaimed: §f§l${page.name}§r §7· $matchHits",
                "§7Auto Claim ran USE NAME for you · §8$k rolls again",
                recent(),
            ), "§aClaimed: §f§l${page.name}")
            showResult && state == State.MATCH -> View(0x56D364, listOfNotNull(
                "§aMatch: §f§l${page.name}§r §7· $matchHits",
                "§7Click §aUSE NAME§7 to take it · §8$k rolls again",
                recent(),
            ), "§aMatch: §f§l${page.name}§r §8· §7click §aUSE NAME")
            showResult -> View(0xFFB454, listOfNotNull(
                "§e$stopReason",
                "§7$rolls ${plural(rolls)} · §8$k rolls again",
                recent(),
            ), "§eStopped §8· §7$rolls ${plural(rolls)} §8· $k rolls again")
            else -> {
                if (idleFor != page.name) { idleFor = page.name; idleVerdict = requirements().test(page.name) }
                val v = idleVerdict!!
                View(0x8B909A, listOf(
                    "§7Press §f$k§7 to roll for a nick in your styles",
                    "§7This one: §f${page.name}§8 · " + if (v.ok) "§amatches" else "§8${v.why}",
                ), "§7Press §f$k§7 to roll §8· §f${page.name} " + if (v.ok) "§amatches" else "§8doesn't match")
            }
        }
        val accent = view.accent
        val lines = view.lines
        // Under the book's Done button: the book is 192 px tall from y=2 and Done sits at y=196 at every
        // GUI scale. Show as many lines as fit below that; with room for just one, the short version.
        val top = 4 + 192 + 24
        val room = height - top - 2
        val fitting = ((room - 8) / 10).coerceAtLeast(1)
        val shown = when {
            lines.size <= fitting -> lines
            fitting == 1 -> listOf(view.short)
            else -> lines.take(fitting)
        }.map { fr.trimStringToWidth(it, width - 28) }
        val w = shown.maxOf { fr.getStringWidth(it) } + 20
        val h = shown.size * 10 + 8
        val x = (width - w) / 2f
        val y = if (room >= h) top.toFloat() else (height - h - 1).toFloat()
        Panel.draw(x, y, w.toFloat(), h.toFloat(), accent)
        for ((i, line) in shown.withIndex()) fr.drawStringWithShadow(line, x + 12, y + 5 + i * 10, -1)
    }

    /** Dev self-test only: show the panel in a given state without rolling on a server. */
    internal fun preview(s: State) {
        history.clear()
        listOf("Rory417" to false, "TheLegitPyro" to false, "Lazy_Coyote2" to false, "Huxley_Saturn" to (s == State.MATCH)).forEach { history.addLast(it) }
        rolls = 23
        lastName = "Huxley_Saturn"
        lastWhy = "not one of your styles"
        matchHits = "Word_Word style"
        claimed = false
        stopReason = "TRY AGAIN didn't give a new name in time. Try a longer wait."
        nextAt = System.currentTimeMillis() + 1400
        state = s
    }

    /** The last few names, green when they matched. */
    private fun recent(): String? {
        if (history.size < 2) return null
        return "§8Recent: " + history.toList().dropLast(1).takeLast(5).asReversed().joinToString(" §8· ") { (n, ok) -> (if (ok) "§a" else "§7") + n }
    }
}
