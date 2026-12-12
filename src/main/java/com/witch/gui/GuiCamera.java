package com.witch.gui;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/** Com o ClickGUI aberto a camera vai para a 3a pessoa (de frente) e mostra o jogador; ao fechar volta como estava. */
public final class GuiCamera {
	private GuiCamera() {}

	private static CameraType saved;

	public static void tick(Minecraft mc) {
		boolean want = mc.player != null && mc.level != null
				&& (mc.screen instanceof ClickGuiScreen || mc.screen instanceof MeteorGuiScreen || mc.screen instanceof CardGuiScreen);
		if (want && saved == null) {
			saved = mc.options.getCameraType();
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		} else if (!want && saved != null) {
			mc.options.setCameraType(saved);
			saved = null;
		}
	}
}
