package com.witch.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

/** Estilo Arctic dos botoes/controles do jogo nas telas de pausa e de opcoes (vidro azul-marinho, contorno azul-bebe). */
public final class WidgetStyle {
	private WidgetStyle() {}

	public static boolean applies() {
		try {
			if (!com.witch.Edition.visuals()) return false;
			Screen s = Minecraft.getInstance().gui.screen();
			if (s == null) return false;
			String n = s.getClass().getName();
			return s instanceof PauseScreen || n.startsWith("net.minecraft.client.gui.screens.options")
					|| n.startsWith("net.minecraft.client.gui.screens.worldselection")
					|| n.startsWith("net.minecraft.client.gui.screens.multiplayer");
		} catch (Throwable t) {
			return false;
		}
	}
}
