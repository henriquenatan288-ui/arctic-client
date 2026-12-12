package com.witch.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.witch.render.GalaxyTools;
import com.witch.render.GlowItems;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * PORT 1.21.11: marca a camada (Flag) e, para Glow Items, desenha o CONTORNO POR FORA do item: antes do item normal,
 * submete copias da silhueta (shader de cor solida) deslocadas em volta no plano do sprite e um pouco para tras
 * (para o item sempre ganhar o teste de profundidade). Bytecode conferido: LayerRenderState.submit chama
 * SubmitNodeCollector.submitItem(PoseStack, ItemDisplayContext, III, int[], List, RenderType, FoilType) ja com a
 * transformacao do item aplicada na pose, entao o deslocamento e no espaco do proprio item.
 */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public class LayerRenderStateMixin implements GalaxyTools.Flag {
	private static final int COPIES = 12;

	@Shadow private List<BakedQuad> quads;

	private int witch$galaxy;
	private boolean witch$glow;

	@Override public boolean witch$glow() { return witch$glow; }
	@Override public void witch$setGlow(boolean v) { witch$glow = v; }
	@Override public int witch$galaxy() { return witch$galaxy; }
	@Override public void witch$setGalaxy(int v) { witch$galaxy = v; }

	@Redirect(method = "submit", require = 0,
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;III[ILjava/util/List;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"))
	private void witch$submitItem(SubmitNodeCollector collector, PoseStack pose, ItemDisplayContext ctx, int light, int overlay,
			int outline, int[] tint, List<BakedQuad> q, RenderType rt, ItemStackRenderState.FoilType foil) {
		if (witch$glow) {
			try {
				if (q != null && !q.isEmpty()) {
					RenderType gt = GlowItems.type(q.get(0).sprite().atlasLocation());
					if (gt != null) {
						float r = GlowItems.radius();
						// lista marcadora: o ItemFeatureRenderer escolhe o RenderType POR QUAD (itemRenderType), entao so a lista marcada troca para o shader do contorno
						List<BakedQuad> marked = new GalaxyTools.GlowQuads(q);
						for (int i = 0; i < COPIES; i++) {
							double a = i * (Math.PI * 2.0 / COPIES);
							pose.pushPose();
							pose.translate((float) Math.cos(a) * r, (float) Math.sin(a) * r, 0f);
							collector.submitItem(pose, ctx, light, overlay, outline, tint, marked, gt, ItemStackRenderState.FoilType.NONE);
							pose.popPose();
						}
						GlowItems.hits++;
					}
				}
			} catch (Throwable t) {
				GlowItems.lastError = t.toString();
			}
		}
		collector.submitItem(pose, ctx, light, overlay, outline, tint, q, rt, foil);
	}
}
