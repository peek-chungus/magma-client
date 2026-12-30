package dev.pneumono.test;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Checks that an older drawing of a part of the land never takes the place of a newer one. Sodium has its own way of drawing it. */
final class LandOrder {
	private LandOrder() {}

	static void check(Minecraft mc) {
		if (FabricLoader.getInstance().isModLoaded("sodium")) return;
		// High above everything, so there is nothing else in that part.
		BlockPos pos = new BlockPos(mc.player.getBlockX(), 200, mc.player.getBlockZ());
		RenderSection section = mc.levelRenderer.viewArea().getRenderSectionAt(pos);
		// Which of two drawings the game takes first is down to chance, so one round says little.
		for (int round = 0; round < 12; round++) {
			draw(mc, section, pos, Blocks.GOLD_BLOCK);
			long newest = draw(mc, section, pos, Blocks.STONE);
			endOfFrame(mc);
			if (section.getSectionMesh().getCompileTaskStartTime() < newest) throw new AssertionError("a block that changed has its old look again, in round " + round);
		}
		draw(mc, section, pos, Blocks.GOLD_BLOCK);
		draw(mc, section, pos, Blocks.AIR);
		endOfFrame(mc);
		if (section.getSectionMesh() != CompiledSectionMesh.EMPTY) throw new AssertionError("a block that is gone is still there to see");
		draw(mc, section, pos, Blocks.GOLD_BLOCK);
		section.reset(); // The game does this when the player moves on and it needs the section for another place.
		endOfFrame(mc);
		if (section.getSectionMesh() != CompiledSectionMesh.UNCOMPILED) throw new AssertionError("a part of the land shows what was at its old place");
		mc.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 19, 512);
		Chunks.redraw();
	}

	/** Draws the part of the land around a block, but does not show it yet. Returns when it was asked for. */
	private static long draw(Minecraft mc, RenderSection section, BlockPos pos, Block block) {
		mc.level.setBlock(pos, block.defaultBlockState(), 19, 512);
		long now = Util.getNanos();
		section.compileSync(new RenderRegionCache().createRegion(mc.level, section.getSectionNode()));
		return now;
	}

	/** The game shows what is ready at the end of a frame. */
	private static void endOfFrame(Minecraft mc) {
		SectionRenderDispatcher drawings = mc.levelRenderer.sectionRenderDispatcher();
		drawings.lock();
		try {
			drawings.uploadTerrainBuffersToGpu();
		} finally {
			drawings.unlock();
		}
		RenderSystem.getDevice().createCommandEncoder().submit();
	}
}
