package dev.pneumono.test.server;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.test.PlantOrder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Mushrooms only grow where the game thinks that it is dark. While a chunk gets its plants, that depends on how far the light thread
 * is with the next chunk, so no two worlds are the same. To compare two worlds, it is dark everywhere.
 */
@Mixin(WorldGenRegion.class)
abstract class PlantLightMixin {
	@ModifyReturnValue(method = "getLightEngine", at = @At("RETURN"))
	private LevelLightEngine pneumono$dark(LevelLightEngine light) {
		return PlantOrder.watching() ? LevelLightEngine.EMPTY : light;
	}
}
