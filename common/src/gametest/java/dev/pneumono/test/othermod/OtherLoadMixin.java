package dev.pneumono.test.othermod;

import dev.pneumono.test.OtherMod;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value = Minecraft.class, priority = 999)
abstract class OtherLoadMixin {
	@ModifyConstant(method = "doWorldLoad", constant = @Constant(longValue = 500), require = 0)
	private long pneumono$otherDelay(long normal) {
		return OtherMod.closeDelay == 0 ? normal : OtherMod.closeDelay;
	}
}
