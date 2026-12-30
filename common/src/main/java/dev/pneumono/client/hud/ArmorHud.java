package dev.pneumono.client.hud;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.HudPosition.Anchor;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public final class ArmorHud extends HudItem {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	/** So many of the slots are armor. The rest are the hands. */
	private static final int ARMOR = 4;
	private static final int WIDTH = 50;
	/** More room between the armor and the hands than between two pieces of armor. */
	private static final int HANDS_GAP = 6;
	private static final int TEXT_X = 20;
	private final List<ItemStack> items = new ArrayList<>();
	private final Label[] labels = new Label[SLOTS.length];
	private int width;
	private int worn;
	/** Hands get empty all the time, and that must not move the armor. So they go where the box grows. */
	private boolean handsFirst;
	/** True when the editor has nothing to show but the box's name. */
	private boolean nameOnly;

	public ArmorHud() {
		super("armor", "Armor", "Your armor and held items with the durability left", false, Anchor.CENTER, Anchor.END, 168, -4);
		for (int i = 0; i < labels.length; i++) labels[i] = new Label();
	}

	/** The text next to an item. It is only built again when the number changes, not for every frame. */
	private static final class Label {
		private int number = Integer.MIN_VALUE;
		private String text = "";
		private int width;

		/** Durability left, or for items that do not wear out, minus their count. */
		void set(int number) {
			if (number == this.number) return;
			this.number = number;
			text = number >= 0 ? Integer.toString(number) : number == -1 ? "" : "x" + -number;
			width = Minecraft.getInstance().font.width(text);
		}
	}

	@Override
	public void prepare(boolean editing) {
		items.clear();
		worn = 0;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			for (int i = 0; i < SLOTS.length; i++) {
				ItemStack stack = mc.player.getItemBySlot(SLOTS[i]);
				if (stack.isEmpty()) continue;
				items.add(stack);
				if (i < ARMOR) worn++;
			}
		}
		nameOnly = editing && items.isEmpty() && !Game.itemsReady();
		if (editing && items.isEmpty() && !nameOnly) {
			for (Item item : List.of(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS, Items.DIAMOND_SWORD, Items.SHIELD)) items.add(new ItemStack(item));
			worn = ARMOR;
		}
		width = items.isEmpty() && !nameOnly ? 0 : WIDTH;
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			labels[i].set(stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : -stack.getCount());
			width = Math.max(width, TEXT_X + labels[i].width + 3);
		}
	}

	@Override public int width() {
		return width;
	}

	@Override public int height() {
		return height(Math.max(1, items.size()), gap());
	}

	@Override public int fullWidth() {
		return Math.max(width, WIDTH);
	}

	@Override public int fullHeight() {
		return height(SLOTS.length, HANDS_GAP);
	}

	private static int height(int items, int gap) {
		return items * 17 + 1 + gap;
	}

	private int gap() {
		return worn > 0 && worn < items.size() ? HANDS_GAP : 0;
	}

	@Override
	public void placed(int room, boolean growsUp) {
		handsFirst = growsUp;
	}

	@Override
	public void draw(Draw draw) {
		if (nameOnly) draw.text(name, 4, 5, TEXT);
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			int y = 1 + 17 * (handsFirst ? (i + items.size() - worn) % items.size() : i);
			// Whichever of the two is lower.
			if (handsFirst == (i < worn)) y += gap();
			draw.item(stack, 1, y);
			if (labels[i].text.isEmpty()) continue;
			draw.text(labels[i].text, TEXT_X, y + 4, stack.isDamageableItem() ? 0xFF000000 | stack.getBarColor() : TEXT);
		}
	}
}
