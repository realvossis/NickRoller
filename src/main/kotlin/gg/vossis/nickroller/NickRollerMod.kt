package gg.vossis.nickroller

import com.mojang.brigadier.arguments.StringArgumentType
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.util.ChatComponentText
import net.ornithemc.osl.entrypoints.api.ModInitializer
import org.polyfrost.oneconfig.api.commands.v1.CommandManager
import org.polyfrost.oneconfig.api.event.v1.EventManager
import org.polyfrost.oneconfig.api.event.v1.events.ChatEvent
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import org.slf4j.LoggerFactory

class NickRollerMod : ModInitializer {
    override fun init() {
        // Settings from when this was "Solar Nick Roller" (0.3 and older) come along once.
        val configDir = try { FabricLoader.getInstance().configDir.toFile() } catch (_: Throwable) { null }
        val importOld = configDir != null && Migration.pending(configDir)
        RollerConfig.preload()
        if (importOld) try {
            if (Migration.apply(configDir!!)) LOG.info("Imported settings from {}", Migration.OLD_FILE)
        } catch (t: Throwable) { LOG.warn("Couldn't import settings from {}", Migration.OLD_FILE, t) }
        EventManager.register(TickEvent.End::class.java) { _ ->
            try { Roller.tick(); SelfTest.tick() } catch (t: Throwable) { if (errors++ < 3) LOG.error("Nick Roller tick failed", t) }
        }
        EventManager.register(ChatEvent.Receive::class.java) { e ->
            try { if (Roller.hideChat(e.fullyUnformattedMessage ?: "")) e.cancelled = true } catch (_: Throwable) {}
        }
        try {
            CommandManager.register(CommandManager.literal("nickroll")
                .executes { say("§7Open §f/nick §7→ rank → skin → §fUse a random name§7, then press §f${Roller.keyName()}§7. " +
                    "§f/nickroll check <name>§7, §f/nickroll add|remove <rule>§7, §f/nickroll rules§7."); 1 }
                // Would the roller stop on this name, and why (not)?
                .then(CommandManager.literal("check").then(CommandManager.argument("name", StringArgumentType.word()).executes { ctx ->
                    val name = StringArgumentType.getString(ctx, "name").take(16)
                    val v = Roller.requirements().test(name)
                    val styles = NickStyles.stylesOf(name).joinToString(", ") { it.name }.ifEmpty { "none" }
                    say(if (v.ok) "§a$name would stop the roller §7(${v.hits.joinToString(", ").ifEmpty { "your requirements" }})" else "§c$name would be skipped §7(${v.why})")
                    say("§8Styles it has: $styles")
                    1
                }))
                .then(CommandManager.literal("rules").executes { onGame { listRules() }; 1 })
                .then(CommandManager.literal("add").then(CommandManager.argument("rule", StringArgumentType.greedyString()).executes { ctx ->
                    val rule = StringArgumentType.getString(ctx, "rule"); onGame { addRule(rule) }; 1
                }))
                .then(CommandManager.literal("remove").then(CommandManager.argument("rule", StringArgumentType.greedyString()).executes { ctx ->
                    val rule = StringArgumentType.getString(ctx, "rule"); onGame { removeRule(rule) }; 1
                })))
        } catch (t: Throwable) { LOG.error("Couldn't register /nickroll", t) }
        LOG.info("Nick Roller ready")
    }

    companion object {
        val LOG = LoggerFactory.getLogger("NickRoller")
        private var errors = 0
        fun say(msg: String) = onGame { Minecraft.getMinecraft().thePlayer?.addChatMessage(ChatComponentText("§8[§dNick Roller§8] $msg")) }
        private fun onGame(block: () -> Unit) { Minecraft.getMinecraft().addScheduledTask { block() } }

        private fun ruleLines() = RollerConfig.rules.lines().map { it.trim() }.filter { it.isNotEmpty() }

        private fun listRules() {
            val rules = ruleLines()
            if (rules.isEmpty()) { say("§7No rules yet. §f/nickroll add frost§7 (anywhere), §f^ice§7 (starts with), §fcat\$§7 (ends with), §f/regex/i§7."); return }
            say("§7${rules.size} rule${if (rules.size == 1) "" else "s"}:")
            for (r in rules.take(20)) say("§8- §f$r")
            if (rules.size > 20) say("§8...and ${rules.size - 20} more (Right Shift → Nick Roller).")
        }

        private fun addRule(raw: String) {
            val rule = raw.trim()
            val rules = ruleLines()
            if (rule.isEmpty()) return
            if (rule in rules) { say("§7Already a rule: §f$rule"); return }
            if (rules.size >= NameRules.MAX_RULES) { say("§cYou already have ${NameRules.MAX_RULES} rules."); return }
            // Check it the same way rolling will, so a typo is caught now and not mid-roll.
            NameRules.compile(listOf(rule)).errors.firstOrNull()?.let { (_, why) -> say("§cNot added: $why"); return }
            RollerConfig.rules = (rules + rule).joinToString("\n")
            RollerConfig.save()
            say("§aAdded rule §f$rule §7(${rules.size + 1} total).")
        }

        private fun removeRule(raw: String) {
            val rule = raw.trim()
            val rules = ruleLines()
            if (rule !in rules) { say("§7No rule §f$rule§7. §f/nickroll rules §7lists them."); return }
            RollerConfig.rules = (rules - rule).joinToString("\n")
            RollerConfig.save()
            say("§aRemoved rule §f$rule §7(${rules.size - 1} left).")
        }
    }
}
