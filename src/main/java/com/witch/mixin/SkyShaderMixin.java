package com.witch.mixin;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.witch.module.SkyModule;
import com.witch.render.PlasmaSky;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ceu de plasma ou Slim Sky (1.21.11): no lugar do disco do ceu; a metade de baixo e desenhada por nos tambem. */
@Mixin(SkyRenderer.class)
public abstract class SkyShaderMixin {
	@Shadow @Final
	private GpuBuffer topSkyBuffer;

	@Inject(method = "renderSkyDisc(I)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void witch$plasma(int color, CallbackInfo ci) {
		int c = SkyModule.plasmaColor();
		if (c != 0 && PlasmaSky.draw(topSkyBuffer, c, false)) {
			PlasmaSky.draw(topSkyBuffer, c, true);
			ci.cancel();
			return;
		}
		int s = SkyModule.slimColor();
		if (s != 0 && PlasmaSky.drawSlim(topSkyBuffer, s, false)) {
			PlasmaSky.drawSlim(topSkyBuffer, s, true);
			ci.cancel();
		}
	}

	/** Com plasma ou slim, o disco escuro de baixo do jogo some: a metade de baixo ja e desenhada por nos. */
	@Inject(method = "renderDarkDisc()V", at = @At("HEAD"), cancellable = true, require = 0)
	private void witch$noDark(CallbackInfo ci) {
		if (SkyModule.customSky()) ci.cancel();
	}
}
