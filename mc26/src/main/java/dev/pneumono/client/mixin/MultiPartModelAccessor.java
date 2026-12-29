package dev.pneumono.client.mixin;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.multipart.MultiPartModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(MultiPartModel.class)
public interface MultiPartModelAccessor {
	/** Null until the game has drawn it once. */
	@Accessor("models")
	List<BlockStateModel> pneumono$models();
}
