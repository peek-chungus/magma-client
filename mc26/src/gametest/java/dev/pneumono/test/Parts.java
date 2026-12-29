package dev.pneumono.test;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.test.mixin.BuildGroupAccess;
import dev.pneumono.test.mixin.FeatureRenderersAccess;
import net.fabricmc.fabric.api.client.renderer.v1.render.submit.ExtendedBlockModelSubmit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.feature.BlockModelFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRendererMap;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BlockStateDefinitions;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Faces of an item that the game draws together. */
public record Parts(ItemFeatureRenderer.Submit submit) {
	/** Where faces go instead of to the game's own buffers, while this is set. */
	public static Caught caught;

	static BufferBuilder builder(ByteBufferBuilder memory, RenderType type) {
		return new BufferBuilder(memory, type.primitiveTopology(), type.format());
	}

	/** Some faces get a color or glow by themselves, because hardly any item in the game does that. */
	static List<Parts> of(ItemStackRenderState item, PoseStack pose, int light, Random random) {
		SubmitNodeStorage storage = new SubmitNodeStorage();
		item.submit(pose, storage, light, OverlayTexture.pack(random.nextInt(16), random.nextInt(16)), 0);
		List<Parts> parts = new ArrayList<>();
		for (FeatureRenderPhase<?> phase : storage.order(0).allPhases()) {
			phase.sortInto((submit, ordered) -> {
				if (!(submit instanceof ItemFeatureRenderer.Submit s)) return;
				List<BakedQuad> quads = s.quads().stream().map(q -> random.nextInt(4) > 0 ? q : changed(q, random.nextInt(5) - 1, random.nextInt(16))).toList();
				parts.add(new Parts(new ItemFeatureRenderer.Submit(s.pose(), s.displayContext(), s.lightCoords(), s.overlayCoords(), 0, random.ints(3).toArray(), quads, s.foilType())));
			});
		}
		return parts;
	}

	private static BakedQuad changed(BakedQuad q, int tint, int glow) {
		BakedQuad.MaterialInfo m = q.materialInfo();
		return new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(), q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.direction(),
				new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), m.itemGlintRenderType(), m.itemGlintSpecialRenderType(), tint, m.shadeDirectionOverride(), glow));
	}

	void draw(Caught to) {
		caught = to;
		try {
			new ItemFeatureRenderer() {
				void draw() {
					buildGroup(null, List.of(submit));
				}
			}.draw();
		} finally {
			caught = null;
		}
	}

	/** The four looks of an item frame, which are no blocks. */
	static List<BlockState> frames() {
		return List.of(BlockStateDefinitions.getItemFrameFakeState(false, false), BlockStateDefinitions.getItemFrameFakeState(false, true),
				BlockStateDefinitions.getItemFrameFakeState(true, false), BlockStateDefinitions.getItemFrameFakeState(true, true));
	}

	/** Draws a block that is not part of the ground. */
	static void block(Minecraft mc, BlockState block, boolean frame, PoseStack pose, int light, int overlay, Caught to) {
		BlockModelRenderState state = new BlockModelRenderState();
		new BlockModelResolver(mc.getModelManager()).update(state, block, ItemFrameRenderer.BLOCK_DISPLAY_CONTEXT);
		SubmitNodeStorage storage = new SubmitNodeStorage();
		if (frame) state.submitWithZOffset(pose, storage, light, overlay, 0);
		else state.submit(pose, storage, light, overlay, 0);
		caught = to;
		try {
			for (FeatureRenderPhase<?> phase : storage.order(0).allPhases()) {
				phase.sortInto((submit, ordered) -> {
					if (submit instanceof BlockModelFeatureRenderer.Submit || submit instanceof ExtendedBlockModelSubmit) build(mc, submit);
				});
			}
		} finally {
			caught = null;
		}
	}

	@SuppressWarnings("unchecked")
	private static <S extends SubmitNode> void build(Minecraft mc, S submit) {
		FeatureRendererMap renderers = ((FeatureRenderersAccess) mc.gameRenderer.featureRenderDispatcher()).pneumono$renderers();
		((BuildGroupAccess<S>) renderers.getOrThrow((FeatureRendererType<S>) submit.featureType())).pneumono$build(null, List.of(submit));
	}

	/** Writes a text like a name or a sign in the world. */
	static void write(Font font, FormattedCharSequence text, Letters.Look look, Caught to) {
		caught = to;
		try {
			new TextFeatureRenderer() {
				void draw() {
					buildGroup(new FeatureFrameContext(null, font, null, null, null, null, null, null), List.of(new Submit(look.pose(), look.mode(), look.light(),
							new Content.Text(look.x(), look.y(), text, look.shadow(), look.color(), look.behind(), look.outline()))));
				}
			}.draw();
		} finally {
			caught = null;
		}
	}

	/** Room for letters on the screen. */
	static BufferBuilder builder(ByteBufferBuilder memory, TextRenderable letter) {
		RenderPipeline pipeline = letter.guiPipeline().pipeline();
		return new BufferBuilder(memory, pipeline.getPrimitiveTopology(), pipeline.getVertexFormatBinding(0));
	}

	static void onScreen(TextRenderable letter, Matrix3x2f place, VertexConsumer to) {
		new GlyphRenderState(place, letter, null).buildVertices(to);
	}
}
