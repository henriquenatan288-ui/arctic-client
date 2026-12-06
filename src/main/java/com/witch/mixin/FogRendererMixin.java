package com.witch.mixin;

import com.witch.module.FogModule;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * 1.21.11: a nevoa e montada dentro de FogRenderer e enviada ao shader por updateBuffer, que recebe a cor (Vector4f) e
 * os seis raios. Aqui so a cor e alterada (in-place, antes de ir para o buffer); a densidade (raios) ainda nao e portada.
 */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	@Inject(method = "updateBuffer", at = @At("HEAD"), require = 0)
	private void witch$fogColor(ByteBuffer buf, int offset, Vector4f color, float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		FogModule.tint(color);
		com.witch.module.SkyModule.applyFog(color);
	}
}
