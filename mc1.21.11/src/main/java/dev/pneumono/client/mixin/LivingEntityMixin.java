package dev.pneumono.client.mixin;

import com.google.common.collect.ImmutableSet;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Dynamic;
import dev.pneumono.client.Modules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.schedule.Activity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Shadow
	protected abstract Brain.Provider<?> brainProvider();

	/**
	 * Mobs think on the server only. The client still taught each one what a villager or a piglin can do all day, hundreds of
	 * small objects that nothing here ever uses. That stopped the picture when the first ones came into view. Now they keep the
	 * same memory but learn nothing. Mobs from other mods may be different inside, and so is the warden, so those are left alone.
	 */
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;makeBrain(Lcom/mojang/serialization/Dynamic;)Lnet/minecraft/world/entity/ai/Brain;"))
	private Brain<?> pneumono$onlyMemory(LivingEntity mob, Dynamic<?> saved, Operation<Brain<?>> make) {
		if (!Modules.FEWER_FREEZES.on() || !mob.level().isClientSide() || mob instanceof Warden || !mob.getClass().getName().startsWith("net.minecraft.")) return make.call(mob, saved);
		Brain<?> brain = brainProvider().makeBrain(saved);
		if (!brain.isBrainDead()) {
			brain.setCoreActivities(ImmutableSet.of(Activity.CORE));
			brain.useDefaultActivity();
		}
		return brain;
	}
}
