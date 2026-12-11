package com.witch.module;

import com.witch.gui.Hud;
import com.witch.gui.RenderUtil;
import com.witch.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Lista dos modulos ligados no canto superior direito: pilulas alinhadas a direita com uma barrinha de cor, mais largas em cima. */
public class ModuleListModule extends Module {
	private static ModuleListModule instance;

	public ModuleListModule() {
		super("Module List", Category.HUD);
		instance = this;
	}

	public static void drawHud(GuiGraphics g) {
		if (instance == null || !instance.isEnabled()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		List<String> names = new ArrayList<>();
		for (Module m : ModuleManager.all()) {
			if (m == instance || !m.isEnabled() || m instanceof WatermarkModule || m instanceof GuiSettingsModule) continue;
			names.add(m.name);
		}
		if (names.isEmpty()) return;
		names.sort((a, b) -> Integer.compare(Hud.tw(b), Hud.tw(a)));
		int sw = mc.getWindow().getGuiScaledWidth();
		int h = Hud.th() + 5;
		int gap = 1;
		int total = names.size() * (h + gap);
		int y = Hud.takeRight(total);
		int bar = Theme.main();
		for (String n : names) {
			int w = Hud.tw(n) + 12;
			int x = sw - 5 - w;
			Hud.pill(g, x, y, w, h, 1f);
			Hud.text(g, n, x + 5, y + (h - Hud.th()) / 2, Hud.WHITE);
			RenderUtil.roundRect(g, x + w - 2, y + 2, 2, h - 4, 1, bar);
			y += h + gap;
		}
	}
}
