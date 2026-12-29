package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.Modules;
import dev.pneumono.client.visual.FullbrightChanged;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.effect.MobEffects;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightTexture.class)
abstract class LightTextureMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow private boolean updateLightTexture;
	@Unique private final FullbrightChanged pneumono$changed = new FullbrightChanged();
	/** The raised ambient light, or 0 when the game's own is used. */
	@Unique private float pneumono$raised;
	@Unique private float pneumono$darkness;
	@Unique private final Vector3f pneumono$color = new Vector3f();

	/** The game asks for new light once per tick, and never while it is paused. */
	@Inject(method = "updateLightTexture", at = @At("HEAD"))
	private void pneumono$switchWhilePaused(float partialTicks, CallbackInfo info) {
		if (pneumono$changed.getAsBoolean()) updateLightTexture = true;
	}

	/** Raises the ambient light. */
	@ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;ambientLight()F"))
	private float pneumono$fullbright(float ambient) {
		pneumono$raised = 0;
		if (!Modules.FULLBRIGHT.on()) return ambient;
		// Night Vision already lights everything, and would undo the darkness taken off below.
		if (ambient == 0 && minecraft.player.hasEffect(MobEffects.DARKNESS) && minecraft.player.hasEffect(MobEffects.NIGHT_VISION)) return ambient;
		float level = Modules.FULLBRIGHT.strength.get().floatValue() / 100;
		if (level <= ambient) return ambient;
		if (ambient == 0) pneumono$raised = level;
		return level;
	}

	@ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LightTexture;calculateDarknessScale(Lnet/minecraft/world/entity/LivingEntity;FF)F"))
	private float pneumono$readDarkness(float darkness) {
		pneumono$darkness = darkness * minecraft.options.darknessEffectScale().get().floatValue();
		return darkness;
	}

	/**
	 * The lightmap shader only darkens for the Darkness effect where the ambient light is 0. This takes the same amount off
	 * the ambient color, which the shader multiplies by the ambient light.
	 */
	@ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putVec3(Lorg/joml/Vector3fc;)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 1))
	private Vector3fc pneumono$keepDarkness(Vector3fc color) {
		if (pneumono$raised == 0) return color;
		float less = pneumono$darkness / pneumono$raised;
		return pneumono$color.set(color).sub(less, less, less);
	}
}
