package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import dev.pneumono.client.early.NextPlace;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.Portal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PortalProcessor.class)
abstract class PortalProcessorMixin {
	@Shadow @Final private Portal portal;
	@Shadow private boolean insidePortalThisTick;
	@Unique private NextPlace pneumono$nextPlace;

	@Inject(method = "processPortalTeleportation", at = @At("HEAD"))
	private void pneumono$getOtherEndReady(ServerLevel level, Entity entity, boolean allowed, CallbackInfoReturnable<Boolean> info) {
		if (insidePortalThisTick && allowed && portal instanceof NetherPortalBlock && entity instanceof ServerPlayer player && level.getServer() instanceof IntegratedServer && Modules.FAST_WORLD_LOAD.on()) {
			if (pneumono$nextPlace == null) pneumono$nextPlace = new NextPlace();
			pneumono$nextPlace.inPortal(level, player);
		}
	}
}
