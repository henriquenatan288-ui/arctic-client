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
 * Visual das listas "Meus mundos" e "Servidores": cada linha vira um cartao de vidro azul-marinho com contorno que
 * acende no hover, barra lateral e anel pulsante no item selecionado, e entrada deslizando em cascata ao abrir a tela.
 * So desenha: nao mexe em posicao, clique, rolagem nem no conteudo da linha (icone, nome, ping...), que continua o do jogo.
 */
public final class ListStyle {
	private ListStyle() {}

	private static final int FILL = 0xFF0B1730, FILL_HOT = 0xFF1B3A72, RING = 0xFFE3F1FF, RING_HOT = 0xFF8EC5FF, BAR = 0xFF8EC5FF;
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

	/** Desenha o cartao de uma linha. p = progresso da entrada (0..1). */
	public static void card(GuiGraphics g, Object entry, int x, int y, int w, int h, boolean hovered, boolean selected, float p) {
		float hv = hover(entry, hovered);
		float a = Mth.clamp(p * 1.4f, 0f, 1f);
		int cx = x - 4, cy = y - 2, cw = w + 8, ch = h;
		int r = 6;
		int fill = RenderUtil.mix(FILL, FILL_HOT, selected ? 1f : hv);
		RenderUtil.roundRect(g, cx, cy, cw, ch, r, RenderUtil.alpha(fill, a * (0.45f + 0.35f * Math.max(hv, selected ? 1f : 0f))));
		float pulse = selected ? 0.75f + 0.25f * (float) Math.sin(System.nanoTime() / 4.0e8) : 0f;
		float ring = Math.max(0.16f + 0.5f * hv, pulse);
		// gradiente vertical (topo mais claro) + brilho fino no topo: da volume de vidro
		float act = Math.max(hv, selected ? 1f : 0f);
		g.fillGradient(cx + 3, cy + 2, cx + cw - 3, cy + ch - 2,
				RenderUtil.alpha(0xFF2A5AA8, a * (0.05f + 0.10f * act)), RenderUtil.alpha(0xFF000000, a * 0.18f));
		g.fill(cx + 8, cy + 1, cx + cw - 8, cy + 2, RenderUtil.alpha(0xFFFFFFFF, a * (0.10f + 0.12f * act)));
		// faixa de luz que atravessa o cartao em hover/selecionado
		if (act > 0.02f) {
			float t = (System.nanoTime() / 1.0e9f * 0.55f + (System.identityHashCode(entry) & 255) / 255f) % 1.6f - 0.3f;
			int bx = cx + Math.round(t * cw);
			g.enableScissor(cx + 2, cy + 1, cx + cw - 2, cy + ch - 1);
			for (int k = 0; k < 9; k++) {
				float f = 1f - Math.abs(k - 4) / 4.5f;
				g.fill(bx + k * 3, cy + 1, bx + k * 3 + 3, cy + ch - 1, RenderUtil.alpha(0xFFBFE0FF, a * act * 0.10f * f));
			}
			g.disableScissor();
		}
		RenderUtil.roundRing(g, cx, cy, cw, ch, r, RenderUtil.alpha(RenderUtil.mix(RING, RING_HOT, Math.max(hv, selected ? 1f : 0f)), a * ring));
		int tint = 0xFF000000 | Mth.hsvToRgb((System.identityHashCode(entry) & 1023) / 1023f, 0.45f, 1f);
		RenderUtil.roundRect(g, cx + 3, cy + 6, 2, Math.max(4, ch - 12), 1, RenderUtil.alpha(tint, a * (0.28f + 0.3f * act)));
		if (selected || hv > 0.02f) {
			int bh = Math.max(4, Math.round((ch - 12) * (selected ? 1f : hv)));
			RenderUtil.roundRect(g, cx + 3, cy + (ch - bh) / 2, 2, bh, 1, RenderUtil.alpha(BAR, a));
		}
	}

	/** Painel translucido atras da lista, com as bordas de cima e baixo esmaecendo. */
	public static void backdrop(GuiGraphics g, AbstractSelectionList<?> l) {
		int x = l.getX(), y = l.getY(), r = l.getRight(), b = l.getBottom();
		g.fill(x, y, r, b, 0x38000000);
		g.fillGradient(x, y, r, y + 10, 0x50000000, 0x00000000);
		g.fillGradient(x, b - 10, r, b, 0x00000000, 0x50000000);
	}

	/** Linhas finas azuis no topo e no pe da lista, no lugar das imagens de separador do jogo. */
	public static void separators(GuiGraphics g, AbstractSelectionList<?> l) {
		g.fill(l.getX(), l.getY() - 1, l.getRight(), l.getY(), RenderUtil.alpha(RING_HOT, 0.35f));
		g.fill(l.getX(), l.getBottom(), l.getRight(), l.getBottom() + 1, RenderUtil.alpha(RING_HOT, 0.35f));
	}
}
