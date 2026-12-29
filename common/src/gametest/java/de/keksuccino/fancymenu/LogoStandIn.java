package de.keksuccino.fancymenu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.network.chat.Component;

/** Stands in for the widgets of FancyMenu that draw the game's logo, splash text and version. */
public final class LogoStandIn extends StringWidget {
	public LogoStandIn() {
		super(Component.literal("MINECRAFT"), Minecraft.getInstance().font);
	}
}
