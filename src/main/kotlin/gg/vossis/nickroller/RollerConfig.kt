package gg.vossis.nickroller

import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.annotations.Dropdown
import org.polyfrost.oneconfig.api.config.v1.annotations.Info
import org.polyfrost.oneconfig.api.config.v1.annotations.MultiSelectDropdown
import org.polyfrost.oneconfig.api.config.v1.annotations.Slider
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.config.v1.annotations.Text

/**
 * Right Shift -> Nick Roller. Three tabs: General (how to roll), Names (what to stop on), Speed.
 * Field names are what's saved in config/nickroller.json, so renaming one resets it for everyone.
 */
object RollerConfig : Config("nickroller.json", "/assets/nickroller/icon.png", "Nick Roller", Category.HYPIXEL) {
    private const val GENERAL = "General"
    private const val NAMES = "Names"
    private const val SPEED = "Speed"

    // ------------------------------------------------------------------ General

    @Info(title = "Open /nick → rank → skin → Use a random name, then press your roll key.", category = GENERAL, subcategory = "Rolling")
    var howTo: Nothing? = null

    @Dropdown(title = "Roll Key", description = "Starts and stops rolling in the nick book.", options = ["R", "N", "G", "J", "K"], category = GENERAL, subcategory = "Rolling")
    var key = 0

    @Switch(title = "Auto Claim", description = "Take a matching name for you. Off: you click USE NAME.", category = GENERAL, subcategory = "Rolling")
    var autoClaim = false

    @Switch(title = "Sound on Match", description = "Play a sound when a name matches.", category = GENERAL, subcategory = "Feedback")
    var sound = true

    @Switch(title = "Hide Roll Spam", description = "Hide Hypixel's \"Generating a unique random name\" lines.", category = GENERAL, subcategory = "Feedback")
    var hideSpam = true

    @Info(title = "Hypixel doesn't allow automating actions. Use at your own risk.", category = GENERAL, subcategory = "Feedback")
    var risk: Nothing? = null

    // ------------------------------------------------------------------ Names

    @MultiSelectDropdown(title = "Styles", description = "Stop on a name in any checked style. Best first.", category = NAMES, subcategory = "What to stop on",
        options = [StyleMenu.OG, StyleMenu.STRETCHED, StyleMenu.SHORT, StyleMenu.VOWEL, StyleMenu.ECHO, StyleMenu.WORD_WORD, StyleMenu.TWO_WORDS,
            StyleMenu.SEMI_OG, StyleMenu.WRAPPED, StyleMenu.SHORT_DIGIT, StyleMenu.XX, StyleMenu.NAME_YEAR, StyleMenu.NAME_NUM])
    var styleOn: BooleanArray = StyleMenu.defaults()

    @Text(title = "Your Rules", description = "One per line: frost (anywhere), ^ice (starts), cat$ (ends), /regex/i.",
        multiline = true, fullWidth = true, placeholder = "frost\n^ice\ncat$", category = NAMES, subcategory = "What to stop on")
    var rules = ""

    @Switch(title = "Skip Obvious Nicks", description = "Skip names like TheLegitPyro, im_esme265 or sn4ke.", category = NAMES, subcategory = "Filters")
    var avoidObvious = true

    @Slider(title = "Shortest Name", description = "3 = no limit.", min = 3f, max = 16f, step = 1f, category = NAMES, subcategory = "Filters")
    var minLength = 3f

    @Slider(title = "Longest Name", description = "16 = no limit.", min = 3f, max = 16f, step = 1f, category = NAMES, subcategory = "Filters")
    var maxLength = 16f

    @Switch(title = "No Digits", category = NAMES, subcategory = "Filters")
    var noDigits = false

    @Switch(title = "No Underscores", category = NAMES, subcategory = "Filters")
    var noUnderscore = false

    // ------------------------------------------------------------------ Speed

    @Slider(title = "Shortest Wait (ms)", description = "Between rolls. Too fast and Hypixel stops sending names.", min = 700f, max = 6000f, step = 50f, category = SPEED, subcategory = "Pace")
    var delayMin = 1200f

    @Slider(title = "Longest Wait (ms)", description = "Each wait is random, between the two.", min = 700f, max = 8000f, step = 50f, category = SPEED, subcategory = "Pace")
    var delayMax = 2200f

    @Slider(title = "Give Up After", description = "Stop after this many rolls.", min = 10f, max = 1000f, step = 10f, category = SPEED, subcategory = "Limits")
    var maxRolls = 300f

    @Switch(title = "Back Off When Limited", description = "If names stop coming, wait longer and retry (3 times).", category = SPEED, subcategory = "Limits")
    var backOff = true
}
