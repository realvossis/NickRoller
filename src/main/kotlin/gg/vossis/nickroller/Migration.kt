package gg.vossis.nickroller

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/**
 * Up to 0.3 the mod was "Solar Nick Roller" and saved to config/solar-nickroller.json, with the chosen
 * styles as a list of labels. The first time this version runs, those settings are copied into
 * nickroller.json; the old file is left as it was.
 */
object Migration {
    const val OLD_FILE = "solar-nickroller.json"
    const val NEW_FILE = "nickroller.json"

    /** Old settings to import? Ask before the config loads: loading creates the new file. */
    fun pending(configDir: File): Boolean =
        !File(configDir, NEW_FILE).exists() && File(configDir, OLD_FILE).let { it.isFile && it.length() in 1..1_000_000 }

    /** Copies the old file's settings into [RollerConfig] and saves. False if the old file can't be read. */
    fun apply(configDir: File): Boolean {
        val old = OldSettings.parse(File(configDir, OLD_FILE).readText()) ?: return false
        with(RollerConfig) {
            old.int("key")?.let { key = it.coerceIn(0, 4) }
            old.bool("autoClaim")?.let { autoClaim = it }
            old.bool("sound")?.let { sound = it }
            old.bool("hideSpam")?.let { hideSpam = it }
            old.styleOn()?.let { styleOn = it }
            old.str("rules")?.let { rules = it.take(NameRules.MAX_RULES * (NameRules.MAX_RULE_LENGTH + 1)) }
            old.bool("avoidObvious")?.let { avoidObvious = it }
            old.num("minLength")?.let { minLength = it.coerceIn(3f, 16f) }
            old.num("maxLength")?.let { maxLength = it.coerceIn(3f, 16f) }
            old.bool("noDigits")?.let { noDigits = it }
            old.bool("noUnderscore")?.let { noUnderscore = it }
            old.num("delayMin")?.let { delayMin = it.coerceIn(700f, 6000f) }
            old.num("delayMax")?.let { delayMax = it.coerceIn(700f, 8000f) }
            old.num("maxRolls")?.let { maxRolls = it.coerceIn(10f, 1000f) }
            old.bool("backOff")?.let { backOff = it }
            save()
        }
        return true
    }
}

/** The old settings file, read defensively: a value of the wrong type is skipped, not guessed. */
class OldSettings private constructor(private val o: JsonObject) {
    private fun prim(k: String) = o.get(k)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
    fun bool(k: String): Boolean? = prim(k)?.takeIf { it.isBoolean }?.asBoolean
    fun num(k: String): Float? = prim(k)?.takeIf { it.isNumber }?.asFloat?.takeIf { it.isFinite() }
    fun int(k: String): Int? = num(k)?.toInt()
    fun str(k: String): String? = prim(k)?.takeIf { it.isString }?.asString

    /** 0.3 saved the checked styles as labels ("OG word (S)"); now they're switches in menu order. */
    fun styleOn(): BooleanArray? = o.get("styles")?.takeIf { it.isJsonArray }?.asJsonArray
        ?.mapNotNull { e: JsonElement -> e.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString }
        ?.let { StyleMenu.fromLabels(it) }

    companion object {
        @Suppress("DEPRECATION") // Minecraft 1.8.9 ships Gson 2.2.4, which only has the instance parser
        fun parse(json: String): OldSettings? = try {
            JsonParser().parse(json).takeIf { it.isJsonObject }?.asJsonObject?.let(::OldSettings)
        } catch (_: Exception) { null }
    }
}
