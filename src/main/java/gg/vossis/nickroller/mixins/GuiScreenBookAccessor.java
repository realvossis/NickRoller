package gg.vossis.nickroller.mixins;

import net.minecraft.client.gui.GuiScreenBook;
import net.minecraft.nbt.NBTTagList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The open book's pages, as the server sent them (JSON text per page). */
@Mixin(GuiScreenBook.class)
public interface GuiScreenBookAccessor {
    @Accessor("bookPages")
    NBTTagList nickroller$pages();
}
