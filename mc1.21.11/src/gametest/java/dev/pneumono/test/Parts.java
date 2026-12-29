package dev.pneumono.test;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.state.GlyphRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.feature.BlockFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BlockStateDefinitions;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.EmptyBlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3x2f;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;

/** Faces of an item that the game draws together. */
record Parts(SubmitNodeStorage.ItemSubmit submit) {
	static BufferBuilder builder(ByteBufferBuilder memory, RenderType type) {
		return new BufferBuilder(memory, type.mode(), type.format());
	}

	/** Some faces get a color or glow by themselves, because hardly any item in the game does that. */
	static List<Parts> of(ItemStackRenderState item, PoseStack pose, int light, Random random) {
		SubmitNodeStorage storage = new SubmitNodeStorage();
		item.submit(pose, storage, light, OverlayTexture.pack(random.nextInt(16), random.nextInt(16)), 0);
		return storage.order(0).getItemSubmits().stream().map(s -> {
			List<BakedQuad> quads = s.quads().stream().map(q -> random.nextInt(4) > 0 ? q : new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(),
					q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), random.nextInt(5) - 1, q.direction(), q.sprite(), q.shade(), random.nextInt(16))).toList();
			return new Parts(new SubmitNodeStorage.ItemSubmit(s.pose(), s.displayContext(), s.lightCoords(), s.overlayCoords(), 0, random.ints(3).toArray(), quads, s.renderType(), s.foilType()));
		}).toList();
	}

	void draw(Caught to) {
		PoseStack pose = new PoseStack();
		pose.last().set(submit.pose());
		ItemRenderer.renderItem(submit.displayContext(), pose, to::get, submit.lightCoords(), submit.overlayCoords(), submit.tintLayers(), submit.quads(), submit.renderType(), submit.foilType());
	}

	/** The four looks of an item frame, which are no blocks. */
	static List<BlockState> frames() {
		return List.of(BlockStateDefinitions.getItemFrameFakeState(false, false), BlockStateDefinitions.getItemFrameFakeState(false, true),
				BlockStateDefinitions.getItemFrameFakeState(true, false), BlockStateDefinitions.getItemFrameFakeState(true, true));
	}

	/** Draws a block that is not part of the ground. */
	static void block(Minecraft mc, BlockState block, boolean frame, PoseStack pose, int light, int overlay, Caught to) {
		BlockRenderDispatcher blocks = mc.getBlockRenderer();
		if (!frame) {
			blocks.renderSingleBlock(block, pose, to::get, light, overlay);
			return;
		}
		SubmitNodeStorage storage = new SubmitNodeStorage();
		storage.submitBlockStateModel(pose, layer -> RenderTypes.entitySolidZOffsetForward(TextureAtlas.LOCATION_BLOCKS), blocks.getBlockModel(block), 0.3f, 0.7f, 1, light, overlay, 0, EmptyBlockAndTintGetter.INSTANCE, BlockPos.ZERO, block);
		new BlockFeatureRenderer().render(storage.order(0), new MultiBufferSource.BufferSource(null, new LinkedHashMap<>()) {
			@Override
			public VertexConsumer getBuffer(RenderType type) {
				return to.get(type);
			}
		}, blocks, null);
	}

	/** Writes a text like a name or a sign in the world. */
	static void write(Font font, FormattedCharSequence text, Letters.Look look, Caught to) {
		if (look.outline() == 0) font.drawInBatch(text, look.x(), look.y(), look.color(), look.shadow(), look.pose(), to::get, look.mode(), look.behind(), look.light());
		else font.drawInBatch8xOutline(text, look.x(), look.y(), look.color(), look.outline(), look.pose(), to::get, look.light());
	}

	/** Room for letters on the screen. */
	static BufferBuilder builder(ByteBufferBuilder memory, TextRenderable letter) {
		return new BufferBuilder(memory, letter.guiPipeline().getVertexFormatMode(), letter.guiPipeline().getVertexFormat());
	}

	static void onScreen(TextRenderable letter, Matrix3x2f place, VertexConsumer to) {
		new GlyphRenderState(place, letter, null).buildVertices(to);
	}
}
