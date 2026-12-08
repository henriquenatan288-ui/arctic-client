package com.witch.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;

/** Painel de vidro a direita da lista de servidores: detalhes do servidor selecionado. */
public final class ServerSidePanel {
	public static ServerSelectionList list;

	private ServerSidePanel() {}

	public static void draw(GuiGraphics g, int screenW) {
		ServerSelectionList l = list;
		if (l == null) return;
		int x = l.getX() + l.getWidth() + 14, y = l.getY() + 6;
		int w = screenW - x - 12, h = Math.min(l.getHeight() - 12, 170);
		if (w < 90 || h < 60) return;
		ListStyle.panel(g, "serverinfo", x, y, w, h, 1f, 0f);
		int pad = 12, tx = x + pad, tw = w - pad * 2, fh = FontUtil.height();
		int ty = y + pad;
		ServerData d = l.getSelected() instanceof ServerSelectionList.OnlineServerEntry oe ? oe.getServerData() : null;
		if (d == null) {
			FontUtil.draw(g, "Selecione um servidor", tx, ty, 0xFF8C93A6);
			return;
		}
		FontUtil.draw(g, ModuleRow.fit(d.name, tw), tx, ty, 0xFFF2F5FF);
		ty += fh + 3;
		FontUtil.draw(g, ModuleRow.fit(d.ip, tw), tx, ty, 0xFF8C93A6);
		ty += fh + 8;
		g.fill(tx, ty, tx + tw, ty + 1, 0x22FFFFFF);
		ty += 7;
		if (d.motd != null) {
			for (String line : d.motd.getString().split("\n", 3)) {
				if (ty > y + h - fh * 3) break;
				FontUtil.draw(g, ModuleRow.fit(line, tw), tx, ty, 0xFFD2D8EA);
				ty += fh + 2;
			}
		}
		ty = y + h - pad - fh * 2 - 3;
		String st = d.status != null ? d.status.getString() : "";
		if (!st.isEmpty()) FontUtil.draw(g, ModuleRow.fit(st, tw), tx, ty, 0xFF63D8FF);
		ty += fh + 3;
		String info = (d.ping > 0 ? d.ping + " ms" : "...") + (d.version != null && !d.version.getString().isEmpty()
				? "  |  " + d.version.getString() : "");
		FontUtil.draw(g, ModuleRow.fit(info, tw), tx, ty, 0xFF8C93A6);
	}
}
