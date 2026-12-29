package dev.pneumono.client.mixin;

import net.minecraft.client.gui.components.debug.DebugFact;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets a fact of the F3 screen have a text that is finished already. */
@Mixin(DebugFact.class)
interface DebugFactAccess {
	@Mutable
	@Accessor("component")
	void pneumono$text(MutableComponent text);
}
