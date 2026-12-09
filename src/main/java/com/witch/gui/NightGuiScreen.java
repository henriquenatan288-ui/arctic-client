package com.witch.gui;

import com.witch.config.Config;
import com.witch.module.Category;
import com.witch.module.Module;
import com.witch.module.ModuleManager;
import com.witch.setting.IntSetting;
import com.witch.setting.Setting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * ClickGUI do Night Client: janela escura translucida sobre o mundo desfocado, barra lateral de categorias com
 * icones, busca no topo e lista de modulos em texto limpo (os ligados ganham uma barra clara). Toque no modulo liga
 * ou desliga; a seta (ou botao direito) abre os ajustes.
 *
 * Tudo e desenhado na escala nativa do GUI (sem pose.scale): foi a escala fracionada do ClickGUI anterior que
 * deixava o texto pixelado.
 */
public class NightGuiScreen extends Screen {
	private static final int SIDE_W = 112, ROW_H = 18, GAP = 2, PAD = 8, R = 10, SEARCH_H = 18, CAT_H = 20, CAT_GAP = 2;
	private static final int BODY = 0xFF0C0D10, WHITE = 0xFFFFFFFF;

	private static final float SC = 0.8f; // texto menor (fonte de alta resolucao: escala sem pixelar)

	private static final Category[] CATS = Category.values();
	private static Category current = CATS[0];
	private static final Set<Module> EXPANDED = new HashSet<>();
	private static final Map<Module, Float> EXP = new HashMap<>();

	private String search = "";
	private boolean searchFocused;
	private float scroll, openAnim;
	private long lastNanos;
	private Module tipNow;
	private Object tipLast;
	private long tipSince;

	private Runnable deferred;
	private boolean moved, scrolling;
	private double pressY;
	private float scrollStart;
	private IntSetting dragInt;
	private int dragIx, dragIw;

	public NightGuiScreen() {
		this(null);
	}

