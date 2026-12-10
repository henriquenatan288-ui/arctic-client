package com.witch.gui;

import net.minecraft.client.gui.GuiGraphics;

/** Carregamento do jogo (logo da Mojang): agora usa a tela da carta girando (CardLoading). */
public final class LoadingAnim {
	private LoadingAnim() {}

	public static void snap(float p) { }

	/** ti = segundos desde o inicio; progress 0..1 (do jogo); a = opacidade geral. */
	public static void draw(GuiGraphics g, int w, int h, float ti, float progress, float a, float exit, double sec) {
		CardLoading.draw(g, w, h, null, progress, a);
	}
}
