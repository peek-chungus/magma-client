package dev.pneumono.client.mixin;

import net.minecraft.world.level.levelgen.Aquifer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Aquifer.NoiseBasedAquifer.class)
public interface NoiseBasedAquiferAccess {
	/** Above this height there is nothing but air, or the sea. */
	@Accessor("skipSamplingAboveY") int pneumono$waterUpTo();
}
