package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.TickCache;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Looks up the light at a particle once per tick, because it only moves to another block then. */
@Mixin(Particle.class)
abstract class ParticleLightMixin {
	@Unique private int pneumono$light, pneumono$lightTick;

	@WrapMethod(method = "getLightCoords")
	private int pneumono$light(float partialTick, Operation<Integer> look) {
		if (!Modules.FAST_DRAWING.on()) return look.call(partialTick);
		if (pneumono$lightTick != TickCache.tick) {
			pneumono$light = look.call(partialTick);
			pneumono$lightTick = TickCache.tick;
		}
		return pneumono$light;
	}
}
