package gg.vossis.nickroller

import net.minecraft.event.ClickEvent
import net.minecraft.util.IChatComponent
import org.slf4j.LoggerFactory
import java.util.Locale

/**
 * Reads Hypixel's "We've generated a random username for you" book: the rolled name and the commands
 * behind its USE NAME and TRY AGAIN links. Read from the book's own page data (what the server sent),
 * so there's no screen capture or text recognition involved, and it works at any GUI scale or pack.
 */
object NickBook {
    data class Page(val name: String, val tryAgain: String, val useName: String?)

    private val VALID = Regex("^[A-Za-z0-9_]{3,16}$")
    private val FROM_TEXT = Regex("random (?:user ?name|nick(?:name)?)[^:\\n]*:?\\s*([A-Za-z0-9_]{3,16})", RegexOption.IGNORE_CASE)

    /**
     * The only commands a book link may make us run. A server can put any command behind a link, so
     * anything else (even another /nick sub-command such as reset) is ignored and the book isn't
     * treated as the nick book. Matched against the whole command: no trailing text, no second line.
     */
    private val TRY_AGAIN_CMD = Regex("/nick (?:help )?setrandom", RegexOption.IGNORE_CASE)
    private val USE_NAME_CMD = Regex("/nick actuallyset ([A-Za-z0-9_]{3,16})(?: respawn)?", RegexOption.IGNORE_CASE)
    private val COLOR_CODE = Regex("§.")
    private val SPACE_RUN = Regex("[\\p{Cntrl}\\s]+")

    /** The rolled name page among [pages] (JSON text as the server sent it), or null if this isn't one. */
    fun parse(pages: List<String>): Page? {
        for (json in pages) {
            val component = component(json) ?: continue
            read(component)?.let { return it }
        }
        return null
    }

    fun read(page: IChatComponent): Page? {
        var tryAgain: String? = null
        var useName: String? = null
        var boldName: String? = null
        for (part in page) {
            val text = part.unformattedTextForChat ?: ""
            val upper = text.uppercase(Locale.ROOT)
            val click = part.chatStyle?.chatClickEvent
            if (click != null && click.action == ClickEvent.Action.RUN_COMMAND) {
                val cmd = click.value?.trim() ?: continue
                // Only ever Hypixel's own two nick-book commands: a book could carry anything.
                if ("TRY AGAIN" in upper && tryAgain == null) { if (TRY_AGAIN_CMD.matches(cmd)) tryAgain = cmd else rejected(cmd) }
                if ("USE NAME" in upper && useName == null) { if (USE_NAME_CMD.matches(cmd)) useName = cmd else rejected(cmd) }
            }
            if (boldName == null && part.chatStyle?.bold == true && VALID.matches(text.trim())) boldName = text.trim()
        }
        val retry = tryAgain ?: return null
        val name = useName?.let(::nameFromCommand) ?: FROM_TEXT.find(page.unformattedText ?: "")?.groupValues?.get(1) ?: boldName ?: return null
        return Page(name, retry, useName)
    }

    /** The first page's plain text, cleaned and short: for quoting a book that isn't the nick page. */
    fun text(pages: List<String>): String {
        val first = pages.firstOrNull() ?: return ""
        val c = component(first) ?: return ""
        return (c.unformattedText ?: "").replace(COLOR_CODE, "").replace(SPACE_RUN, " ").trim().take(90)
    }

    private val LOG = LoggerFactory.getLogger("NickRoller")
    private val loggedRejects = HashSet<String>()

    /**
     * A TRY AGAIN / USE NAME link we won't run. Logged once each (to latest.log, not chat), so if Hypixel
     * ever changes its commands the reason the roller stopped seeing the book is easy to find.
     */
    private fun rejected(cmd: String) {
        val shown = cmd.take(60).replace(SPACE_RUN, " ")
        if (loggedRejects.size < 10 && loggedRejects.add(shown)) LOG.warn("Nick book link not run (not one of Hypixel's nick-book commands): {}", shown)
    }

    /** A page's JSON as a chat component; null for anything malformed (including absurdly deep nesting). */
    private fun component(json: String): IChatComponent? =
        try { IChatComponent.Serializer.jsonToComponent(json) } catch (_: Exception) { null } catch (_: StackOverflowError) { null }

    /** "/nick actuallyset Xyz respawn" -> "Xyz"; null for anything that isn't exactly that command. */
    fun nameFromCommand(cmd: String): String? = USE_NAME_CMD.matchEntire(cmd.trim())?.groupValues?.get(1)
}
