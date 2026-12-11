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

		// carta girando de verdade: vira em torno do eixo vertical (largura = cos do angulo), frente e verso
		float s = Mth.clamp(h * 0.26f, 44f, 96f);
		float ph = (age % CYCLE_SECONDS) / TURN_SECONDS;
		float e = ph >= 1f ? 1f : ph * ph * (3f - 2f * ph);
		float ang = e * (float) (Math.PI * 2.0);
		float in = Minimal.easeOut(age / 0.6f);
		float c = (float) Math.cos(ang);
		float ac = Math.abs(c);
		float lift = (float) Math.sin(e * Math.PI) * 0.10f; // a carta "sobe" um pouco no meio da virada
		float sh = 0.50f + 0.50f * ac;                       // escurece de lado, como luz sobre uma carta
		int g8 = Math.round(255f * sh);
		int tint = (g8 << 16) | (g8 << 8) | g8;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale(Math.max(0.02f, ac) * (1f + lift), 1f + lift);
		int half = Math.round(s / 2f);
		if (c >= 0f) {
			front(g, Math.round(s * 1.3f), a * in, tint);
		} else {
			back(g, s, a * in, sh);
		}
		g.pose().popMatrix();

		// porcentagem em vermelho
		int ty = cy + Math.round(s / 2f) + 18;
		String pct = progress >= 0f ? Math.round(shown * 100f) + "%" : dots(now);
		Minimal.spaced(g, pct, cx, ty, 1.2f, 3f, RenderUtil.alpha(RED, 1f), a * in, true);
		if (sub != null && !sub.isEmpty()) {
			Minimal.spaced(g, sub, cx, ty + 22, 0.65f, 1f, Minimal.dim(), a * in * 0.9f, true);
		}
	}

	private static final net.minecraft.resources.Identifier FRONT_256 = net.minecraft.resources.Identifier.fromNamespaceAndPath("witch", "textures/gui/card_front_256.png");
	private static final net.minecraft.resources.Identifier FRONT_512 = net.minecraft.resources.Identifier.fromNamespaceAndPath("witch", "textures/gui/card_front_512.png");

	/** Frente da carta: a arte vermelha das duas cartas com o espadas, centrada em (0,0). */
	private static void front(GuiGraphics g, int size, float alpha, int rgb) {
		int al = Mth.clamp((int) (alpha * 255f), 0, 255);
		if (al <= 0) return;
		double scale = 1.0;
		try { scale = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale(); } catch (Throwable ignored) { }
		boolean big = size * scale > 300;
		int t = big ? 512 : 256;
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, big ? FRONT_512 : FRONT_256,
				-size / 2, -size / 2, 0f, 0f, size, size, t, t, t, t, (al << 24) | (rgb & 0xFFFFFF));
	}

	private static String dots(long now) {
		int n = (int) ((now / 400L) % 4L);
		return ".".repeat(n) + " ".repeat(3 - n);
	}

	/** Verso da carta: vermelho escuro com moldura e losangos. */
	private static void back(GuiGraphics g, float s, float a, float sh) {
		int w = Math.round(s * 0.60f), h = Math.round(s * 0.80f);
		int x = -w / 2, y = -h / 2;
		int dark = RenderUtil.mix(0xFF000000, 0xFF3A0508, sh);
		int mid = RenderUtil.mix(0xFF000000, 0xFFB01218, sh);
		RenderUtil.roundRect(g, x, y, w, h, 4, RenderUtil.alpha(0xFF0A0204, a));
		RenderUtil.roundRing(g, x, y, w, h, 4, RenderUtil.alpha(mid, a));
		int m = Math.max(3, w / 9);
		RenderUtil.roundRect(g, x + m, y + m, w - 2 * m, h - 2 * m, 2, RenderUtil.alpha(dark, a));
		RenderUtil.roundRing(g, x + m, y + m, w - 2 * m, h - 2 * m, 2, RenderUtil.alpha(mid, 0.8f * a));
		// losango central
		int cxm = 0, cym = 0, d = Math.max(6, w / 3);
		for (int i = -d; i <= d; i++) {
			int k = d - Math.abs(i);
			g.fill(cxm + i, cym - k, cxm + i + 1, cym + k + 1, RenderUtil.alpha(mid, 0.9f * a));
		}
		for (int i = -d + 2; i <= d - 2; i++) {
			int k = d - 2 - Math.abs(i);
			if (k >= 0) g.fill(cxm + i, cym - k, cxm + i + 1, cym + k + 1, RenderUtil.alpha(dark, a));
		}
	}
}
