package dev.pneumono.test;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;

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
}
