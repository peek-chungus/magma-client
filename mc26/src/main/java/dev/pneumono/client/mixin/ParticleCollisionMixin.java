package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.platform.EmptyAir;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Particles with only air around them cannot hit anything. Lithium does the same kind of thing on 1.21.11. */
@Mixin(Particle.class)
abstract class ParticleCollisionMixin {
	@WrapOperation(method = "move(DDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;collideBoundingBox(Lnet/minecraft/world/phys/shapes/CollisionContext;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/level/Level;Ljava/util/List;)Lnet/minecraft/world/phys/Vec3;"), require = 0)
	private Vec3 pneumono$air(CollisionContext source, Vec3 movement, AABB box, Level level, List<VoxelShape> others, Operation<Vec3> collide) {
		return EmptyAir.around(level, box, movement) ? movement : collide.call(source, movement, box, level, others);
	}
}
