package com.witch.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;

/** Estilo Card Client dos botoes/controles do jogo nas telas de pausa, opcoes, mundos e servidores (vidro preto, contorno vermelho). */
public final class WidgetStyle {
	private WidgetStyle() {}

	public static boolean applies() {
		try {
			if (!com.witch.Edition.visuals()) return false;
			Screen s = Minecraft.getInstance().screen;
			if (s == null) return false;
			// instanceof, nao getClass().getName(): em runtime os nomes das classes do jogo sao ofuscados
			return s instanceof PauseScreen || s instanceof OptionsScreen || s instanceof OptionsSubScreen
					|| s instanceof JoinMultiplayerScreen || s instanceof SelectWorldScreen || s instanceof CreateWorldScreen;
		} catch (Throwable t) {
			return false;
		}
	}
}
