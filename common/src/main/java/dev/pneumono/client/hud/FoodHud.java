package dev.pneumono.client.hud;

import dev.pneumono.core.HudPosition.Anchor;
import dev.pneumono.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/** The player's own saturation, which the game keeps but does not show, and what a food gives. */
public final class FoodHud extends TextHud {
	public final Setting.Bool tooltip = add(new Setting.Bool("tooltip", "Also in item descriptions", true));

	public FoodHud() {
		super("food", "Food", "Your saturation (the hidden hunger that is used up first), and what the food in your hand gives", false,
				Anchor.CENTER, Anchor.END, -210, -4, List.of("Saturation 5", "+8 food, +12.8 sat."), FoodHud::lines);
	}

	private static List<String> lines(Minecraft mc) {
		if (mc.player == null) return List.of();
		String now = "Saturation " + number(mc.player.getFoodData().getSaturationLevel());
		FoodProperties held = food(mc.player.getMainHandItem());
		if (held == null) held = food(mc.player.getOffhandItem());
		return held == null ? List.of(now) : List.of(now, "+" + held.nutrition() + " food, +" + number(held.saturation()) + " sat.");
	}

	/** Adds a line to the description of a food. */
	public void describe(ItemStack stack, List<Component> lines) {
		if (!on() || !tooltip.get()) return;
		FoodProperties food = food(stack);
		if (food != null) lines.add(Component.literal("+" + food.nutrition() + " food, +" + number(food.saturation()) + " saturation").withColor(0xFFB36B));
	}

	private static FoodProperties food(ItemStack stack) {
		return stack.get(DataComponents.FOOD);
	}

	private static String number(float value) {
		String text = String.format(Locale.ROOT, "%.1f", value);
		return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
	}
}