	public NightGuiScreen(Module openSettings) {
		super(Component.literal("Night Client"));
		if (openSettings != null) {
			current = openSettings.category;
			EXPANDED.add(openSettings);
			EXP.put(openSettings, 1f);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ---------- geometria ----------

	private int ww() { return Math.min(this.width - 16, 470); }
	private int wh() { return Math.min(this.height - 16, 320); }
	private int wx() { return (this.width - ww()) / 2; }
	private int wy() { return (this.height - wh()) / 2; }
	private int cx() { return wx() + SIDE_W + PAD; }
	private int cw() { return ww() - SIDE_W - 2 * PAD; }
	private int searchY() { return wy() + PAD; }
	private int listY() { return searchY() + SEARCH_H + 6; }
	private int listH() { return wy() + wh() - PAD - listY(); }
	private int catY(int i) { return wy() + 34 + i * (CAT_H + CAT_GAP); }

	private List<Module> list() {
		if (search.isEmpty()) return ModuleManager.byCategory(current);
		String q = search.toLowerCase(Locale.ROOT);
		List<Module> out = new ArrayList<>();
		for (Module m : ModuleManager.all()) if (m.name.toLowerCase(Locale.ROOT).contains(q)) out.add(m);
		return out;
	}

	private static float expAnim(Module m) {
		return EXP.getOrDefault(m, 0f);
	}

	private int settingsH(Module m) {
		int h = 6;
		for (Setting s : m.settings()) h += SettingRenderer.height(s, cw());
		return h;
	}

	private int blockH(Module m) {
		return ROW_H + GAP + Math.round(settingsH(m) * expAnim(m));
	}

	private int contentH() {
		int h = 0;
		for (Module m : list()) h += blockH(m);
		return h;
	}

	private void clampScroll() {
		scroll = Mth.clamp(scroll, 0, Math.max(0, contentH() - listH()));
	}

	/** Texto reduzido com a fonte hi-res, com y = topo da caixa e h = altura da caixa onde centraliza. */
	private static void txt(GuiGraphics g, String t, int x, int y, int h, int color) {
		float ty = y + (h - FontUtil.height() * SC) / 2f;
		g.pose().pushMatrix();
		g.pose().translate(x, ty);
		g.pose().scale(SC, SC);
		FontUtil.drawHi(g, t, 0, 0, color);
		g.pose().popMatrix();
	}

	private static int tw(String t) {
		return Math.round(FontUtil.width(t) * SC);
	}

	private static String fitS(String t, int maxW) {
		return ModuleRow.fit(t, Math.round(maxW / SC));
	}

	// ---------- desenho ----------

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		long now = System.nanoTime();
		float speed = lastNanos == 0 ? 1f : Math.min(3f, (now - lastNanos) / 16_666_667f);
		lastNanos = now;
		openAnim = Mth.lerp(Math.min(1f, speed * com.witch.module.GuiAnimationModule.rate()), openAnim, 1f);
		float a = openAnim;
		try {
			this.renderBlurredBackground(g);
		} catch (Throwable ignored) {
		}
		g.fill(0, 0, this.width, this.height, RenderUtil.alpha(0xFF000000, 0.10f * a));
		tipNow = null;
		int fh = FontUtil.height();
		int accent = Theme.accent() | 0xFF000000;

		for (Map.Entry<Module, Float> e : EXP.entrySet()) {
			float t = EXPANDED.contains(e.getKey()) ? 1f : 0f;
			e.setValue(Mth.lerp(Math.min(1f, speed * 0.35f), e.getValue(), t));
		}
		for (Module m : EXPANDED) EXP.putIfAbsent(m, 0f);

		int wx = wx(), wy = wy() + Math.round((1f - a) * 6f), ww = ww(), wh = wh();
		int dy = wy - wy();

		// janela: preto translucido, contorno fino e uma faixa mais escura na lateral
		RenderUtil.roundRect(g, wx, wy, ww, wh, R, RenderUtil.alpha(BODY, 0.46f * a));
		RenderUtil.roundRect(g, wx + 4, wy + 4, SIDE_W - 8, wh - 8, R - 2, RenderUtil.alpha(WHITE, 0.03f * a));
		RenderUtil.roundRing(g, wx, wy, ww, wh, R, RenderUtil.alpha(WHITE, 0.22f * a));

		// marca
		Minimal.spaced(g, "NIGHT", wx + 14, wy + 13, 0.8f, 2.5f, WHITE, 0.92f * a, false);

		// categorias
		for (int i = 0; i < CATS.length; i++) {
			int iy = catY(i) + dy;
			boolean sel = search.isEmpty() && CATS[i] == current;
			boolean hov = RenderUtil.inside(mx, my, wx + 6, iy, SIDE_W - 12, CAT_H);
			if (sel) {
				RenderUtil.roundRect(g, wx + 6, iy, SIDE_W - 12, CAT_H, 7, RenderUtil.alpha(WHITE, 0.14f * a));
				RenderUtil.roundRing(g, wx + 6, iy, SIDE_W - 12, CAT_H, 7, RenderUtil.alpha(WHITE, 0.30f * a));
			}
			else if (hov) RenderUtil.roundRect(g, wx + 6, iy, SIDE_W - 12, CAT_H, 7, RenderUtil.alpha(WHITE, 0.07f * a));
			int col = sel ? WHITE : (hov ? Theme.TXT_HI : Theme.TXT_MID);
			CategoryIcons.drawSized(g, CATS[i], wx + 13, iy + (CAT_H - 13) / 2, 13, RenderUtil.alpha(col, a));
			txt(g, fitS(CATS[i].label, SIDE_W - 44), wx + 32, iy, CAT_H, RenderUtil.alpha(col, a));
		}
		g.fill(wx + SIDE_W, wy + 10, wx + SIDE_W + 1, wy + wh - 10, RenderUtil.alpha(WHITE, 0.16f * a));

		// busca
		int cx = cx(), cw = cw(), sy = searchY() + dy;
		RenderUtil.roundRect(g, cx, sy, cw, SEARCH_H, 7, RenderUtil.alpha(WHITE, 0.08f * a));
		RenderUtil.roundRing(g, cx, sy, cw, SEARCH_H, 7, RenderUtil.alpha(WHITE, (searchFocused ? 0.45f : 0.18f) * a));
		CategoryIcons.blit(g, CategoryIcons.SEARCH, cx + 7, sy + (SEARCH_H - 9) / 2, 9, RenderUtil.alpha(Theme.TXT_LOW, a));
		String shown;
		int scol;
		if (search.isEmpty() && !searchFocused) {
			shown = "Search all modules...";
			scol = Theme.TXT_LOW;
		} else {
			shown = search + (searchFocused && (System.currentTimeMillis() / 500) % 2 == 0 ? "|" : "");
			scol = WHITE;
		}
		txt(g, fitS(shown, cw - 28), cx + 20, sy, SEARCH_H, RenderUtil.alpha(scol, a));

		// modulos
		int ly = listY() + dy, lh = listH();
		clampScroll();
		g.enableScissor(cx - 2, ly, cx + cw + 2, ly + lh);
		int ry = ly - Math.round(scroll);
		List<Module> mods = list();
		for (Module m : mods) {
			int blk = blockH(m);
			if (ry + blk >= ly && ry <= ly + lh) row(g, m, cx, ry, cw, mx, my, a, speed, ly, lh, accent);
			ry += blk;
		}
		if (mods.isEmpty()) {
			String none = "No modules";
			txt(g, none, cx + (cw - tw(none)) / 2, ly + 14, 12, RenderUtil.alpha(Theme.TXT_LOW, a));
		}
		g.disableScissor();
		int total = contentH();
		if (total > lh) {
			int th = Math.max(14, Math.round(lh * (lh / (float) total)));
			float f = scroll / Math.max(1, total - lh);
			RenderUtil.roundRect(g, cx + cw + 1, ly + Math.round((lh - th) * f), 2, th, 1, RenderUtil.alpha(WHITE, 0.30f * a));
		}

		// dica do modulo (descricao), depois de 450 ms de hover
		Object key = tipNow;
		if (key != tipLast) { tipLast = key; tipSince = System.currentTimeMillis(); }
		if (tipNow != null && com.witch.module.GuiSettingsModule.tooltips() && System.currentTimeMillis() - tipSince > 450) {
			String d = ModuleDescriptions.of(tipNow.name);
			if (d != null && !d.isEmpty()) {
				int tw = Math.min(this.width - 16, FontUtil.width(d) + 12);
				int th = fh + 8;
				int tx = Mth.clamp(mx + 10, 6, this.width - tw - 6);
				int ty = Mth.clamp(my + 12, 6, this.height - th - 6);
				RenderUtil.roundRect(g, tx, ty, tw, th, 5, RenderUtil.alpha(0xFF0A0B0E, 0.96f * a));
				RenderUtil.roundRing(g, tx, ty, tw, th, 5, RenderUtil.alpha(WHITE, 0.12f * a));
				FontUtil.draw(g, ModuleRow.fit(d, tw - 10), tx + 6, ty + 4, RenderUtil.alpha(Theme.TXT_HI, a));
			}
		}
	}

	private void row(GuiGraphics g, Module m, int x, int ry, int w, int mx, int my, float a, float speed, int clipY, int clipH, int accent) {
		int fh = FontUtil.height();
		boolean hover = RenderUtil.inside(mx, my, x, ry, w, ROW_H) && my >= clipY && my < clipY + clipH;
		m.toggleAnim = Mth.lerp(Math.min(1f, speed * 0.3f), m.toggleAnim, m.isEnabled() ? 1f : 0f);
		m.hoverAnim = Mth.lerp(Math.min(1f, speed * 0.3f), m.hoverAnim, hover ? 1f : 0f);
		float t = m.toggleAnim;
		// ligado: barra clara (como na referencia); passar o mouse: barra bem leve
		float bar = Math.max(0.16f * t, 0.06f * m.hoverAnim);
		if (bar > 0.005f) {
			RenderUtil.roundRect(g, x, ry, w, ROW_H, 6, RenderUtil.alpha(WHITE, bar * a));
			RenderUtil.roundRing(g, x, ry, w, ROW_H, 6, RenderUtil.alpha(WHITE, Math.max(0.32f * t, 0.10f * m.hoverAnim) * a));
		}
		int col = RenderUtil.mix(Theme.TXT_MID, WHITE, Math.max(t, m.hoverAnim * 0.7f));
		txt(g, fitS(m.name, w - 34), x + 9, ry, ROW_H, RenderUtil.alpha(col, a));
		boolean has = !m.settings().isEmpty();
		if (has) {
			boolean open = EXPANDED.contains(m);
			String arrow = open ? "v" : ">";
			txt(g, arrow, x + w - 13 - tw(arrow) / 2, ry, ROW_H, RenderUtil.alpha(Theme.TXT_LOW, a));
		}
		if (hover) tipNow = m;

		float e = expAnim(m);
		if (e > 0.01f) {
			int hh = Math.round(settingsH(m) * e);
			int sy0 = ry + ROW_H + 1;
			g.enableScissor(x, Math.max(sy0, clipY), x + w, Math.min(sy0 + hh, clipY + clipH));
			RenderUtil.roundRect(g, x, sy0, w, Math.max(2, hh - 2), 6, RenderUtil.alpha(0xFF000000, 0.32f * a));
			int sy = sy0 + 3;
			for (Setting s : m.settings()) {
				int sh = SettingRenderer.height(s, w);
				SettingRenderer.shortLabels = true;
				SettingRenderer.accentColor = accent;
				SettingRenderer.flat = true;
				try {
					SettingRenderer.draw(g, s, x, sy, w, sh, a, 0f);
				} finally {
					SettingRenderer.shortLabels = false;
					SettingRenderer.accentColor = 0xFFFFFFFF;
					SettingRenderer.flat = false;
				}
				sy += sh;
			}
			g.disableScissor();
		}
	}

	// ---------- entrada ----------

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		double mx = click.x(), my = click.y();
		int button = click.button();
		deferred = null;
		moved = false;
		scrolling = false;
		dragInt = null;
		searchFocused = RenderUtil.inside(mx, my, cx(), searchY(), cw(), SEARCH_H);
		if (searchFocused) return true;
		for (int i = 0; i < CATS.length; i++) {
			if (RenderUtil.inside(mx, my, wx() + 6, catY(i), SIDE_W - 12, CAT_H)) {
				current = CATS[i];
				search = "";
				scroll = 0f;
				return true;
			}
		}
		int cx = cx(), cw = cw(), ly = listY(), lh = listH();
		if (!RenderUtil.inside(mx, my, cx, ly, cw, lh)) return super.mouseClicked(click, doubled);
		pressY = my;
		int ry = ly - Math.round(scroll);
		for (Module m : list()) {
			int blk = blockH(m);
			if (my >= ry && my < ry + blk) {
				if (my < ry + ROW_H) {
					boolean arrow = mx >= cx + cw - 26 && !m.settings().isEmpty();
					if (button == 1 || arrow) {
						if (!m.settings().isEmpty()) deferred = () -> toggleExpand(m);
					} else if (button == 0) {
						deferred = () -> { m.toggle(); Config.save(); };
					}
				} else {
					int sy = ry + ROW_H + 4;
					for (Setting s : m.settings()) {
						int sh = SettingRenderer.height(s, cw);
						if (my >= sy && my < sy + sh) {
							Runnable[] pend = new Runnable[1];
							IntSetting di = SettingRenderer.click(s, cx, sy, cw, sh, mx, my, FontUtil.height(), pend);
							Runnable clr = button == 1 ? SettingRenderer.clearAction(s) : null;
							if (clr != null) pend[0] = clr;
							if (di != null) {
								dragInt = di;
								dragIx = cx + 7;
								dragIw = cw - 14;
								Config.save();
							} else if (pend[0] != null) {
								deferred = pend[0];
							}
							break;
						}
						sy += sh;
					}
				}
				break;
			}
			ry += blk;
		}
		if (dragInt == null && !SettingRenderer.dragging()) {
			scrolling = true;
			scrollStart = scroll;
		}
		return true;
	}

