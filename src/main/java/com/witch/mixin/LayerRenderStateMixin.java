package com.witch.mixin;

import com.witch.render.GalaxyTools;
import com.witch.render.GlowItems;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PORT 1.21.11: marca a camada (Flag) e, para Glow Items, troca o RenderType so durante o submit.
 * O submit guarda a referencia do RenderType no no de render, entao restaurar no fim e seguro.
 * Camadas de modelo especial (tridente, escudo...) e de atlas que nao e o de itens ficam como estao.
 */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public class LayerRenderStateMixin implements GalaxyTools.Flag {
	@Shadow private RenderType renderType;
	@Shadow private List<BakedQuad> quads;
	@Shadow private Object argumentForSpecialRendering;

	private int witch$galaxy;
	private boolean witch$glow;
	private RenderType witch$saved;

	@Override public boolean witch$glow() { return witch$glow; }
	@Override public void witch$setGlow(boolean v) { witch$glow = v; }
	@Override public int witch$galaxy() { return witch$galaxy; }
	@Override public void witch$setGalaxy(int v) { witch$galaxy = v; }

	@Inject(method = "submit", at = @At("HEAD"), require = 0)
	private void witch$swapIn(CallbackInfo ci) {
		witch$saved = null;
		if (!witch$glow || renderType == null || argumentForSpecialRendering != null || quads == null || quads.isEmpty()) return;
		try {
			if (!TextureAtlas.LOCATION_ITEMS.equals(quads.get(0).sprite().atlasLocation())) return;
			RenderType t = GlowItems.type();
			if (t == null) return;
			witch$saved = renderType;
			renderType = t;
		} catch (Throwable ignored) {
			witch$saved = null;
		}
	}

	@Inject(method = "submit", at = @At("RETURN"), require = 0)
	private void witch$swapOut(CallbackInfo ci) {
		if (witch$saved != null) {
			renderType = witch$saved;
			witch$saved = null;
		}
	}
}
