package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.mods.OtherMods;
import main.walksy.lib.core.network.ServerOptOuts;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.PlayPayloadHandler;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The library of Walksy's mods tells servers that it is there if one of them can be switched off by a server. With our packs that is only
 * Consumable Optimizer, so they hear of it only while our tile has that switched on. With more such mods it does what it always does.
 */
@Pseudo
@Mixin(targets = "main.walksy.lib.core.network.ServerControlNetworking", remap = false)
abstract class WalksyServersMixin {
	@Shadow @Final private ServerOptOuts optOuts;

	@WrapOperation(method = "register", at = @At(value = "INVOKE",
			target = "Lnet/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking;registerGlobalReceiver"))
	private <T extends CustomPacketPayload> boolean pneumono$onlyWhileOn(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler, Operation<Boolean> original) {
		if (PneumonoClient.BASELINE || !optOuts.all().stream().allMatch(row -> row.modId().equals("consumableoptimizer"))) return original.call(type, handler);
		OtherMods.FOOD.servers.add(type, handler);
		return true;
	}
}
