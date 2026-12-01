package gg.vossis.nickroller.mixins;

import gg.vossis.nickroller.Roller;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenBook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The roller's status line over Hypixel's nick book (only that book; other books are untouched). */
@Mixin(GuiScreenBook.class)
public abstract class GuiScreenBookMixin {
    @Inject(method = "drawScreen", at = @At("TAIL"))
    private void nickroller$rollerStatus(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        try {
            GuiScreen screen = (GuiScreen) (Object) this;
            Roller.drawOverlay(screen.width, screen.height);
        } catch (Throwable ignored) {
            // Never break the book over a status line.
        }
    }
}
