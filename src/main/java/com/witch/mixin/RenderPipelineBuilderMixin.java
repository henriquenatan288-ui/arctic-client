package com.witch.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Declara o UBO da luz da mao em toda pipeline de terreno (shader minecraft:core/terrain). require = 0. */
@Mixin(value = RenderPipeline.Builder.class, remap = false)
public abstract class RenderPipelineBuilderMixin {
	@Shadow private Optional<Identifier> vertexShader;

	@Inject(method = "build", at = @At("HEAD"), require = 0)
	private void witch$heldLightUbo(CallbackInfoReturnable<RenderPipeline> cir) {
		if (vertexShader == null || vertexShader.isEmpty()) return;
		if (!"minecraft:core/terrain".equals(vertexShader.get().toString())) return;
		com.witch.render.HeldLight.builderHits++;
		((RenderPipeline.Builder) (Object) this).withUniform(com.witch.render.HeldLight.UBO, UniformType.UNIFORM_BUFFER);
	}
}
