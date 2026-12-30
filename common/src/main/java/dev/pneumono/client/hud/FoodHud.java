package dev.pneumono.client.hud;

import dev.pneumono.core.HudPosition.Anchor;
import dev.pneumono.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** The player's own saturation, which the game keeps but does not show, and what a food gives. */
public final class FoodHud extends TextHud {
	public final Setting.Bool tooltip = add(new Setting.Bool("tooltip", "Also in item descriptions", true));

	/** The real value in a world that runs on this computer. Written by the server thread. */
	private static volatile float hosted = Float.NaN;
	/** The food in the hand comes and goes, and that must not move the saturation. So it goes where the box grows. */
	private boolean foodFirst;

	public FoodHud() {
		super("food", "Saturation", "Your saturation (hidden hunger, used up first) and what held food gives. It says \"up to\" where the server rarely sends it", false,
				Anchor.CENTER, Anchor.END, -210, -4, List.of("+8 food, +12.8 sat.", "Saturation 5"), "Saturation up to 12.8", null);
	}

	@Override
	public void placed(int room, boolean growsUp) {
		foodFirst = growsUp;
	}

	@Override
	List<String> content(Minecraft mc) {
		if (mc.player == null || !mc.gameMode.canHurtPlayer()) return List.of();
		FoodProperties held = food(mc.player.getMainHandItem());
		if (held == null) held = food(mc.player.getOffhandItem());
		List<String> lines = new ArrayList<>();
		String now = saturation(mc);
		if (now != null) lines.add(now);
		if (held != null) lines.add(foodFirst ? 0 : lines.size(), "+" + held.nutrition() + " food, +" + number(held.saturation()) + " sat.");
		return lines;
	}

	/**
	 * A server sends the value only when hearts or food change, or when it reaches zero. Until then it can only go down, except
	 * on peaceful, where it fills up unseen and there is nothing true to say.
	 */
	private static String saturation(Minecraft mc) {
		float sent = mc.player.getFoodData().getSaturationLevel();
		IntegratedServer host = mc.getSingleplayerServer();
		if (host != null) {
			UUID id = mc.player.getUUID();
			host.execute(() -> {
				ServerPlayer player = host.getPlayerList().getPlayer(id);
				if (player != null) hosted = player.getFoodData().getSaturationLevel();
			});
			return "Saturation " + number(Float.isNaN(hosted) ? sent : hosted);
		}
		if (mc.level.getDifficulty() == Difficulty.PEACEFUL) return null;
		return sent == 0 ? "Saturation 0" : "Saturation up to " + number(sent);
	}

	/** Adds a line to the description of a food. */
	public void describe(ItemStack stack, List<Component> lines) {
		if (!on() || !tooltip.get()) return;
		FoodProperties food = food(stack);
		if (food != null) lines.add(Component.literal("+" + food.nutrition() + " food, +" + number(food.saturation()) + " saturation").withColor(0xFFB36B));
	}

	/** What eating it gives, or null. A server can make an item with a food value that can't be eaten. */
	private static FoodProperties food(ItemStack stack) {
		return stack.has(DataComponents.CONSUMABLE) ? stack.get(DataComponents.FOOD) : null;
	}

	private static String number(float value) {
		String text = String.format(Locale.ROOT, "%.1f", value);
		return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
	}
}
