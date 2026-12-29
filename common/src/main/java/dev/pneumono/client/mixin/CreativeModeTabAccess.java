package dev.pneumono.client.mixin;

import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CreativeModeTab.class)
public interface CreativeModeTabAccess {
	@Accessor("displayItemsGenerator")
	CreativeModeTab.DisplayItemsGenerator pneumono$items();
}
