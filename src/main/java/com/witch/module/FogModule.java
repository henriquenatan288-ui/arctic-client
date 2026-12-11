package com.witch.module;

import com.witch.setting.ColorSetting;
import com.witch.setting.IntSetting;

/** Neblina: aproxima o fim da visao e puxa a cor da nevoa. So a nevoa de distancia (agua e lava ficam como estao). */
public class FogModule extends Module {
	private static FogModule instance;

	private final IntSetting density = add(new IntSetting("Density", 0, 100, 35, "%"));
	private final ColorSetting color = add(new ColorSetting("Color", 0));
	private final IntSetting tint = add(new IntSetting("Tint", 0, 100, 40, "%"));

	public FogModule() {
		super("Fog", Category.VISUALS);
		instance = this;
	}

	/** Mistura a cor da nevoa com a cor escolhida (in-place).  */
	public static void tint(org.joml.Vector4f col) {
		if (instance == null || !instance.isEnabled() || col == null) return;
		float t = instance.tint.get() / 100f;
		if (t <= 0f) return;
		int c = instance.color.get();
		col.x = col.x * (1f - t) + ((c >> 16) & 0xFF) / 255f * t;
		col.y = col.y * (1f - t) + ((c >> 8) & 0xFF) / 255f * t;
		col.z = col.z * (1f - t) + (c & 0xFF) / 255f * t;
	}

	/** Densidade: encurta a nevoa de distancia (0% = igual ao jogo, 100% = bem perto, minimo de 12 blocos). */
	public static float scaleDistance(float v) {
		if (instance == null || !instance.isEnabled()) return v;
		float d = instance.density.get() / 100f;
		if (d <= 0f) return v;
		return Math.max(Math.min(v, 12f), v * (1f - 0.9f * d));
	}
}