	private void toggleExpand(Module m) {
		if (!EXPANDED.remove(m)) EXPANDED.add(m);
		EXP.putIfAbsent(m, 0f);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		double mx = click.x(), my = click.y();
		if (dragInt != null) {
			dragInt.setFraction((float) ((mx - dragIx) / Math.max(1, dragIw)));
			return true;
		}
		if (SettingRenderer.dragging()) {
			SettingRenderer.drag(mx, my);
			return true;
		}
		if (scrolling) {
			double dy = my - pressY;
			if (moved || Math.abs(dy) > 3) {
				moved = true;
				deferred = null;
				scroll = scrollStart - (float) dy;
				clampScroll();
			}
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		boolean was = dragInt != null || scrolling || SettingRenderer.dragging();
		if (dragInt != null) Config.save();
		SettingRenderer.release();
		if (deferred != null && !moved) deferred.run();
		deferred = null;
		dragInt = null;
		scrolling = false;
		return was || super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		scroll -= (float) (verticalAmount * 18.0);
		clampScroll();
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent input) {
		int cp = input.codepoint();
		if (searchFocused && cp >= 32 && cp != 127 && search.length() < 24) {
			search += new String(Character.toChars(cp));
			scroll = 0f;
			return true;
		}
		return super.charTyped(input);
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		int key = input.key();
		if (ModuleManager.captureKey(key)) return true;
		if (searchFocused) {
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!search.isEmpty()) search = search.substring(0, search.length() - 1);
				scroll = 0f;
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				searchFocused = false;
				return true;
			}
		}
		if (key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
			this.onClose();
			return true;
		}
		return super.keyPressed(input);
	}
}
