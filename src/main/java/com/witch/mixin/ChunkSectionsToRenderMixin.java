package com.witch.mixin;

import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.witch.render.HeldLight;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Liga o UBO da luz da mao no pass do terreno, logo depois dos uniforms padrao. require = 0. */
@Mixin(ChunkSectionsToRender.class)
public abstract class ChunkSectionsToRenderMixin {
	@Redirect(method = "renderGroup",
			at = @At(value = "INVOKE",
					target = "Lcom/mojang/blaze3d/systems/RenderSystem;bindDefaultUniforms(Lcom/mojang/blaze3d/systems/RenderPass;)V"),
			require = 0)
	private void witch$bindHeldLight(RenderPass pass) {
		RenderSystem.bindDefaultUniforms(pass);
		HeldLight.bind(pass);
	}
}
