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
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Carregamento do jogo (1.21.11): o fundo vermelho da Mojang (fill), a logo (2 blit) e a barra (drawProgressBar) deixam de
 * ser desenhados; no lugar entra a tela da carta (CardLoading). A logica do jogo (recarga, fade, setOverlay) continua a original.
 * O fade de saida dura 1 s: a nossa tela some junto com ele, revelando o menu por baixo.
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	@Shadow
	private long fadeOutStart;

	@Shadow
	private float currentProgress;

	private long witch$t0 = 0L;

	@Redirect(method = "render",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"), require = 0)
	private void witch$noFill(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
		if (com.witch.Edition.visuals()) return;
		g.fill(x1, y1, x2, y2, color);
	}

	@Redirect(method = "render",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"),
			require = 0)
	private void witch$noMojang(GuiGraphics g, com.mojang.blaze3d.pipeline.RenderPipeline pipe,
			net.minecraft.resources.Identifier tex, int x, int y, float u, float v, int w, int h, int rw, int rh, int tw, int th, int color) {
		if (com.witch.Edition.visuals()) return;
		g.blit(pipe, tex, x, y, u, v, w, h, rw, rh, tw, th, color);
	}

	@Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true, require = 0)
	private void witch$bar(GuiGraphics g, int minX, int minY, int maxX, int maxY, float alpha, CallbackInfo ci) {
		if (!com.witch.Edition.visuals()) return;
		ci.cancel();
	}

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void witch$brand(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
		if (!com.witch.Edition.visuals()) return;
		float fo = fadeOutStart > -1L ? (Util.getMillis() - fadeOutStart) / 1000.0f : -1.0f;
		float a = fo >= 0.0f ? 1.0f - Mth.clamp(fo, 0.0f, 1.0f) : 1.0f;
		if (a <= 0.02f) return;
		g.nextStratum(); // acima de tudo que o jogo desenhou (o menu por baixo durante o fade)
		var mc = Minecraft.getInstance();
		int w = mc.getWindow().getGuiScaledWidth();
		int h = mc.getWindow().getGuiScaledHeight();
		long now = Util.getMillis();
		if (witch$t0 == 0L) witch$t0 = now;
		float exit = fo > 0f ? Mth.clamp(fo, 0f, 1f) : 0f;
		com.witch.gui.LoadingAnim.draw(g, w, h, (now - witch$t0) / 1000f, currentProgress, a, exit, now / 1000.0);
	}
}
