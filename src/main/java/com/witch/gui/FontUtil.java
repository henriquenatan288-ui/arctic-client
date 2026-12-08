package com.witch.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

public final class FontUtil {
	// Inter (TrueType) LIGADA por padrao; se falhar, o jogo cai na fonte normal (provider de referencia). F9 liga/desliga.
	private static volatile boolean custom = true;

	private static final Style CUSTOM_STYLE =
			Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("witch", "inter")));

	private static final Style HI_STYLE =
			Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("witch", "inter_hi")));

	/** Texto ampliado por escala de pose: usa o atlas de alta resolucao (oversample 12) para nao pixelar. */
	public static void drawHi(GuiGraphics g, String s, int x, int y, int color) {
		g.drawString(Minecraft.getInstance().font,
				Component.literal(s).setStyle(custom ? HI_STYLE : Style.EMPTY), x, y, color, false);
	}

	public static boolean isCustom() {
		return custom;
	}

	public static void setCustom(boolean v) {
		custom = v;
	}

	private FontUtil() {}

	public static Component text(String s) {
		return Component.literal(s).setStyle(custom ? CUSTOM_STYLE : Style.EMPTY);
	}

	public static void draw(GuiGraphics g, String s, int x, int y, int color) {
		g.drawString(Minecraft.getInstance().font, text(s), x, y, color, false);
	}

	public static int width(String s) {
		return Minecraft.getInstance().font.width(text(s));
	}

	public static int height() {
		return Minecraft.getInstance().font.lineHeight;
	}
}