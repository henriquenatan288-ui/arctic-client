package com.witch.render;

import com.witch.module.Module;
import com.witch.module.ModuleManager;
import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * Luz na mao (opcao simples): segurando um bloco que emite luz (tocha, lanterna, glowstone...), o ambiente todo
 * clareia um pouco, mais forte quanto maior a emissao do bloco. Vale pelo lightmap (LightTextureMixin), sem luz por
 * posicao. Liga so com o shader Clean ligado e a opcao "Luz na mao" dele em 1.
 */
public final class HeldLight {
	private static float boost;

	private HeldLight() {}

	/** Fator somado ao NightVisionFactor do lightmap (0 = sem efeito). */
	public static float boost() {
		return boost;
	}

	private static boolean enabled() {
		Module clean = ModuleManager.byName("Shaders: Clean");
		if (clean == null || !clean.isEnabled()) return false;
		for (var s : clean.settings()) {
			if (s instanceof IntSetting i && i.name.startsWith("Luz na mao")) return i.get() == 1;
		}
		return false;
	}

	private static int emission(ItemStack st) {
		if (st.isEmpty() || !(st.getItem() instanceof BlockItem bi)) return 0;
		return bi.getBlock().defaultBlockState().getLightEmission();
	}

	/** Chamado todo tick do cliente. Sobe e desce suave para nao dar "pulo" de brilho. */
	public static void update() {
		Minecraft mc = Minecraft.getInstance();
		float target = 0f;
		if (mc.player != null && mc.level != null && enabled()) {
			int e = Math.max(emission(mc.player.getMainHandItem()), emission(mc.player.getOffhandItem()));
			if (e > 0) target = 0.10f + e * 0.022f; // tocha (14) ~0.41, glowstone (15) ~0.43
		}
		boost += (target - boost) * 0.2f;
		if (Math.abs(boost - target) < 0.002f) boost = target;
	}
}
