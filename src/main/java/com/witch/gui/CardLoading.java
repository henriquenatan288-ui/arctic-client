package com.witch.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Tela de carregamento do Card Client: fundo preto, a carta (logo) girando 360 graus e a porcentagem em vermelho embaixo.
 * Usada no carregamento do jogo, do mundo e ao entrar em servidor. Usa so Minimal.spaced (funciona antes da fonte carregar).
 */
public final class CardLoading {
	private CardLoading() {}

	private static final float TURN_SECONDS = 2.2f;   // duracao da volta
	private static final float CYCLE_SECONDS = 3.0f;  // volta + pausa
	private static final int RED = 0xFFE0262B;

	private static float shown = 0f;
	private static long lastMs = 0L;
	private static long startMs = 0L;

	/** progress 0..1, ou negativo = indeterminado (mostra pontos animados). a = opacidade geral. */
	public static void draw(GuiGraphics g, int w, int h, String sub, float progress, float a) {
		if (a <= 0.01f) return;
		long now = System.currentTimeMillis();
		if (now - lastMs > 1500L) { startMs = now; shown = 0f; }
		float dt = Math.min(0.1f, (now - lastMs) / 1000f);
		lastMs = now;
		float age = (now - startMs) / 1000f;
		if (progress >= 0f) shown += (Mth.clamp(progress, 0f, 1f) - shown) * Math.min(1f, dt * 6f);

		g.fill(0, 0, w, h, RenderUtil.alpha(0xFF050304, a));
		int cx = w / 2, cy = h / 2 - 10;
		RenderUtil.glow(g, cx, cy, Math.max(70, h / 3), RenderUtil.alpha(RED, 0.10f * a));

		// carta girando 360 graus (rotacao suave, com uma pequena pausa entre voltas)
		float s = Mth.clamp(h * 0.26f, 44f, 96f);
		float ph = (age % CYCLE_SECONDS) / TURN_SECONDS;
		float e = ph >= 1f ? 1f : ph * ph * (3f - 2f * ph);
		float ang = e * (float) (Math.PI * 2.0);
		float in = Minimal.easeOut(age / 0.6f);
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate(ang);
		WitchLogo.draw(g, -Math.round(s / 2f), -Math.round(s / 2f), Math.round(s), a * in);
		g.pose().popMatrix();

		// porcentagem em vermelho
		int ty = cy + Math.round(s / 2f) + 18;
		String pct = progress >= 0f ? Math.round(shown * 100f) + "%" : dots(now);
		Minimal.spaced(g, pct, cx, ty, 1.2f, 3f, RenderUtil.alpha(RED, 1f), a * in, true);
		if (sub != null && !sub.isEmpty()) {
			Minimal.spaced(g, sub, cx, ty + 22, 0.65f, 1f, Minimal.dim(), a * in * 0.9f, true);
		}
	}

	private static String dots(long now) {
		int n = (int) ((now / 400L) % 4L);
		return ".".repeat(n) + " ".repeat(3 - n);
	}
}
