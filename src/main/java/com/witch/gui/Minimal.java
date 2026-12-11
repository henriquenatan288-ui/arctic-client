package com.witch.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Visual minimalista compartilhado pelas telas de entrada, inicial e de carregamento:
 * fundo suave, letras finas espacadas, linhas de 1px e petalas leves caindo. Tudo com texturas suavizadas
 * (roundRect/glow), nada de pixel art.
 */
public final class Minimal {
	private Minimal() {}

	public static boolean light() {
		return com.witch.module.GuiSettingsModule.menuLight();
	}

	public static int top() { return light() ? 0xFFF1F1F2 : 0xFF0E0E10; }
	public static int bottom() { return light() ? 0xFFE2E2E4 : 0xFF050506; }
	public static int fg() { return light() ? 0xFF161618 : 0xFFF3EFF0; }
	public static int dim() { return light() ? 0xFF74747A : 0xFF8A8386; }
	public static int faint() { return light() ? 0xFFA9A9AE : 0xFF4A4547; }
	public static int line() { return light() ? 0xFF000000 : 0xFFFFFFFF; }
	public static int accent() { return light() ? 0xFF161618 : GuiBackdrop.RED; }

	// ---------- fundo ----------

	public static void background(GuiGraphics g, int w, int h, double sec, boolean petals) {
		int n = 48;
		int a = top(), b = bottom();
		for (int i = 0; i < n; i++) {
			g.fill(0, h * i / n, w, h * (i + 1) / n + 1, RenderUtil.mix(a, b, i / (float) (n - 1)));
		}
		boolean lt = light();
		int gx = Math.round(w * (0.22f + 0.06f * (float) Math.sin(sec * 0.11)));
		int gy = Math.round(h * (0.30f + 0.05f * (float) Math.cos(sec * 0.09)));
		RenderUtil.glow(g, gx, gy, Math.round(h * 0.95f), RenderUtil.alpha(lt ? 0xFFFFFFFF : 0xFF7A1216, lt ? 0.55f : 0.10f));
		int hx = Math.round(w * (0.80f + 0.05f * (float) Math.cos(sec * 0.08)));
		int hy = Math.round(h * (0.78f + 0.04f * (float) Math.sin(sec * 0.10)));
		RenderUtil.glow(g, hx, hy, Math.round(h * 0.8f), RenderUtil.alpha(lt ? 0xFFFFFFFF : 0xFF3A0A0E, lt ? 0.45f : 0.20f));
		if (petals) network(g, w, h, sec, 1f);
	}

	// ---- constelacoes: pontos de estrela ligados por linhas finas, flutuando devagar e cintilando ----
	private static final int CONS = 5;
	private static final float[][][] CSTAR = new float[CONS][][]; // [constelacao][estrela] = {x, y, brilho, fase}
	private static final float[] CX = new float[CONS], CY = new float[CONS], CSC = new float[CONS], CPH = new float[CONS];
	private static final int[][][] CLINK = new int[CONS][][];

	static {
		java.util.Random r = new java.util.Random(77);
		for (int c = 0; c < CONS; c++) {
			int n = 5 + r.nextInt(3);
			CSTAR[c] = new float[n][4];
			float ax = 0f, ay = 0f;
			for (int i = 0; i < n; i++) {
				// caminho que anda para o lado com desvio vertical: parece uma figura, nao uma nuvem
				ax += 0.35f + r.nextFloat() * 0.5f;
				ay += (r.nextFloat() - 0.5f) * 0.9f;
				CSTAR[c][i][0] = ax; CSTAR[c][i][1] = ay;
				CSTAR[c][i][2] = 0.45f + r.nextFloat() * 0.55f;
				CSTAR[c][i][3] = r.nextFloat() * 6.28f;
			}
			// liga em corrente e fecha um ramo
			CLINK[c] = new int[n][];
			for (int i = 0; i < n - 1; i++) CLINK[c][i] = new int[] {i, i + 1};
			CLINK[c][n - 1] = new int[] {Math.max(0, n / 2 - 1), Math.min(n - 1, n / 2 + 1)};
			CX[c] = (c + 0.5f) / CONS + (r.nextFloat() - 0.5f) * 0.06f;
			CY[c] = 0.15f + r.nextFloat() * 0.7f;
			CSC[c] = 0.55f + r.nextFloat() * 0.5f;
			CPH[c] = r.nextFloat() * 6.28f;
		}
	}


