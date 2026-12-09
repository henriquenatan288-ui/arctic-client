package com.witch.mixin;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.witch.render.HeldLight;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Luz na mao (opcao simples): o 4o float do UBO do lightmap e o NightVisionFactor (conferido no bytecode de
 * LightTexture.updateLightTexture e em lightmap.fsh). Sobe-o de leve enquanto se segura um bloco que emite luz.
 * require = 0: se nao casar, o jogo segue normal.
 */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
	@Redirect(method = "updateLightTexture",
			at = @At(value = "INVOKE",
					target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;",
					ordinal = 3),
			require = 0)
	private Std140Builder witch$heldLight(Std140Builder b, float nightVision) {
		return b.putFloat(Math.max(nightVision, HeldLight.boost()));
	}
}
