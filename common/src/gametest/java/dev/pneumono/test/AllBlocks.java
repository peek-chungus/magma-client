package dev.pneumono.test;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Draws every block in the game like item frames, lit TNT and block displays, in the normal way and in ours. Every number must be the same. */
final class AllBlocks {
	/** A wall has 324 states, and they are all made of the same few parts. */
	private static final int STATES = 12;

	private AllBlocks() {}

	static void check(Minecraft mc) {
		Random random = new Random(11);
		List<BlockState> blocks = new ArrayList<>(Parts.frames());
		for (Block kind : BuiltInRegistries.BLOCK) {
			List<BlockState> states = kind.getStateDefinition().getPossibleStates();
			for (int i = 0; i < Math.min(STATES, states.size()); i++) blocks.add(states.get(states.size() <= STATES ? i : random.nextInt(states.size())));
		}
		AllItems.faces = AllItems.left = AllItems.slow = AllItems.onCard = 0;
		long start = System.nanoTime();
		for (BlockState block : blocks) {
			PoseStack pose = AllItems.pose(random);
			int light = AllItems.light(random), overlay = OverlayTexture.pack(random.nextInt(16), random.nextInt(16));
			boolean frame = random.nextInt(3) == 0;
			AllItems.compare(block + (frame ? " like an item frame" : ""), caught -> Parts.block(mc, block, frame, pose, light, overlay, caught));
		}
		Modules.FAST_DRAWING.enabled.reset();
		PneumonoClient.LOGGER.info("All blocks: {} of them have {} faces, {} left out, {} drawn in the slow way with the feature, {} for the graphics card, in {} ms", blocks.size(), AllItems.faces, AllItems.left, AllItems.slow, AllItems.onCard, (System.nanoTime() - start) / 1_000_000);
		if (!BackFaces.SHADERS && (AllItems.left < AllItems.faces / 4 || AllItems.slow > blocks.size() / 10)) throw new AssertionError("hardly any block is drawn in the new way");
		if (Kernel.possible() && AllItems.onCard < (AllItems.faces - AllItems.left) * 9 / 10) throw new AssertionError("hardly any block is left to the graphics card");
	}
}
