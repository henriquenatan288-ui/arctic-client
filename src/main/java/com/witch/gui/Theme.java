package com.witch.gui;

public final class Theme {
	private Theme() {}

	/** Cor de destaque escolhida em GUI Settings. */
	public static int accent() {
		return com.witch.module.GuiSettingsModule.accent();
	}

	// Paleta unica (cinza frio): GUI, HUD, titulo e efeitos devem usar estes valores.
	// Sao constantes de compilacao: o javac inlina os valores, sem custo em runtime.
	public static final int SURFACE = 0xFF16191E, SURFACE_HI = 0xFF1D2025, WELL = 0xFF0F1114;
	public static final int BORDER = 0xFF262A31, BORDER_HI = 0xFF3A3F47, TRACK = 0xFF2A2E35;
	public static final int TXT_HI = 0xFFE2E4E8, TXT_MID = 0xFFB5B9C0, TXT_LOW = 0xFF8E939B, TXT_MUTE = 0xFF6B7078;
}