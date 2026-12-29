package dev.pneumono.client.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SurfaceSystem.class)
public interface SurfaceSystemAccess {
	@Accessor("defaultBlock")
	BlockState pneumono$rock();

	@Invoker("getSurfaceDepth")
	int pneumono$depth(int x, int z);

	@Invoker("getSurfaceSecondary")
	double pneumono$extraDepth(int x, int z);

	@Invoker("getBand")
	BlockState pneumono$band(int x, int y, int z);

	@Invoker("erodedBadlandsExtension")
	void pneumono$pillar(BlockColumn column, int x, int z, int top, LevelHeightAccessor heights);

	@Invoker("frozenOceanExtension")
	void pneumono$iceberg(int surface, Biome biome, BlockColumn column, BlockPos.MutableBlockPos pos, int x, int z, int top);
}
