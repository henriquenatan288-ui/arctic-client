package com.witch.module;

/** Troca todas as espadas (madeira ate netherite) por uma karambit 3D (modelo de blocos). Vale na mao, no chao e no inventario. */
public class KnifeModule extends Module {
	public static volatile boolean on;
	public static KnifeModule instance;

	public KnifeModule() {
		super("Knife 3D", Category.AVATAR);
		instance = this;
	}

	@Override
	protected void onEnable() {
		on = true;
	}

	@Override
	protected void onDisable() {
		on = false;
	}

	/** Copia do item apontando para o modelo da faca; o proprio item nao muda. null se nao se aplica. */
	public static net.minecraft.world.item.ItemStack swap(net.minecraft.world.item.ItemStack stack) {
		if (!on || stack == null || stack.isEmpty()) return null;
		try {
			String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			switch (id) {
				case "wooden_sword", "stone_sword", "iron_sword", "golden_sword", "diamond_sword", "netherite_sword" -> { }
				default -> { return null; }
			}
			var c = stack.copy();
			c.set(net.minecraft.core.component.DataComponents.ITEM_MODEL,
					net.minecraft.resources.Identifier.fromNamespaceAndPath("witch", "karambit"));
			return c;
		} catch (Throwable t) {
			return null;
		}
	}
}
