package dev.pneumono.client.platform;

import net.minecraft.client.renderer.block.model.BakedQuad;

import java.util.List;

/** A part of an item that is about to be drawn. */
public interface ItemShape {
	/** Draws the faces straight from this list, which must never change. */
	void pneumono$share(List<BakedQuad> faces);
}
