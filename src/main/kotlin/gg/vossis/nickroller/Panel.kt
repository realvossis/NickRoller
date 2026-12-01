package gg.vossis.nickroller

import net.minecraft.client.renderer.GlStateManager
import net.minecraft.client.renderer.Tessellator
import net.minecraft.client.renderer.vertex.DefaultVertexFormats
import kotlin.math.cos
import kotlin.math.sin

/** The status panel's look: a dark rounded panel with a faint edge and a coloured state marker on the left. */
object Panel {
    fun draw(x: Float, y: Float, w: Float, h: Float, accent: Int) {
        GlStateManager.disableDepth()
        rounded(x - 0.5f, y - 0.5f, w + 1f, h + 1f, 4.5f, 0x1AFFFFFF)           // faint light edge
        rounded(x, y, w, h, 4f, 0xE00F1115.toInt())                          // body
        rounded(x + 4f, y + 4f, 2f, h - 8f, 1f, (0xFF shl 24) or accent)     // state marker
        GlStateManager.enableDepth()
        GlStateManager.color(1f, 1f, 1f, 1f)
    }

    /** Filled rounded rectangle (triangle fan, counter-clockwise like vanilla's quads). */
    private fun rounded(x: Float, y: Float, w: Float, h: Float, radius: Float, argb: Int) {
        if (w <= 0 || h <= 0) return
        val r = radius.coerceAtMost(minOf(w, h) / 2)
        GlStateManager.enableBlend()
        GlStateManager.disableTexture2D()
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0)
        GlStateManager.color(((argb shr 16) and 0xFF) / 255f, ((argb shr 8) and 0xFF) / 255f, (argb and 0xFF) / 255f, (argb ushr 24) / 255f)
        val t = Tessellator.getInstance()
        val wr = t.worldRenderer
        wr.begin(6, DefaultVertexFormats.POSITION)
        wr.pos((x + w / 2).toDouble(), (y + h / 2).toDouble(), 0.0).endVertex()
        val steps = 6
        fun arc(cx: Float, cy: Float, fromDeg: Int) {
            for (i in 0..steps) {
                val a = Math.toRadians(fromDeg - 90.0 * i / steps)
                wr.pos(cx + cos(a) * r, cy + sin(a) * r, 0.0).endVertex()
            }
        }
        arc(x + w - r, y + r, 360)
        arc(x + r, y + r, 270)
        arc(x + r, y + h - r, 180)
        arc(x + w - r, y + h - r, 90)
        wr.pos((x + w).toDouble(), (y + r).toDouble(), 0.0).endVertex()
        t.draw()
        GlStateManager.enableTexture2D()
        GlStateManager.disableBlend()
    }
}
