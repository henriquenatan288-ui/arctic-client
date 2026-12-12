package com.witch.mixin;

import com.witch.render.GalaxyTools;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStackRenderState.class)
public class ItemStackRenderStateMixin {
	@Inject(method = "newLayer", at = @At("RETURN"), require = 0)
	private void witch$layer(CallbackInfoReturnable<ItemStackRenderState.LayerRenderState> cir) {
		// Marca a camada nova com o flag de Glow Items/galaxy (o LayerRenderStateMixin implementa o Flag, registrado no witch.mixins.json).
		if (!((Object) cir.getReturnValue() instanceof GalaxyTools.Flag f)) return;
		f.witch$setGalaxy(GalaxyTools.pendingKind);
		f.witch$setGlow(GalaxyTools.pendingGlow);
		f.witch$setCtx(GalaxyTools.pendingCtx);
	}
}
