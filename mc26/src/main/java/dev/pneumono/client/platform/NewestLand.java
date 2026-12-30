package dev.pneumono.client.platform;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.renderer.chunk.SectionMesh;

/** A part of the land that never shows an older drawing in place of a newer one. */
public interface NewestLand {
	/** Shows a drawing if it was asked for after the one on screen. Returns the one of the two that nobody needs any more. */
	SectionMesh pneumono$show(SectionMesh drawing, long asked, Operation<SectionMesh> show);
}
