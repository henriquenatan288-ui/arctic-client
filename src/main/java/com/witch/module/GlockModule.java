package com.witch.module;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Troca o arco por uma pistola 3D (Glock) e, ao soltar o arco, faz o disparo: som proprio (glock_shot.ogg)
 * e clarao de cano com faiscas e fumaca. Vale na mao, no chao e no inventario.
 */
public class GlockModule extends Module {
	public static volatile boolean on;

	private boolean wasDrawing;
	private int lastTicks;

	public GlockModule() {
		super("Glock 3D", Category.AVATAR);
	}

	@Override
	protected void onEnable() {
		on = true;
		wasDrawing = false;
		lastTicks = 0;
	}

	@Override
	protected void onDisable() {
		on = false;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null || mc.level == null) { wasDrawing = false; return; }
		boolean drawing = p.isUsingItem() && p.getUseItem().is(Items.BOW);
		int ticks = drawing ? p.getTicksUsingItem() : 0;
		// soltou o arco depois de puxar o minimo: o arco atira, a Glock faz o disparo
		if (wasDrawing && !drawing && lastTicks >= 3 && p.getMainHandItem().is(Items.BOW)) shoot(mc);
		wasDrawing = drawing;
		lastTicks = drawing ? ticks : 0;
	}

	private static void shoot(Minecraft mc) {
		var p = mc.player;
		Sfx.play("glock_shot", 0.96f + p.getRandom().nextFloat() * 0.08f, 0.9f);
		Vec3 look = p.getViewVector(1f).normalize();
		Vec3 right = look.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 m = p.getEyePosition(1f).add(look.scale(0.95)).add(right.scale(0.22)).add(0, -0.16, 0);
		var lv = mc.level;
		var r = p.getRandom();
		for (int i = 0; i < 3; i++) {
			lv.addParticle(ParticleTypes.FLAME, m.x, m.y, m.z, look.x * 0.12 + (r.nextDouble() - 0.5) * 0.03, look.y * 0.12 + (r.nextDouble() - 0.5) * 0.03, look.z * 0.12 + (r.nextDouble() - 0.5) * 0.03);
		}
		for (int i = 0; i < 6; i++) {
			lv.addParticle(ParticleTypes.ELECTRIC_SPARK, m.x, m.y, m.z, look.x * 0.35 + (r.nextDouble() - 0.5) * 0.25, look.y * 0.35 + (r.nextDouble() - 0.5) * 0.25, look.z * 0.35 + (r.nextDouble() - 0.5) * 0.25);
		}
		for (int i = 0; i < 4; i++) {
			lv.addParticle(ParticleTypes.SMOKE, m.x, m.y, m.z, look.x * 0.05 + (r.nextDouble() - 0.5) * 0.04, 0.02 + r.nextDouble() * 0.03, look.z * 0.05 + (r.nextDouble() - 0.5) * 0.04);
		}
	}

	/** Copia do item apontando para o modelo glock; o proprio item nao muda. null se nao se aplica. */
	public static net.minecraft.world.item.ItemStack swap(net.minecraft.world.item.ItemStack stack) {
		if (!on || stack == null || stack.isEmpty() || !stack.is(Items.BOW)) return null;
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
