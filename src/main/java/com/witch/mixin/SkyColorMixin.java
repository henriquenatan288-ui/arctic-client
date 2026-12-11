package com.witch.mixin;

import com.witch.module.SkyModule;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.11: o estado do ceu e preenchido em SkyRenderer.extractRenderState (na 26.x o metodo se chamava render).
 * Aqui so muda cor do ceu e brilho das estrelas depois do jogo preencher o estado (sem shader).
 */
@Mixin(SkyRenderer.class)
public abstract class SkyColorMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/state/SkyRenderState;)V",
			at = @At("RETURN"), require = 0)
	private void witch$sky(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
		SkyModule.apply(state);
	}
}
