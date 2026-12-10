package com.witch.gui;

import net.minecraft.client.gui.GuiGraphics;

/** Tela de carregamento do Witch Client (mundo / entrando em servidor): minimalista, linha de progresso de 1px. */
public final class WitchLoading {
	private WitchLoading() {}

	private static final String[] TIPS = {
			"F9 liga e desliga a fonte Inter do client.",
			"Passe o mouse num modulo do ClickGUI para ver o que ele faz.",
			"A tecla Home devolve as janelas do ClickGUI ao lugar original.",
			"Clique direito no titulo de uma janela reseta so aquela janela.",
			"Em GUI Settings voce ajusta a transparencia do ClickGUI.",
			"Tracers: a cor da linha acompanha a cor do ESP.",
			"Sus Chunk Finder: ajuste o raio de 1 a 30 chunks.",
			"Em GUI Settings voce escolhe a cor do ClickGUI.",
	};

	/** Luz suave centrada em (cx, cy) (usada pelas telas de menu). */
	public static void glow(GuiGraphics g, int cx, int cy, int r, float alpha) {
		RenderUtil.glow(g, cx, cy, r, RenderUtil.alpha(Minimal.light() ? 0xFFFFFFFF : 0xFF2A4C8C, Math.min(1f, alpha * 0.12f)));
	}

	/** Fundo das telas de menu (selecao de mundo, multiplayer, opcoes...). */
	public static void backdrop(GuiGraphics g, int w, int h, double t) {
		Minimal.background(g, w, h, System.currentTimeMillis() / 1000.0, false);
	}

	/** progress 0..1, ou negativo = indeterminado. A carta girando (CardLoading); a dica fica embaixo. */
	public static void draw(GuiGraphics g, int w, int h, String title, String sub, float progress, String hint) {
		CardLoading.draw(g, w, h, sub, progress, 1f);
		long nowMs = System.currentTimeMillis();
		if (hint == null || hint.isEmpty()) hint = TIPS[(int) ((nowMs / 6000L) % TIPS.length)];
		long ph = nowMs % 6000L;
		float fa = Math.min(1f, Math.min(ph, 6000L - ph) / 700f);
		Minimal.spaced(g, hint, w / 2f, h - 30, 0.7f, 0.8f, Minimal.faint(), fa, true);
	}
}
