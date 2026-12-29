package dev.pneumono.test;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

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
}
