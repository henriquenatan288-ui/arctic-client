package com.witch.module;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Potato Totem: o totem da imortalidade aparece como uma batata encantada (com brilho) na mao, no inventario e no
 * chao. So visual, no SEU cliente: o item continua sendo um totem e os outros jogadores veem o totem normal.
 */
public class PotatoTotemModule extends Module {
	public static volatile boolean on;

	public PotatoTotemModule() {
		super("Potato Totem", Category.AVATAR);
	}

	@Override
	protected void onEnable() {
		on = true;
	}

	@Override
	protected void onDisable() {
		on = false;
	}

	/** Copia do totem com o modelo da batata e o brilho de encantado; null se nao e um totem. */
	public static ItemStack swap(ItemStack stack) {
		if (!on || stack == null || stack.isEmpty()) return null;
		try {
			if (!"totem_of_undying".equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())) return null;
			ItemStack c = stack.copy();
			c.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("potato"));
			c.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
			return c;
		} catch (Throwable t) {
			return null;
		}
	}
}
