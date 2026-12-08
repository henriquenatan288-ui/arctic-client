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

	private static final int CYAN = 0xFF63D8FF, VIOLET = 0xFFB28CFF;
	private static final float SEG = 10f;

	/** Cartao liquid glass preto fosco; luzes correm pelas bordas (cometa) e acendem no hover/selecao. p = entrada 0..1. */
	public static void card(GuiGraphics g, Object entry, int x, int y, int w, int h, boolean hovered, boolean selected, float p) {
		float hv = hover(entry, hovered);
		float a = Mth.clamp(p * 1.4f, 0f, 1f);
		float act = Math.max(hv, selected ? 1f : 0f);
		int cx = x - 4, cy = y - 2, cw = w + 8, ch = h;
		int r = 8;
		// corpo: preto fosco, quase opaco
		RenderUtil.roundRect(g, cx, cy, cw, ch, r, RenderUtil.alpha(0xFF08080B, a * (0.80f + 0.10f * act)));
		// brilho liquido no topo (meia altura), bem sutil: da o aspecto de vidro sem deixar de ser fosco
		g.fillGradient(cx + 4, cy + 2, cx + cw - 4, cy + ch / 2, RenderUtil.alpha(0xFFFFFFFF, a * (0.05f + 0.05f * act)), 0x00FFFFFF);
		g.fillGradient(cx + 4, cy + ch - ch / 3, cx + cw - 4, cy + ch - 2, 0x00000000, RenderUtil.alpha(0xFF000000, a * 0.25f));
		// contorno fino neutro, para as curvas dos cantos
		RenderUtil.roundRing(g, cx, cy, cw, ch, r, RenderUtil.alpha(0xFFFFFFFF, a * (0.07f + 0.10f * act)));
		edgeLights(g, entry, cx, cy, cw, ch, r, a, act, selected);
	}

	/** Painel liquid glass (mesmo visual dos cartoes) para outras telas. act 0..1 = quanto as luzes estao acesas. */
	public static void panel(GuiGraphics g, Object key, int x, int y, int w, int h, float a, float act) {
		panel(g, key, x, y, w, h, a, act, true);
	}

	/** Mesmo painel; lights=false tira o cometa da borda (fica so o vidro e o contorno). */
	public static void panel(GuiGraphics g, Object key, int x, int y, int w, int h, float a, float act, boolean lights) {
		int r = 10;
		RenderUtil.roundRect(g, x, y, w, h, r, RenderUtil.alpha(0xFF07070A, a * 0.78f));
		g.fillGradient(x + 4, y + 2, x + w - 4, y + h / 3, RenderUtil.alpha(0xFFFFFFFF, a * (0.045f + 0.04f * act)), 0x00FFFFFF);
		g.fillGradient(x + 4, y + h - h / 4, x + w - 4, y + h - 2, 0x00000000, RenderUtil.alpha(0xFF000000, a * 0.25f));
		RenderUtil.roundRing(g, x, y, w, h, r, RenderUtil.alpha(0xFFFFFFFF, a * (0.06f + 0.08f * act)));
		if (lights) edgeLights(g, key, x, y, w, h, r, a, act, false);
	}

	/** Luz em cometa correndo pelo perimetro reto do cartao; cor desliza entre ciano e violeta. */
	private static void edgeLights(GuiGraphics g, Object entry, int cx, int cy, int cw, int ch, int r, float a, float act, boolean selected) {
		float t = System.nanoTime() / 1.0e9f;
		float phase = (System.identityHashCode(entry) & 1023) / 1023f;
		float head = (t * (selected ? 0.24f : 0.15f) + phase) % 1f;
		float tail = selected ? 0.30f : 0.20f;
		float horiz = cw - 2 * r, vert = ch - 2 * r;
		float total = 2 * horiz + 2 * vert;
		float base = 0.08f + 0.22f * act;
		float peak = 0.55f + 0.40f * act;
		for (float d = 0; d < total; d += SEG) {
			float len = Math.min(SEG, total - d);
			float u = (d + len / 2f) / total;
			float behind = ((head - u) % 1f + 1f) % 1f;
			float i = behind < tail ? (1f - behind / tail) : 0f;
			i *= i;
			float al = a * Math.min(1f, base + peak * i);
			if (al < 0.02f) continue;
			int col = RenderUtil.alpha(RenderUtil.mix(CYAN, VIOLET, 0.5f + 0.5f * (float) Math.sin((u + t * 0.05f) * 6.2832f)), al);
			int th = i > 0.45f ? 2 : 1;
			int l = Math.round(len) + 1;
			if (d < horiz) { // topo, esquerda -> direita
				int px = cx + r + Math.round(d);
				g.fill(px, cy, px + l, cy + th, col);
			} else if (d < horiz + vert) { // direita, cima -> baixo
				int py = cy + r + Math.round(d - horiz);
				g.fill(cx + cw - th, py, cx + cw, py + l, col);
			} else if (d < 2 * horiz + vert) { // base, direita -> esquerda
				int px = cx + cw - r - Math.round(d - horiz - vert) - l;
				g.fill(px, cy + ch - th, px + l, cy + ch, col);
			} else { // esquerda, baixo -> cima
				int py = cy + ch - r - Math.round(d - 2 * horiz - vert) - l;
				g.fill(cx, py, cx + th, py + l, col);
			}
		}
	}

	/** Painel translucido atras da lista, com as bordas de cima e baixo esmaecendo. */
	public static void backdrop(GuiGraphics g, AbstractSelectionList<?> l) {
		int x = l.getX(), y = l.getY(), r = l.getRight(), b = l.getBottom();
		g.fill(x, y, r, b, 0x70000000);
		g.fillGradient(x, y, r, y + 10, 0x50000000, 0x00000000);
		g.fillGradient(x, b - 10, r, b, 0x00000000, 0x50000000);
	}

	/** Linhas finas azuis no topo e no pe da lista, no lugar das imagens de separador do jogo. */
	public static void separators(GuiGraphics g, AbstractSelectionList<?> l) {
		g.fill(l.getX(), l.getY() - 1, l.getRight(), l.getY(), RenderUtil.alpha(0xFFFFFFFF, 0.14f));
		g.fill(l.getX(), l.getBottom(), l.getRight(), l.getBottom() + 1, RenderUtil.alpha(0xFFFFFFFF, 0.14f));
	}
}
