package gg.vossis.nickroller

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiMainMenu
import net.minecraft.client.gui.GuiScreenBook
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.nbt.NBTTagList
import net.minecraft.nbt.NBTTagString
import net.minecraft.util.ScreenShotHelper
import net.minecraft.world.WorldSettings
import net.minecraft.world.WorldType
import org.polyfrost.oneconfig.utils.v1.dsl.openUI

/**
 * Dev-only check (`gradlew runClient -PselfTest`): opens a test world, shows a copy of Hypixel's
 * random-name book, checks the roller reads it, saves a screenshot to run/screenshots and quits.
 * Does nothing in a normal game.
 */
object SelfTest {
    val enabled = System.getProperty("nickroller.selftest") == "true"
    private var stage = 0
    private var wait = 0

    private val SHOTS = listOf(1, 2, 3, 0).flatMap { s -> listOf(Roller.State.IDLE, Roller.State.WAITING, Roller.State.MATCH).map { s to it } }

    private const val PAGE ="""{"text":"","extra":[{"text":"We've generated a random username for you:\n"},{"text":"Huxley_Saturn","bold":true},{"text":"\n\n"},{"text":"➤ USE NAME","color":"dark_green","clickEvent":{"action":"run_command","value":"/nick actuallyset Huxley_Saturn respawn"}},{"text":"\n"},{"text":"➤ TRY AGAIN","color":"red","clickEvent":{"action":"run_command","value":"/nick help setrandom"}},{"text":"\n\nOr enter a name to use."}]}"""

    fun tick() {
        if (!enabled) return
        val mc = Minecraft.getMinecraft()
        if (wait > 0) { wait--; return }
        when (stage) {
            0 -> if (mc.currentScreen is GuiMainMenu) {
                mc.gameSettings.pauseOnLostFocus = false
                mc.launchIntegratedServer("nickroller-selftest", "Nick Roller Test", WorldSettings(0L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT))
                stage = 1
            }
            1 -> if (mc.thePlayer != null && mc.currentScreen == null) { stage = 2; wait = 40 }
            2 -> {
                val book = ItemStack(Items.written_book)
                book.tagCompound = NBTTagCompound().apply {
                    setString("title", "Nick"); setString("author", "Hypixel")
                    setTag("pages", NBTTagList().apply { appendTag(NBTTagString(PAGE)) })
                }
                mc.displayGuiScreen(GuiScreenBook(mc.thePlayer, book, false))
                stage = 3; wait = 20
            }
            3 -> {
                val page = Roller.currentPage()
                NickRollerMod.LOG.info("[selftest] book read: name=${page?.name} tryAgain=${page?.tryAgain} verdict=${page?.let { Roller.requirements().test(it.name) }}")
                stage = 10
            }
            // Every GUI scale (Small, Normal, Large, Auto) x the panel's states. Rolling itself never
            // touches the screen; this checks the panel fits and stays readable everywhere.
            in 10 until 10 + SHOTS.size * 2 -> {
                val i = (stage - 10) / 2
                val (scale, state) = SHOTS[i]
                if ((stage - 10) % 2 == 0) {
                    mc.gameSettings.guiScale = scale
                    val sr = net.minecraft.client.gui.ScaledResolution(mc)
                    mc.currentScreen?.setWorldAndResolution(mc, sr.scaledWidth, sr.scaledHeight)
                    Roller.preview(state)
                    wait = 4
                } else {
                    val size = "${mc.displayWidth}x${mc.displayHeight}"
                    ScreenShotHelper.saveScreenshot(mc.mcDataDir, "nickroller-$size-scale${if (scale == 0) "auto" else scale}-${state.name.lowercase()}.png", mc.displayWidth, mc.displayHeight, mc.framebuffer)
                }
                stage++
            }
            // The settings page as you'd see it (Right Shift → Nick Roller).
            10 + SHOTS.size * 2 -> { mc.displayGuiScreen(null); Roller.preview(Roller.State.IDLE); RollerConfig.openUI(); stage++; wait = 60 }
            11 + SHOTS.size * 2 -> {
                ScreenShotHelper.saveScreenshot(mc.mcDataDir, "nickroller-${mc.displayWidth}x${mc.displayHeight}-settings.png", mc.displayWidth, mc.displayHeight, mc.framebuffer)
                stage++
            }
            12 + SHOTS.size * 2 -> { NickRollerMod.LOG.info("[selftest] done"); mc.shutdown(); stage = 999 }
        }
    }
}
