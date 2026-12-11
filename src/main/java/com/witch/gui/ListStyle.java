package com.witch.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Visual das listas "Meus mundos" e "Servidores": cada linha vira um cartao liquid glass preto fosco com luzes
 * correndo pelas bordas (acendem no hover e no item selecionado) e entrada deslizando em cascata ao abrir a tela.
 * So desenha: nao mexe em posicao, clique, rolagem nem no conteudo da linha (icone, nome, ping...), que continua o do jogo.
 */
public final class ListStyle {
	private ListStyle() {}

	private static final long INTRO_MS = 380, STAGGER_MS = 45;
	private static final int MAX_STAGGER = 10;

	private static final Map<Object, float[]> HOVER = new WeakHashMap<>(); // entrada -> {nivel de hover, ultimo nanoTime}
	private static Object lastList;
	private static long openedAt;

	/** True quando a lista e a de mundos ou a de servidores, fora de um mundo e com o visual do client ligado. */
	public static boolean applies(Object list) {
		try {
			if (!(list instanceof WorldSelectionList || list instanceof ServerSelectionList)) return false;
			if (!com.witch.Edition.visuals()) return false;
			return Minecraft.getInstance().level == null;
		} catch (Throwable t) {
			return false;
		}
	}

	/** Progresso 0..1 (com ease-out) da entrada da linha de indice i; reinicia quando uma lista nova aparece. */
	public static float intro(Object list, int i) {
		long now = System.currentTimeMillis();
		if (list != lastList) {
			lastList = list;
			openedAt = now;
		}
		long t = now - openedAt - (long) Math.min(Math.max(i, 0), MAX_STAGGER) * STAGGER_MS;
		float p = Mth.clamp(t / (float) INTRO_MS, 0f, 1f);
		float q = 1f - p;
		return 1f - q * q * q;
	}

	private static float hover(Object entry, boolean hot) {
		long now = System.nanoTime();
		float[] s = HOVER.computeIfAbsent(entry, k -> new float[] {0f, now});
		float dt = Mth.clamp((now - (long) s[1]) / 1_000_000_000f, 0f, 0.1f);
		s[1] = now;
		s[0] = Mth.clamp(s[0] + (hot ? 1f : -1f) * dt * 8f, 0f, 1f);
		return s[0];
	}

	private static final int RED = 0xFFE0262B, RED_HOT = 0xFFFF4A4F;

	/** Cartao minimalista: preto fosco, contorno vermelho fino; a luz so corre no cartao selecionado/sob o mouse. */
	public static void card(GuiGraphics g, Object entry, int x, int y, int w, int h, boolean hovered, boolean selected, float p) {
		float hv = hover(entry, hovered);
		float a = Mth.clamp(p * 1.4f, 0f, 1f);
		float act = Math.max(hv, selected ? 1f : 0f);
		int cx = x - 4, cy = y - 2, cw = w + 8, ch = h;
		int r = 8;
		RenderUtil.roundRect(g, cx, cy, cw, ch, r, RenderUtil.alpha(0xFF070405, a * (0.80f + 0.12f * act)));
		RenderUtil.roundRing(g, cx, cy, cw, ch, r, RenderUtil.alpha(RED, a * (0.16f + 0.40f * act)));
		if (act > 0.03f) smoothLight(g, entry, cx, cy, cw, ch, r, a * act, selected ? 0.20f : 0.14f, selected ? 0.34f : 0.24f);
	}

	/** Painel minimalista (mesmo visual dos cartoes). act 0..1 = quanto o contorno esta aceso. */
	public static void panel(GuiGraphics g, Object key, int x, int y, int w, int h, float a, float act) {
		panel(g, key, x, y, w, h, a, act, true);
	}

	public static void panel(GuiGraphics g, Object key, int x, int y, int w, int h, float a, float act, boolean lights) {
		int r = 10;
		RenderUtil.roundRect(g, x, y, w, h, r, RenderUtil.alpha(0xFF060304, a * 0.84f));
		RenderUtil.roundRing(g, x, y, w, h, r, RenderUtil.alpha(RED, a * (0.20f + 0.25f * act)));
		if (lights) smoothLight(g, key, x, y, w, h, r, a, 0.10f, 0.30f);
	}

