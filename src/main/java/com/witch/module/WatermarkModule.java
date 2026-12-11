package com.witch.module;

import com.witch.gui.Hud;
import com.witch.gui.RenderUtil;
import com.witch.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Duas pilulas no canto superior esquerdo: nome + hora, e FPS | ping | modo de jogo. Substitui a logo do HUD quando ligado. */
public class WatermarkModule extends Module {
	private static WatermarkModule instance;
	private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

	public WatermarkModule() {
		super("Watermark", Category.HUD);
		instance = this;
	}

	/** Desenha e devolve true se estiver ligado (a logo antiga nao deve ser desenhada). */
	public static boolean drawHud(GuiGraphics g) {
		if (instance == null || !instance.isEnabled()) return false;
		Minecraft mc = Minecraft.getInstance();
		int h = Hud.rowH() + 3;
		int x = 5, y = 5;
		int main = Theme.main();

		String name = "Card";
		String time = LocalTime.now().format(HM);
		int w1 = Hud.tw(name) + 8 + Hud.tw(time) + 16;
		Hud.pill(g, x, y, w1, h, 1f);
		int ty = y + (h - Hud.th()) / 2;
		Hud.text(g, name, x + 7, ty, Hud.WHITE);
		Hud.text(g, time, x + 7 + Hud.tw(name) + 8, ty, Hud.DIM);

		String fps = String.valueOf(mc.getFps());
		String ms = "-";
		if (mc.player != null && mc.getConnection() != null && mc.getCurrentServer() != null) {
			var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			if (info != null) ms = String.valueOf(info.getLatency());
		} else if (mc.player != null) {
			ms = "0";
		}
		String mode = mc.getCurrentServer() != null ? "Multiplayer" : "Singleplayer";
		int y2 = y + h + 3;
		int w2 = Hud.tw(fps) + Hud.tw(" fps") + 10 + Hud.tw(ms) + Hud.tw(" ms") + 10 + Hud.tw(mode) + 16;
		Hud.pill(g, x, y2, w2, h, 1f);
		int cx = x + 7;
		Hud.text(g, fps, cx, y2 + (h - Hud.th()) / 2, Hud.WHITE);
		cx += Hud.tw(fps);
		Hud.text(g, " fps", cx, y2 + (h - Hud.th()) / 2, Hud.DIM);
		cx += Hud.tw(" fps") + 5;
		RenderUtil.roundRect(g, cx, y2 + 3, 1, h - 6, 0, 0x30FFFFFF);
		cx += 5;
		Hud.text(g, ms, cx, y2 + (h - Hud.th()) / 2, Hud.WHITE);
		cx += Hud.tw(ms);
		Hud.text(g, " ms", cx, y2 + (h - Hud.th()) / 2, Hud.DIM);
		cx += Hud.tw(" ms") + 5;
		RenderUtil.roundRect(g, cx, y2 + 3, 1, h - 6, 0, 0x30FFFFFF);
		cx += 5;
		Hud.text(g, mode, cx, y2 + (h - Hud.th()) / 2, Hud.DIM);
		// fio de cor do tema na pilula do nome
		RenderUtil.roundRect(g, x + 2, y + 4, 1, h - 8, 0, RenderUtil.alpha(main, 0.9f));
		return true;
	}
}
