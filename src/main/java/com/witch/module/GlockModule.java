package com.witch.module;

/** Troca o arco por um modelo 3D de pistola (Glock) feito de blocos. Vale na mao, no chao e no inventario. */
public class GlockModule extends Module {
	public static volatile boolean on;

	public GlockModule() {
		super("Glock 3D", Category.AVATAR);
	}

	@Override
	protected void onEnable() {
		on = true;
	}

	@Override
	protected void onDisable() {
		on = false;
	}

	/** Copia do item apontando para o modelo glock; o proprio item nao muda. null se nao se aplica. */
	public static net.minecraft.world.item.ItemStack swap(net.minecraft.world.item.ItemStack stack) {
		if (!on || stack == null || stack.isEmpty() || !stack.is(net.minecraft.world.item.Items.BOW)) return null;
		try {
			var c = stack.copy();
			c.set(net.minecraft.core.component.DataComponents.ITEM_MODEL,
					net.minecraft.resources.Identifier.fromNamespaceAndPath("witch", "glock"));
			return c;
		} catch (Throwable t) {
			return null;
		}
	}
}