	private static float guiScale() {
		try { return (float) Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale()); } catch (Throwable t) { return 1f; }
	}

	/**
	 * Luz vermelha (cometa) correndo pelo contorno arredondado, desenhada em pixels REAIS da tela (nao em pixels de GUI),
	 * com a curva dos cantos calculada por angulo, cauda que esmaece suave e um halo leve. speed = voltas/s, tail = fracao do perimetro.
	 */
	private static void smoothLight(GuiGraphics g, Object key, int x, int y, int w, int h, int r, float a, float speed, float tail) {
		if (a < 0.02f) return;
		float gs = guiScale();
		float X = x * gs, Y = y * gs, W = w * gs, H = h * gs, R = Math.min(r * gs, Math.min(W, H) / 2f);
		float horiz = W - 2 * R, vert = H - 2 * R, arc = (float) (Math.PI / 2.0) * R;
		float total = 2 * horiz + 2 * vert + 4 * arc;
		if (total < 20f) return;
		float t = System.nanoTime() / 1.0e9f;
		float phase = (System.identityHashCode(key) & 1023) / 1023f;
		float head = ((t * speed + phase) % 1f) * total;
		float len = total * tail;
		g.pose().pushMatrix();
		g.pose().scale(1f / gs, 1f / gs);
		float[] pt = new float[2];
		for (float k = 0f; k < len; k += 1f) {
			float f = 1f - k / len;
			f = f * f * f;
			float al = a * f;
			if (al < 0.015f) continue;
			float d = ((head - k) % total + total) % total;
			point(d, X, Y, W, H, R, horiz, vert, arc, pt);
			int px = Math.round(pt[0]), py = Math.round(pt[1]);
			g.fill(px - 1, py - 1, px + 2, py + 2, RenderUtil.alpha(RED, al * 0.16f));      // halo
			g.fill(px, py, px + 1, py + 1, RenderUtil.alpha(RED_HOT, Math.min(1f, al * 1.1f))); // nucleo de 1 px real
		}
		g.pose().popMatrix();
	}

	/** Posicao no perimetro de um retangulo arredondado: topo -> canto -> direita -> canto -> base -> canto -> esquerda -> canto. */
	private static void point(float d, float X, float Y, float W, float H, float R, float horiz, float vert, float arc, float[] out) {
		if (d < horiz) { out[0] = X + R + d; out[1] = Y; return; }
		d -= horiz;
		if (d < arc) { corner(X + W - R, Y + R, R, -90f + 90f * d / arc, out); return; }
		d -= arc;
		if (d < vert) { out[0] = X + W; out[1] = Y + R + d; return; }
		d -= vert;
		if (d < arc) { corner(X + W - R, Y + H - R, R, 90f * d / arc, out); return; }
		d -= arc;
		if (d < horiz) { out[0] = X + W - R - d; out[1] = Y + H; return; }
		d -= horiz;
		if (d < arc) { corner(X + R, Y + H - R, R, 90f + 90f * d / arc, out); return; }
		d -= arc;
		if (d < vert) { out[0] = X; out[1] = Y + H - R - d; return; }
		d -= vert;
		corner(X + R, Y + R, R, 180f + 90f * Math.min(1f, d / arc), out);
	}

	private static void corner(float cx, float cy, float R, float deg, float[] out) {
		double a = Math.toRadians(deg);
		out[0] = cx + (float) Math.cos(a) * R;
		out[1] = cy + (float) Math.sin(a) * R;
	}

	/** Painel translucido atras da lista, com as bordas de cima e baixo esmaecendo. */
	public static void backdrop(GuiGraphics g, AbstractSelectionList<?> l) {
		int x = l.getX(), y = l.getY(), r = l.getRight(), b = l.getBottom();
		g.fill(x, y, r, b, 0x80000000);
		g.fillGradient(x, y, r, y + 10, 0x50000000, 0x00000000);
		g.fillGradient(x, b - 10, r, b, 0x00000000, 0x50000000);
	}

	/** Linhas finas vermelhas no topo e no pe da lista, no lugar das imagens de separador do jogo. */
	public static void separators(GuiGraphics g, AbstractSelectionList<?> l) {
		g.fill(l.getX(), l.getY() - 1, l.getRight(), l.getY(), RenderUtil.alpha(0xFFE0262B, 0.35f));
		g.fill(l.getX(), l.getBottom(), l.getRight(), l.getBottom() + 1, RenderUtil.alpha(0xFFE0262B, 0.35f));
	}
}
