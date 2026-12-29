package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.CompactVectorArray;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.pneumono.client.Modules;
import dev.pneumono.core.FarthestFirst;
import net.fabricmc.loader.api.FabricLoader;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Orders see-through surfaces with a faster sort that gives the same result. Sodium brings its own. */
@Mixin(MeshData.SortState.class)
abstract class QuadSortMixin {
	@Unique private static final boolean pneumono$SODIUM = FabricLoader.getInstance().isModLoaded("sodium");
	@Unique private static final Vector3f pneumono$EYE = new Vector3f();

	@WrapOperation(method = "buildSortedIndexBuffer", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexSorting;sort(Lcom/mojang/blaze3d/vertex/CompactVectorArray;)[I"), require = 0)
	private int[] pneumono$sort(VertexSorting sorting, CompactVectorArray centers, Operation<int[]> sort) {
		boolean depth = sorting == VertexSorting.ORTHOGRAPHIC_Z;
		if (pneumono$SODIUM || !Modules.FAST_DRAWING.on() || !depth && sorting != VertexSorting.DISTANCE_TO_ORIGIN) return sort.call(sorting, centers);
		int size = centers.size();
		int[] keys = FarthestFirst.keys(size);
		Vector3f center = new Vector3f();
		for (int i = 0; i < size; i++) {
			centers.get(i, center);
			keys[i] = FarthestFirst.key(depth ? -center.z() : pneumono$EYE.distanceSquared(center));
		}
		return FarthestFirst.sort(size);
	}
}
