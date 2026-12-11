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
		int main = Theme.main();
		int rise = Math.round((1f - a) * 8f);
		for (int i = 0; i < 4; i++) {
			int x = tx(i), y = ty(i) + rise;
			boolean over = RenderUtil.inside(mx, my, x, y, t, t);
			hover[i] = Mth.lerp(Math.min(1f, speed * 0.3f), hover[i], over ? 1f : 0f);
			float h = hover[i];
			RenderUtil.roundRect(g, x, y, t, t, R, RenderUtil.alpha(RenderUtil.mix(0xFF0E0A0A, 0xFF1A0E10, h), (0.55f + 0.35f * h) * a));
			Theme.ring(g, x, y, t, t, R, RenderUtil.alpha(RenderUtil.mix(0x30FFFFFF, main, h), (0.5f + 0.5f * h) * a));
			int cx = x + t / 2, cy = y + t / 2 - 8;
			RenderUtil.glow(g, cx, cy, 34, RenderUtil.alpha(main, (0.16f + 0.30f * h) * a));
			int is = 18;
			CategoryIcons.drawSized(g, CATS[i], cx - is / 2, cy - is / 2, is, RenderUtil.alpha(0xFFFFFFFF, a));
			String s = NAMES[i];
			FontUtil.draw(g, s, cx - FontUtil.width(s) / 2, cy + is / 2 + 12, RenderUtil.alpha(0xFFF3EFF0, a));
		}

		// cartao central (recorte escuro em volta para "encaixar" nos blocos)
		int cw = 70, ch = 70;
		int ccx = this.width / 2, ccy = this.height / 2 + rise;
		RenderUtil.roundRect(g, ccx - cw / 2 - 5, ccy - ch / 2 - 5, cw + 10, ch + 10, 16, RenderUtil.alpha(0xFF050303, 0.85f * a));
		RenderUtil.roundRect(g, ccx - cw / 2, ccy - ch / 2, cw, ch, 12, RenderUtil.alpha(0xFF181212, 0.95f * a));
		Theme.ring(g, ccx - cw / 2, ccy - ch / 2, cw, ch, 12, RenderUtil.alpha(0x40FFFFFF, a));
		try {
			PlayerFaceRenderer.draw(g, TitleSkin.skin(), ccx - 16, ccy - 26, 32, RenderUtil.alpha(0xFFFFFFFF, a));
		} catch (Throwable ignored) {
			// sem cabeca
		}
		String nick = ModuleRow.fit(TitleSkin.nick(), cw - 8);
		FontUtil.draw(g, nick, ccx - FontUtil.width(nick) / 2, ccy + 12, RenderUtil.alpha(0xFFF2EEEF, a));
		String sub = "Card Client";
		FontUtil.draw(g, sub, ccx - FontUtil.width(sub) / 2, ccy + 24, RenderUtil.alpha(main, a));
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
		if (i == 2 || i == 3) {
			// Settings e Themes: ajustes do GUI (cor, opacidade, estilo); uma tela propria de temas fica para depois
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
