package com.witch.mixin;

import com.witch.module.BlockOutlineModule;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Troca cor e espessura do contorno do bloco mirado (o jogo desenha com submitHitOutline). */
@Mixin(LevelRenderer.class)
public abstract class BlockOutlineMixin {
	private static final String HIT = "Lnet/minecraft/client/renderer/LevelRenderer;renderHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;DDDLnet/minecraft/client/renderer/state/BlockOutlineRenderState;IF)V";

	@ModifyArg(method = "renderBlockOutline", at = @At(value = "INVOKE", target = HIT), index = 6, require = 0)
	private int witch$color(int c) {
		return BlockOutlineModule.active() && (c >>> 24) != 0xFF ? BlockOutlineModule.argb() : c;
	}

	@ModifyArg(method = "renderBlockOutline", at = @At(value = "INVOKE", target = HIT), index = 7, require = 0)
	private float witch$width(float w) {
		return BlockOutlineModule.active() ? BlockOutlineModule.lineWidth() : w;
	}

	/** Smart-culling: trata como spectator pra nao ficar preto dentro de bloco (Freecam/FreeLook). */
	@org.spongepowered.asm.mixin.injection.Redirect(method = "renderLevel",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"), require = 0)
	private boolean witch$spectatorForCull(net.minecraft.client.player.LocalPlayer player) {
		return player.isSpectator() || com.witch.module.FreecamModule.active() || com.witch.module.FreeLookModule.active();
	}
}
