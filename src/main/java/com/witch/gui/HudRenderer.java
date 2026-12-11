package com.witch.gui;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;


/** HUD enxuto: marca d'agua discreta e lista de modulos ativos (mais larga em cima), com entrada/saida animada. */
public final class HudRenderer {
	private HudRenderer() {}

	public static void extract(GuiGraphics g, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (ClickGui.isClickGui(mc.screen) || mc.screen instanceof ModuleEditorScreen) return;
		Hud.begin();
		com.witch.module.AntiVanishModule.drawHud(g);
		com.witch.module.SusChunkFinderModule.drawHud(g);
		com.witch.module.TracersModule.drawHud(g);
		com.witch.module.EntityAlertModule.drawHud(g);
		com.witch.module.SusSoloFinderModule.drawHud(g);
		com.witch.module.CoordsHudModule.drawHud(g);
		com.witch.module.SpotifyModule.drawHud(g);
		com.witch.module.ArmorHudModule.drawHud(g);
		com.witch.module.WaypointsModule.drawHud(g);
		com.witch.module.ModuleListModule.drawHud(g);
		com.witch.module.InfoModules.drawAll(g);
		com.witch.module.InfoModules.Keystrokes.drawHud(g);
		com.witch.module.InfoModules.HitMarker.drawHud(g);
		com.witch.module.InfoModules.LowHealthAlert.drawHud(g);
		Toasts.draw(g);

		if (com.witch.module.WatermarkModule.drawHud(g)) return;
		int x = 5 + HudLayout.dx("modules");
		int y = 5 + HudLayout.dy("modules");
		int top = y;
		int lw = 26;
		WitchLogo.draw(g, x, y, lw, 0.9f);
		HudLayout.report("modules", x, top, lw, WitchLogo.height(lw));
	}
}
