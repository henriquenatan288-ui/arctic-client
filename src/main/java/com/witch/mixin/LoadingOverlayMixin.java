package com.witch.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tela inicial de carregamento do jogo (logo da Mojang): mantem a logo, troca o fundo vermelho pelo grafite do Witch,
 * a barra por uma fina e adiciona a marca do client. Usa so a fonte padrao (a Inter ainda nao carregou nessa etapa).
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	@Shadow
	private long fadeOutStart;

	@Shadow
	private float currentProgress;

	private long witch$t0 = 0L;

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void witch$brand(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
		if (!com.witch.Edition.visuals()) return;
		float fo = fadeOutStart > -1L ? (Util.getMillis() - fadeOutStart) / 1000.0f : -1.0f;
		float a = fo >= 1.0f ? 1.0f - Mth.clamp(fo - 1.0f, 0.0f, 1.0f) : 1.0f;
		if (a <= 0.02f) return;
		var mc = Minecraft.getInstance();
		int w = mc.getWindow().getGuiScaledWidth();
		int h = mc.getWindow().getGuiScaledHeight();
		long now = Util.getMillis();
		if (witch$t0 == 0L) witch$t0 = now;
		float exit = fo > 0f ? Mth.clamp(fo, 0f, 1f) : 0f;
		com.witch.gui.LoadingAnim.draw(g, w, h, (now - witch$t0) / 1000f, currentProgress, a, exit, now / 1000.0);
	}
}
