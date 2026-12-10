package com.witch.gui;

public final class Theme {
	private Theme() {}

	/** Cor de destaque escolhida em GUI Settings. */
	public static int accent() {
		return com.witch.module.GuiSettingsModule.accent();
	}

	/** Cor principal do ClickGUI (GUI Settings > Cor do ClickGUI), opaca. */
	public static int main() {
		return com.witch.module.GuiSettingsModule.guiColor() | 0xFF000000;
	}

	/** A cor principal escurecida (para fundos e faixas). */
	public static int mainDark() {
		int c = main();
		return 0xFF000000 | (((c >> 16 & 255) * 40 / 100) << 16) | (((c >> 8 & 255) * 40 / 100) << 8) | ((c & 255) * 40 / 100);
	}

	/** Contorno arredondado com a opacidade de moldura escolhida em GUI Settings (Menu opacity). */
	public static void ring(net.minecraft.client.gui.GuiGraphics g, int x, int y, int w, int h, int r, int argb) {
		int a = Math.round((argb >>> 24) * com.witch.module.GuiSettingsModule.menuOpacity());
		RenderUtil.roundRing(g, x, y, w, h, r, (a << 24) | (argb & 0xFFFFFF));
	}

	// Paleta unica (preto e vermelho): GUI, HUD, titulo e efeitos devem usar estes valores.
	// Sao constantes de compilacao: o javac inlina os valores, sem custo em runtime.
	public static final int SURFACE = 0xFF141010, SURFACE_HI = 0xFF1C1515, WELL = 0xFF0C0909;
	public static final int BORDER = 0xFF2A1A1A, BORDER_HI = 0xFF4A2626, TRACK = 0xFF2E1D1D;
	public static final int TXT_HI = 0xFFE2E4E8, TXT_MID = 0xFFB5B9C0, TXT_LOW = 0xFF8E939B, TXT_MUTE = 0xFF6B7078;
}