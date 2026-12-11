package com.witch.module;

import com.witch.render.EspRenderer.Esp;
import com.witch.render.EspSource;
import com.witch.setting.ColorSetting;
import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;

import java.util.ArrayDeque;

/** Rastro de tracos de luz no chao atras de quem anda; somem aos poucos. Cosmetico. */
public class FootstepsModule extends Module implements EspSource {
	private final IntSetting life = add(new IntSetting("Duracao (s)", 1, 10, 4, ""));
	private final IntSetting size = add(new IntSetting("Tamanho", 1, 10, 5, ""));
	private final ColorSetting color = add(new ColorSetting("Cor", 7));

	private record Step(double x, double y, double z, double dx, double dz, long born) {}

	private final ArrayDeque<Step> steps = new ArrayDeque<>();
	private double lx, lz;
	private boolean has, side;

	public FootstepsModule() {
		super("Footsteps", Category.EFFECTS);
	}

	@Override
	protected void onDisable() {
		steps.clear();
		has = false;
	}

	@Override
	public void onTick() {
		var p = Minecraft.getInstance().player;
		if (p == null) return;
		long now = System.nanoTime();
		while (!steps.isEmpty() && (now - steps.peekFirst().born) / 1.0e9 > life.get()) steps.pollFirst();
		if (!has) { lx = p.getX(); lz = p.getZ(); has = true; return; }
		double mx = p.getX() - lx, mz = p.getZ() - lz;
		double d = Math.hypot(mx, mz);
		if (d < 0.55) return;
		if (p.onGround() && !p.isInWater()) {
			double nx = mx / d, nz = mz / d;
			side = !side;
			double off = side ? 0.12 : -0.12;
			steps.addLast(new Step(p.getX() - nz * off, p.getY() + 0.02, p.getZ() + nx * off, nx, nz, now));
			if (steps.size() > 60) steps.pollFirst();
		}
		lx = p.getX();
		lz = p.getZ();
	}

	@Override
	public boolean active() {
		return isEnabled() && !steps.isEmpty();
	}

	@Override
	public void collect(Esp esp) {
		long now = System.nanoTime();
		double len = 0.10 + size.get() * 0.04, hw = 0.035 + size.get() * 0.008;
		int argb = color.get();
		for (Step s : steps) {
			double age = (now - s.born) / 1.0e9 / life.get();
			if (age >= 1) continue;
			float f = (float) (1.0 - age);
			f = f * f * 0.9f;
			double px = -s.dz, pz = s.dx; // perpendicular
			double bx = s.x - s.dx * len, bz = s.z - s.dz * len;
			double fx = s.x + s.dx * len, fz = s.z + s.dz * len;
			esp.gradQuad(bx + px * hw * 0.3, s.y, bz + pz * hw * 0.3, fx + px * hw, s.y, fz + pz * hw,
					fx - px * hw, s.y, fz - pz * hw, bx - px * hw * 0.3, s.y, bz - pz * hw * 0.3, argb, f * 0.1f, f, f, f * 0.1f);
		}
	}
}
