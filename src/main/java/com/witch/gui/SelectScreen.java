package com.witch.gui;

import com.witch.module.Category;
import com.witch.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Tela de selecao do Card Client: quatro blocos (Visuals, 3D Models, Settings, Themes) em volta de um cartao
 * central com a cabeca e o nick. Cada bloco leva ao ClickGUI ja na categoria certa. Tudo em escala nativa do GUI.
 */
public class SelectScreen extends Screen {
	private static final int GAP = 6, R = 14;
	private static final String[] NAMES = {"Visuals", "3D Models", "Settings", "Themes"};
	private static final Category[] CATS = {Category.VISUALS, Category.EFFECTS, Category.UTILITY, Category.AVATAR};

	private final float[] hover = new float[4];
	private float openAnim;
	private long lastNanos;

	public SelectScreen() {
		super(Component.literal("Card Client"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int tile() {
		return Math.max(70, Math.min(150, (Math.min(this.width, this.height) - 40 - GAP) / 2));
	}

	private int gx() { return (this.width - (tile() * 2 + GAP)) / 2; }
	private int gy() { return (this.height - (tile() * 2 + GAP)) / 2; }

	private int tx(int i) { return gx() + (i % 2) * (tile() + GAP); }
	private int ty(int i) { return gy() + (i / 2) * (tile() + GAP); }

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
		g.fill(0, 0, this.width, this.height, RenderUtil.alpha(0xFF000000, 0.25f * a));

		int t = tile();
		int cw = Math.round(t * 0.45f), ch = cw;
		int main = Theme.main();
		int rise = Math.round((1f - a) * 8f);
		for (int i = 0; i < 4; i++) {
			int x = tx(i), y = ty(i) + rise;
			boolean over = RenderUtil.inside(mx, my, x, y, t, t);
			hover[i] = Mth.lerp(Math.min(1f, speed * 0.3f), hover[i], over ? 1f : 0f);
			float h = hover[i];
			// bloco com o canto interno recortado (o cartao central encaixa ali): uniao de duas faixas arredondadas
			int fill = RenderUtil.alpha(RenderUtil.mix(0xFF0E0A0A, 0xFF1C1012, h), 0.94f * a);
			int n = cw / 2 + 6 + GAP / 2;
			boolean top = i < 2, left = i % 2 == 0;
			RenderUtil.roundRect(g, x, top ? y : y + n, t, t - n, R, fill);
			RenderUtil.roundRect(g, left ? x : x + n, y, t - n, t, R, fill);
			int cx = x + t / 2 + (left ? -6 : 6), cy = y + t / 2 + (top ? -14 : -2);
			RenderUtil.glow(g, cx, cy, 34, RenderUtil.alpha(main, (0.16f + 0.30f * h) * a));
			int is = 18;
			CategoryIcons.drawSized(g, CATS[i], cx - is / 2, cy - is / 2, is, RenderUtil.alpha(0xFFFFFFFF, a));
			String s = NAMES[i];
			FontUtil.draw(g, s, cx - FontUtil.width(s) / 2, cy + is / 2 + 12, RenderUtil.alpha(0xFFF3EFF0, a));
		}

		// cartao central (recorte escuro em volta para "encaixar" nos blocos)
		int ccx = this.width / 2, ccy = this.height / 2 + rise;
		RenderUtil.roundRect(g, ccx - cw / 2, ccy - ch / 2, cw, ch, 12, RenderUtil.alpha(0xFF181212, 0.97f * a));
		int fs = Math.max(16, cw / 2);
		try {
			PlayerFaceRenderer.draw(g, TitleSkin.skin(), ccx - fs / 2, ccy - ch / 2 + 5, fs, RenderUtil.alpha(0xFFFFFFFF, a));
		} catch (Throwable ignored) {
			// sem cabeca
		}
		String nick = ModuleRow.fit(TitleSkin.nick(), Math.round((cw - 6) / Hud.S));
		Hud.text(g, nick, ccx - Hud.tw(nick) / 2, ccy + ch / 2 - 2 * Hud.th() - 4, RenderUtil.alpha(0xFFF2EEEF, a));
		String sub = "Card Client";
		if (Hud.tw(sub) <= cw - 4) Hud.text(g, sub, ccx - Hud.tw(sub) / 2, ccy + ch / 2 - Hud.th() - 2, RenderUtil.alpha(main, a));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (click.button() == 0) {
			for (int i = 0; i < 4; i++) {
				if (RenderUtil.inside(click.x(), click.y(), tx(i), ty(i), tile(), tile())) {
					open(i);
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	private void open(int i) {
		Minecraft mc = Minecraft.getInstance();
		if (i == 3) {
			mc.setScreen(new ThemesScreen());
			return;
		}
		if (i == 2) {
			var m = ModuleManager.byName("GUI Settings");
			mc.setScreen(m != null ? ClickGui.list(m) : ClickGui.listDirect());
			return;
		}
		CardGuiScreen.focus(CATS[i]);
		mc.setScreen(ClickGui.listDirect());
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		if (input.key() == GLFW.GLFW_KEY_RIGHT_SHIFT) {
			this.onClose();
			return true;
		}
		return super.keyPressed(input);
	}
}
