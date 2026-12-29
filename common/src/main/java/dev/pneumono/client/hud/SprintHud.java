package dev.pneumono.client.hud;

import dev.pneumono.client.Modules;
import dev.pneumono.core.HudPosition.Anchor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.List;

/** Says when the sprint toggle keeps a key down. It belongs to that feature, which also has the switch for it. */
public final class SprintHud extends TextHud {
	public SprintHud() {
		super("sprint_status", "Sprint status", "Shows when the sprint toggle keeps you sprinting or sneaking", true, Anchor.START, Anchor.END, 4, -4, List.of("Sprint on"), "Too hungry", SprintHud::lines);
	}

	private static List<String> lines(Minecraft mc) {
		if (!Modules.SPRINT_TOGGLE.status.get()) return List.of();
		if (Modules.SPRINT_TOGGLE.toggles("key.sneak") && mc.options.keyShift.isDown()) return List.of("Sneak on");
		if (Modules.SPRINT_TOGGLE.toggles("key.sprint") && mc.options.keySprint.isDown()) return List.of(tooHungry(mc.player) ? "Too hungry" : "Sprint on");
		return List.of();
	}

	/** The game does not let a player sprint with three drumsticks or less. */
	private static boolean tooHungry(LocalPlayer player) {
		return player != null && !player.getFoodData().hasEnoughFood() && !player.getAbilities().mayfly && !player.isPassenger();
	}

	/** The editor has nothing to move while the toggle or its text is off. */
	@Override
	public void prepare(boolean editing) {
		super.prepare(editing && Modules.SPRINT_TOGGLE.on() && Modules.SPRINT_TOGGLE.status.get());
	}

	@Override
	public boolean hasTile() {
		return false;
	}
}
