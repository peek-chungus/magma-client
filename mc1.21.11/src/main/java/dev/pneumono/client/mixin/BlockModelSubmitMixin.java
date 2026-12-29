package dev.pneumono.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pneumono.client.ItemFaces;
import dev.pneumono.client.platform.BlockFaces;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Function;

/** Fabric has its own way for item frames, and for mushrooms and pumpkins on mobs. This takes the game's way again for models that always look the same. */
@Mixin(value = SubmitNodeCollection.class, priority = 1100)
abstract class BlockModelSubmitMixin implements OrderedSubmitNodeCollector {
	@Dynamic("Fabric adds it, so this has to come after Fabric")
	@Inject(method = "submitBlockStateModel", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private void pneumono$plain(PoseStack poses, Function<ChunkSectionLayer, RenderType> types, BlockStateModel model, float r, float g, float b, int light, int overlay, int outline, BlockAndTintGetter level, BlockPos pos, BlockState block, CallbackInfo info) {
		if (!ItemFaces.on() || !BlockFaces.plain(model)) return;
		submitBlockModel(poses, types.apply(ItemBlockRenderTypes.getChunkRenderType(block)), model, r, g, b, light, overlay, outline);
		info.cancel();
	}
}
