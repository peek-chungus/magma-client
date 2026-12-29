package dev.pneumono.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.render.TextureSetup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.render.GuiRenderer$Draw")
interface HudDrawAccessor {
	@Accessor("textureSetup")
	TextureSetup pneumono$textures();

	@Accessor("pipeline")
	RenderPipeline pneumono$pipeline();
}
