package com.witch.gui;

import com.witch.module.Module;
import net.minecraft.client.gui.screens.Screen;

/** Escolhe o estilo do ClickGUI (GUI Settings): 1 = Witch (abas e barras), 2 = janelas por categoria. */
public final class ClickGui {
	private ClickGui() {}

	/** Abertura normal (tecla do ClickGUI): tela de selecao se estiver ligada, senao a lista direto. */
	public static Screen create() {
		return com.witch.module.GuiSettingsModule.selectScreen() ? new SelectScreen() : listDirect();
	}

	/** O ClickGUI em si (lista de modulos), no estilo escolhido. */
	public static Screen list(Module m) {
		return m == null ? listDirect() : create(m);
	}

	static Screen listDirect() {
		int st = com.witch.module.GuiSettingsModule.style();
		return st == 3 ? new CardGuiScreen() : st == 2 ? new MeteorGuiScreen() : new ClickGuiScreen();
	}

	public static Screen create(Module m) {
		int st = com.witch.module.GuiSettingsModule.style();
		return st == 3 ? new CardGuiScreen(m) : st == 2 ? new MeteorGuiScreen(m) : new ClickGuiScreen(m);
	}

	public static boolean isClickGui(Screen s) {
		return s instanceof SelectScreen || s instanceof ThemesScreen || s instanceof ClickGuiScreen || s instanceof MeteorGuiScreen || s instanceof CardGuiScreen;
	}
}
