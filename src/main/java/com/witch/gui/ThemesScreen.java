package com.witch.gui;

import com.witch.module.GuiSettingsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Tela de temas: grade de cartoes com um mini preview (marca, interruptores e slider) na cor de cada tema. Clique aplica. */
public class ThemesScreen extends Screen {
	private static final String[] NAMES = {"Card Red", "Violet", "Snow", "White", "Sky", "Rose", "Mint", "Peach", "Coral",
			"Aqua", "Ember", "Indigo", "Azure", "Crimson", "Amber", "Pink", "Steel"};
	private static final int[] COLORS = {0xE01418, 0x9B30FF, 0xE6E6EC, 0xFFFFFF, 0x7CC0F5, 0xF4A0C0, 0x8CE6C0, 0xF5C080, 0xF58080,
			0x10F0C8, 0xF56A38, 0x7C30F5, 0x10B8F5, 0xC8081E, 0xF5B000, 0xF56CA0, 0x7C9CBC};
	private static final int GAP = 6;

	private float scroll, openAnim;
	private long lastNanos;

	public ThemesScreen() {
		super(Component.literal("Themes"));
	}

	@Override
	protected void init() {
		if (side() > 0) {
			int mh = Math.min(ph(), 230);
			try {
				var w = new net.minecraft.client.gui.components.PlayerSkinWidget(120, mh,
						Minecraft.getInstance().getEntityModels(), TitleSkin::skin);
				w.setX(px() + pw() + 10);
				w.setY(py() + (ph() - mh) / 2);
				this.addRenderableWidget(w);
			} catch (Throwable ignored) {
				// sem boneco
			}
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Largura reservada ao boneco ao lado do painel (0 se a tela for estreita). */
	private int side() { return this.width >= 560 ? 120 + 10 : 0; }
	private int pw() { return Math.min(this.width - 16 - side(), 400); }
	private int ph() { return Math.min(this.height - 16, 310); }
	private int px() { return (this.width - pw() - side()) / 2; }
	private int py() { return (this.height - ph()) / 2; }
	private int cols() { return pw() >= 330 ? 4 : 3; }
	private int cw() { return (pw() - 28 - GAP * (cols() - 1)) / cols(); }
	private int ch() { return Math.round(cw() * 0.72f); }
	private int gridTop() { return py() + 70; }
	private int gridBottom() { return py() + ph() - 8; }
	private int rows() { return (COLORS.length + cols() - 1) / cols(); }
	private int contentH() { return rows() * (ch() + GAP); }

	private int cx(int i) { return px() + 14 + (i % cols()) * (cw() + GAP); }
	private int cy(int i) { return gridTop() + (i / cols()) * (ch() + GAP) - Math.round(scroll); }

	private void clamp() {
		scroll = Mth.clamp(scroll, 0, Math.max(0, contentH() - (gridBottom() - gridTop())));
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		long now = System.nanoTime();
		float speed = lastNanos == 0 ? 1f : Math.min(3f, (now - lastNanos) / 16_666_667f);
		lastNanos = now;
		openAnim = Mth.lerp(Math.min(1f, speed * 0.25f), openAnim, 1f);
		float a = openAnim;
		try {
			this.renderBlurredBackground(g);
		} catch (Throwable ignored) {
		}
		g.fill(0, 0, this.width, this.height, RenderUtil.alpha(0xFF000000, 0.2f * a));
		clamp();

		int x = px(), y = py() + Math.round((1f - a) * 6f), w = pw(), h = ph();
		int dy = y - py();
		RenderUtil.roundRect(g, x, y, w, h, 12, RenderUtil.alpha(0xFF0C0808, 0.92f * a));
		Theme.ring(g, x, y, w, h, 12, RenderUtil.alpha(0x30FFFFFF, a));

		// cabecalho: botao voltar + titulo
		boolean backHov = RenderUtil.inside(mx, my, x + 14, y + 14, 26, 26);
		RenderUtil.roundRect(g, x + 14, y + 14, 26, 26, 8, RenderUtil.alpha(backHov ? 0xFF2A1C1C : 0xFF1A1212, a));
		Theme.ring(g, x + 14, y + 14, 26, 26, 8, RenderUtil.alpha(0x30FFFFFF, a));
		FontUtil.draw(g, "<", x + 14 + 13 - FontUtil.width("<") / 2, y + 14 + 9, RenderUtil.alpha(0xFFF3EFF0, a));
		FontUtil.draw(g, "Themes", x + 50, y + 13, RenderUtil.alpha(0xFFF3EFF0, a));
		Hud.text(g, "Pick a theme", x + 50, y + 27, RenderUtil.alpha(Hud.DIM, a));
		g.fill(x + 12, y + 48, x + w - 12, y + 49, RenderUtil.alpha(0x20FFFFFF, a));
		Hud.text(g, "THEME", x + 16, y + 56, RenderUtil.alpha(0xFF6B7078, a));

		int cur = Theme.main() & 0xFFFFFF;
		String tip = null;
		int tipX = 0, tipY = 0;
		int gt = gridTop() + dy, gb = gridBottom() + dy;
		g.enableScissor(x + 8, gt - 2, x + w - 8, gb);
		for (int i = 0; i < COLORS.length; i++) {
			int bx = cx(i), by = cy(i) + dy;
			if (by + ch() < gt || by > gb) continue;
			boolean over = RenderUtil.inside(mx, my, bx, by, cw(), ch()) && my >= gt && my < gb;
			boolean sel = COLORS[i] == cur;
			card(g, bx, by, cw(), ch(), COLORS[i] | 0xFF000000, over, sel, a);
			if (over) { tip = NAMES[i]; tipX = bx + cw() / 2; tipY = by + ch() / 2; }
		}
		g.disableScissor();
		for (var r : this.children()) {
			if (r instanceof net.minecraft.client.gui.components.PlayerSkinWidget sk) sk.render(g, mx, my, delta);
		}
		if (tip != null) {
			int tw = FontUtil.width(tip) + 12;
			RenderUtil.roundRect(g, tipX - tw / 2, tipY - 8, tw, 16, 6, RenderUtil.alpha(0xFF050303, 0.95f * a));
			Theme.ring(g, tipX - tw / 2, tipY - 8, tw, 16, 6, RenderUtil.alpha(0x40FFFFFF, a));
			FontUtil.draw(g, tip, tipX - FontUtil.width(tip) / 2, tipY - 4, RenderUtil.alpha(0xFFF3EFF0, a));
		}
	}

	private void card(GuiGraphics g, int x, int y, int w, int h, int c, boolean over, boolean sel, float a) {
		RenderUtil.roundRect(g, x, y, w, h, 7, RenderUtil.alpha(over ? 0xFF1C1414 : 0xFF140E0E, a));
		Theme.ring(g, x, y, w, h, 7, RenderUtil.alpha(sel ? 0xFFFFFFFF : over ? 0x60FFFFFF : 0x28FFFFFF, a));
		Hud.text(g, "CC", x + 7, y + 6, RenderUtil.alpha(c, a));
		RenderUtil.roundRect(g, x + w - 24, y + 6, 17, 6, 3, RenderUtil.alpha(c, a));
		int gray = RenderUtil.alpha(0xFF555560, a), white = RenderUtil.alpha(0xFFFFFFFF, a);
		int r1 = y + Math.round(h * 0.36f), r2 = r1 + 11;
		// linha 1: ligada
		RenderUtil.roundRect(g, x + 7, r1 + 1, 4, 4, 2, RenderUtil.alpha(c, a));
		RenderUtil.roundRect(g, x + 15, r1 + 2, w - 15 - 32, 2, 1, gray);
		RenderUtil.roundRect(g, x + w - 26, r1 - 1, 19, 8, 4, RenderUtil.alpha(c, a));
		RenderUtil.roundRect(g, x + w - 16, r1, 6, 6, 3, white);
		// linha 2: desligada
		RenderUtil.roundRect(g, x + 7, r2 + 1, 4, 4, 2, gray);
		RenderUtil.roundRect(g, x + 15, r2 + 2, w - 15 - 32, 2, 1, gray);
		RenderUtil.roundRect(g, x + w - 26, r2 - 1, 19, 8, 4, RenderUtil.alpha(0xFF3A3A44, a));
		RenderUtil.roundRect(g, x + w - 25, r2, 6, 6, 3, white);
		// slider
		int sy = y + h - 10, sw = w - 14;
		RenderUtil.roundRect(g, x + 7, sy, sw, 2, 1, RenderUtil.alpha(0xFF3A3A44, a));
		RenderUtil.roundRect(g, x + 7, sy, Math.round(sw * 0.62f), 2, 1, RenderUtil.alpha(c, a));
		RenderUtil.roundRect(g, x + 7 + Math.round(sw * 0.62f) - 3, sy - 2, 6, 6, 3, white);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (click.button() == 0) {
			double mx = click.x(), my = click.y();
			if (RenderUtil.inside(mx, my, px() + 14, py() + 14, 26, 26)) {
				back();
				return true;
			}
			if (my >= gridTop() && my < gridBottom()) {
				for (int i = 0; i < COLORS.length; i++) {
					if (RenderUtil.inside(mx, my, cx(i), cy(i), cw(), ch())) {
						GuiSettingsModule.setTheme(COLORS[i]);
						return true;
					}
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	private void back() {
		Minecraft.getInstance().setScreen(new SelectScreen());
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		scroll -= (float) (verticalAmount * 20.0);
		clamp();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
			back();
			return true;
		}
		if (input.key() == GLFW.GLFW_KEY_RIGHT_SHIFT) {
			this.onClose();
			return true;
		}
		return super.keyPressed(input);
	}
}