	// ---- rede de constelacoes vermelhas: pontos que derivam devagar e se ligam por linhas finas quando ficam perto ----
	private static final int NET_N = 34;
	private static final float[] NBX = new float[NET_N], NBY = new float[NET_N], NVX = new float[NET_N], NVY = new float[NET_N],
			NPH = new float[NET_N], NSZ = new float[NET_N];

	static {
		java.util.Random r = new java.util.Random(404);
		for (int i = 0; i < NET_N; i++) {
			NBX[i] = r.nextFloat();
			NBY[i] = r.nextFloat();
			float ang = r.nextFloat() * 6.2832f, sp = 0.004f + r.nextFloat() * 0.008f; // fracao da tela por segundo
			NVX[i] = (float) Math.cos(ang) * sp;
			NVY[i] = (float) Math.sin(ang) * sp;
			NPH[i] = r.nextFloat() * 6.28f;
			NSZ[i] = r.nextFloat();
		}
	}

	/** Constelacoes vermelhas se conectando (desenhadas em pixels de tela: linhas de 1 px, sem serrilhado de escala). */
	public static void network(GuiGraphics g, int w, int h, double sec, float alpha) {
		if (light()) { constellations(g, w, h, sec, 0.5f); return; }
		float gs = (float) Math.max(1.0, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
		float W = w * gs, H = h * gs;
		float maxD = Math.min(W, H) * 0.26f;
		float[] px = new float[NET_N], py = new float[NET_N];
		for (int i = 0; i < NET_N; i++) {
			float x = (float) (((NBX[i] + NVX[i] * sec) % 1.0 + 1.0) % 1.0);
			float y = (float) (((NBY[i] + NVY[i] * sec) % 1.0 + 1.0) % 1.0);
			px[i] = x * W + (float) Math.sin(sec * 0.3 + NPH[i]) * 6f * gs;
			py[i] = y * H + (float) Math.cos(sec * 0.27 + NPH[i]) * 6f * gs;
		}
		final int RED = 0xFFE0262B;
		g.pose().pushMatrix();
		g.pose().scale(1f / gs, 1f / gs);
		for (int i = 0; i < NET_N; i++) {
			for (int j = i + 1; j < NET_N; j++) {
				float dx = px[i] - px[j], dy = py[i] - py[j];
				float d2 = dx * dx + dy * dy;
				if (d2 > maxD * maxD) continue;
				float k = 1f - (float) Math.sqrt(d2) / maxD;
				// uma linha = um unico quad rotacionado (2 px reais de espessura, alfa baixo): barato mesmo em aparelho fraco
				float len = (float) Math.sqrt(d2);
				g.pose().pushMatrix();
				g.pose().translate(px[j], py[j]);
				g.pose().rotate((float) Math.atan2(dy, dx));
				g.fill(0, 0, Math.round(len), 2, RenderUtil.alpha(RED, 0.30f * k * k * alpha));
				g.pose().popMatrix();
			}
		}
		for (int i = 0; i < NET_N; i++) {
			float tw = 0.65f + 0.35f * (float) Math.sin(sec * (0.8 + NSZ[i]) + NPH[i]);
			int x = Math.round(px[i]), y = Math.round(py[i]);
			int r = NSZ[i] > 0.7f ? 2 : 1;
			if (NSZ[i] > 0.6f) RenderUtil.glow(g, x, y, Math.round(gs * 6), RenderUtil.alpha(RED, 0.07f * tw * alpha));
			g.fill(x - r, y - r, x + r + 1, y + r + 1, RenderUtil.alpha(0xFFFF5A5E, 0.85f * tw * alpha));
		}
		g.pose().popMatrix();
	}

	/** Linha de 1 pixel de TELA (pose ja em escala 1/guiScale) por trechos horizontais/verticais: nitida e barata. */
	private static void devLine(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
		int dx = x1 - x0, dy = y1 - y0;
		if (Math.abs(dx) >= Math.abs(dy)) {
			if (dx == 0) return;
			int sx = dx > 0 ? 1 : -1, n = Math.abs(dx);
			int runStart = 0, curY = y0;
			for (int i = 1; i <= n; i++) {
				int y = y0 + Math.round(dy * (float) i / n);
				if (y != curY || i == n) {
					int xa = x0 + sx * runStart, xb = x0 + sx * (i == n && y == curY ? i + 1 : i);
					g.fill(Math.min(xa, xb), curY, Math.max(xa, xb), curY + 1, col);
					runStart = i; curY = y;
				}
			}
		} else {
			int sy = dy > 0 ? 1 : -1, n = Math.abs(dy);
			int runStart = 0, curX = x0;
			for (int i = 1; i <= n; i++) {
				int x = x0 + Math.round(dx * (float) i / n);
				if (x != curX || i == n) {
					int ya = y0 + sy * runStart, yb = y0 + sy * (i == n && x == curX ? i + 1 : i);
					g.fill(curX, Math.min(ya, yb), curX + 1, Math.max(ya, yb), col);
					runStart = i; curX = x;
				}
			}
		}
	}

	/** Constelacoes tenues no fundo: desenhadas em pixels de tela (linhas de 1 px, estrelas pequenas), sem serrilhado de escala. */
	public static void constellations(GuiGraphics g, int w, int h, double sec, float alpha) {
		boolean lt = light();
		int col = lt ? 0xFF6E7488 : 0xFFFFD6D8;
		float gs = (float) Math.max(1.0, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
		float unit = Math.min(w, h) * 0.22f * gs;
		g.pose().pushMatrix();
		g.pose().scale(1f / gs, 1f / gs);
		for (int c = 0; c < CONS; c++) {
			float[][] st = CSTAR[c];
			float drift = (float) Math.sin(sec * 0.05 + CPH[c]);
			float ox = w * gs * CX[c] - st[st.length - 1][0] * unit * CSC[c] * 0.5f + drift * 14f * gs;
			float oy = h * gs * CY[c] + (float) Math.cos(sec * 0.04 + CPH[c]) * 10f * gs;
			int lc = RenderUtil.alpha(col, 0.06f * alpha);
			for (int[] l : CLINK[c]) {
				devLine(g, Math.round(ox + st[l[0]][0] * unit * CSC[c]), Math.round(oy + st[l[0]][1] * unit * CSC[c]),
						Math.round(ox + st[l[1]][0] * unit * CSC[c]), Math.round(oy + st[l[1]][1] * unit * CSC[c]), lc);
			}
			for (float[] s : st) {
				float tw = 0.55f + 0.45f * (float) Math.sin(sec * (0.9 + s[2]) + s[3]);
				int x = Math.round(ox + s[0] * unit * CSC[c]), y = Math.round(oy + s[1] * unit * CSC[c]);
				float a = alpha * s[2] * tw;
				int r = s[2] > 0.8f ? 1 : 0;
				g.fill(x - r, y - r, x + 1 + r, y + 1 + r, RenderUtil.alpha(col, 0.55f * a));
				RenderUtil.glow(g, x, y, Math.round(gs * 4), RenderUtil.alpha(col, 0.03f * a));
				if (s[2] > 0.8f) {
					int arm = Math.round(gs * 3);
					g.fill(x - arm, y, x + arm + 1, y + 1, RenderUtil.alpha(col, 0.2f * a));
					g.fill(x, y - arm, x + 1, y + arm + 1, RenderUtil.alpha(col, 0.2f * a));
				}
			}
		}
		g.pose().popMatrix();
	}

	private static final Identifier PETAL = Identifier.fromNamespaceAndPath("witch", "textures/gui/petal.png");
	private static final int PETALS = 20;
	private static final float[] PX = new float[PETALS], PY = new float[PETALS], PS = new float[PETALS],
			PW = new float[PETALS], PR = new float[PETALS], PZ = new float[PETALS], PF = new float[PETALS];

	static {
		java.util.Random r = new java.util.Random(26);
		for (int i = 0; i < PETALS; i++) {
			PX[i] = r.nextFloat();
			PY[i] = r.nextFloat();
			PZ[i] = r.nextFloat();             // profundidade: 0 longe, 1 perto
			PS[i] = 0.016f + 0.030f * PZ[i];   // velocidade de queda (fracao da altura por segundo)
			PW[i] = r.nextFloat() * 6.28f;     // fase do balanco
			PR[i] = (r.nextFloat() - 0.5f) * 1.2f; // giro
			PF[i] = r.nextFloat() * 6.28f;     // fase do bater
		}
	}

	/** Petalas pequenas caindo devagar (as mais proximas maiores e mais claras, as mais longe sumindo). */
	public static void petals(GuiGraphics g, int w, int h, double sec, float alpha) {
		boolean lt = light();
		int col = lt ? 0xFF9A9AA0 : 0xFFDCEBFF;
		for (int i = 0; i < PETALS; i++) {
			float z = PZ[i];
			float fy = (float) (((PY[i] + sec * PS[i]) % 1.0 + 1.0) % 1.0);
			float x = PX[i] * w + (float) Math.sin(sec * (0.35 + 0.25 * z) + PW[i]) * (14f + 22f * z) - (float) (sec * 4.0 * z) % w;
			x = ((x % w) + w) % w;
			float y = fy * (h + 24) - 12;
			float edge = Math.min(1f, Math.min(fy, 1f - fy) * 8f); // some suave no topo/embaixo
			float al = (0.07f + 0.20f * z) * edge * alpha * (lt ? 1.2f : 1f);
			float flutter = 0.45f + 0.55f * Math.abs((float) Math.cos(sec * 0.9 + PF[i]));
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.pose().rotate((float) (PW[i] + sec * PR[i]));
			g.pose().scale(1f, flutter);
			float s = 1.3f + 2.0f * z;
			int iw = Math.max(5, Math.round(s * 3.6f)), ih = iw / 2;
			g.blit(RenderPipelines.GUI_TEXTURED, PETAL, -iw / 2, -ih / 2, 0f, 0f, iw, ih, 32, 16, 32, 16, RenderUtil.alpha(col, al * 2.2f));
			if (z > 0.55f) RenderUtil.glow(g, 0, 0, Math.round(s * 3.2f), RenderUtil.alpha(col, al * 0.35f));
			g.pose().popMatrix();
		}
	}

	// ---------- texto ----------

	public static float spacedWidth(String s, float scale, float spacing) {
		float t = 0f;
		for (int i = 0; i < s.length(); i++) t += FontUtil.width(String.valueOf(s.charAt(i))) * scale + (i > 0 ? spacing : 0f);
		return t;
	}

	/**
	 * Texto de letras finas espacadas. cx = centro (center=true) ou borda esquerda. reveal: quantas letras ja
	 * apareceram (1 letra por unidade, com fade); passe um valor grande para tudo visivel.
	 */
	public static void spaced(GuiGraphics g, String s, float cx, float y, float scale, float spacing, int color,
			float alpha, boolean center, float reveal) {
		float x = center ? cx - spacedWidth(s, scale, spacing) / 2f : cx;
		for (int i = 0; i < s.length(); i++) {
			String c = String.valueOf(s.charAt(i));
			float la = Mth.clamp(reveal - i, 0f, 1f) * alpha;
			float cw = FontUtil.width(c) * scale;
			if (la > 0.01f && !c.equals(" ")) {
				g.pose().pushMatrix();
				g.pose().translate(x, y);
				g.pose().scale(scale, scale);
				FontUtil.drawHi(g, c, 0, 0, RenderUtil.alpha(color, la));
				g.pose().popMatrix();
			}
			x += cw + spacing;
		}
	}

	public static void spaced(GuiGraphics g, String s, float cx, float y, float scale, float spacing, int color,
			float alpha, boolean center) {
		spaced(g, s, cx, y, scale, spacing, color, alpha, center, 999f);
	}

	/** Marca "A R C T I C" centrada em (cx, cy). */
	public static void wordmark(GuiGraphics g, float cx, float cy, float scale, float spacing, float alpha, float reveal) {
		float y = cy - FontUtil.height() * scale / 2f;
		spaced(g, "CARD", cx, y, scale, spacing, fg(), alpha, true, reveal);
	}

	/** Linha de 1px centrada, com as pontas esmaecendo. */
	public static void hairline(GuiGraphics g, int cx, int y, int w, float alpha) {
		if (w < 2 || alpha <= 0.01f) return;
		int seg = Math.max(1, w / 10);
		for (int i = 0; i < 10; i++) {
			float f = 1f - Math.abs(i - 4.5f) / 5f;
			int x0 = cx - w / 2 + i * w / 10;
			int x1 = cx - w / 2 + (i + 1) * w / 10;
			g.fill(x0, y, x1, y + 1, RenderUtil.alpha(line(), 0.28f * alpha * (0.25f + 0.75f * f)));
		}
	}

	public static float easeOut(float t) {
		t = Mth.clamp(t, 0f, 1f);
		return 1f - (1f - t) * (1f - t) * (1f - t);
	}

	public static float easeInOut(float t) {
		t = Mth.clamp(t, 0f, 1f);
		return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
	}
}
