package com.witch.mixin;

import com.witch.gui.ServerSidePanel;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lista de servidores encostada na esquerda; a direita fica o painel de detalhes (ver {@link ServerSidePanel}). */
@Mixin(JoinMultiplayerScreen.class)
public abstract class JoinMultiplayerScreenMixin {
	@Shadow protected ServerSelectionList serverSelectionList;

	@Inject(method = "init", at = @At("TAIL"), require = 0)
	private void witch$init(CallbackInfo ci) { witch$side(); }

	@Inject(method = "repositionElements", at = @At("TAIL"), require = 0)
	private void witch$repos(CallbackInfo ci) { witch$side(); }

	@org.spongepowered.asm.mixin.Unique
	private void witch$side() {
		if (serverSelectionList == null || !com.witch.Edition.visuals()) return;
		int sw = ((net.minecraft.client.gui.screens.Screen) (Object) this).width;
		int lw = Math.min(Math.max(330, sw * 45 / 100), sw - 120);
		serverSelectionList.setWidth(lw);
		serverSelectionList.setX(12);
		ServerSidePanel.list = serverSelectionList;
	}
}
