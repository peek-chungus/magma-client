package dev.pneumono.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderSystem.class)
public interface RenderSystemAccessor {
	@Invoker("pollEvents")
	static void pneumono$pollEvents() {
		throw new AssertionError();
	}
}
