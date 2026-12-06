package com.witch.mixin;

import com.witch.module.ForceSkinModule;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Force Skin: todo caminho de skin (entidade, mao, tab list) passa por PlayerInfo.getSkin(). */
@Mixin(PlayerInfo.class)
public abstract class PlayerInfoSkinMixin {
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true, require = 0)
	private void witch$forceSkin(CallbackInfoReturnable<PlayerSkin> cir) {
		try {
			PlayerSkin forced = ForceSkinModule.override((PlayerInfo) (Object) this, cir.getReturnValue());
			if (forced != null) cir.setReturnValue(forced);
		} catch (Throwable ignored) {
			// nunca derruba a renderizacao por causa da skin
		}
	}
}
