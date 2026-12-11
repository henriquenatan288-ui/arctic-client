package com.witch.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Ceus com shader proprio (plasma e Slim Sky), desenhados no lugar do disco do ceu da 1.21.11.
 * Mesmo passe que SkyRenderer.renderSkyDisc usa: alvo principal, pipeline POSITION/TRIANGLE_FAN, DynamicTransforms e o
 * buffer do disco do jogo (draw(0, 10)). Os dois ceus usam o mesmo vertex shader (witch_plasma.vsh).
 * Se qualquer coisa falhar, devolve false e o ceu normal continua.
 */
public final class PlasmaSky {
	private PlasmaSky() {}

	/** Um pipeline por fragment shader; cada um falha e e reportado de forma independente. */
	private static final class Variant {
		final String name;
		final String fragment;
		RenderPipeline pipe;
		boolean failed;
		boolean reported;

		Variant(String name, String fragment) {
			this.name = name;
			this.fragment = fragment;
		}
	}

	private static final Variant PLASMA = new Variant("plasma", "core/witch_plasma");
	private static final Variant SLIM = new Variant("slim", "core/witch_slimsky");

	private static RenderPipeline pipeline(Variant v) {
		if (v.pipe != null || v.failed) return v.pipe;
		try {
			var b = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
					.withLocation("pipeline/witch_" + v.name + "_sky")
					.withVertexShader(Identifier.fromNamespaceAndPath("witch", "core/witch_plasma"))
					.withFragmentShader(Identifier.fromNamespaceAndPath("witch", v.fragment))
					.withUniform("Globals", UniformType.UNIFORM_BUFFER)
					.withDepthWrite(false)
					.withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.TRIANGLE_FAN);
			var p = RenderPipelines.register(b.build());
			var compiled = RenderSystem.getDevice().precompilePipeline(p);
			if (compiled == null || !compiled.isValid()) throw new IllegalStateException("shader nao compilou");
			v.pipe = p;
			System.out.println("[WDBG] " + v.name + " sky: shader OK");
		} catch (Throwable t) {
			v.failed = true;
			System.out.println("[WDBG] " + v.name + " sky: FALHOU: " + t);
			t.printStackTrace();
		}
		return v.pipe;
	}

	/** ARGB: rgb = cor do plasma, a = intensidade. Retorna true se desenhou (o disco normal deve ser cancelado). */
	public static boolean draw(GpuBuffer disc, int argb, boolean mirror) {
		return draw(PLASMA, disc, argb, mirror);
	}

	/** Slim Sky: ARGB com rgb = cor da faixa de brilho, a = intensidade. Mesmo contrato de {@link #draw}. */
	public static boolean drawSlim(GpuBuffer disc, int argb, boolean mirror) {
		return draw(SLIM, disc, argb, mirror);
	}

	private static boolean draw(Variant v, GpuBuffer disc, int argb, boolean mirror) {
		if (v.failed || disc == null) return false;
		RenderPipeline p = pipeline(v);
		if (p == null) return false;
		try {
			// disco achatado (y*0.05): o anel fica a ~0,1 grau do horizonte, em cima e embaixo, sem faixa escura no meio.
			// O vertex shader desfaz a escala para o shader usar a direcao real. mirror = metade de baixo do ceu.
			Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix());
			mv.scale(1f, mirror ? -0.05f : 0.05f, 1f);
			var col = ARGB.vector4fFromARGB32(argb);
			if (mirror) col.w = -col.w; // alfa negativo = passe de baixo
			GpuBufferSlice t = RenderSystem.getDynamicUniforms().writeTransform(mv, col, new Vector3f(), new Matrix4f());
			var target = Minecraft.getInstance().getMainRenderTarget();
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
					() -> "witch " + v.name + " sky", target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
				pass.setPipeline(p);
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("DynamicTransforms", t);
				pass.setVertexBuffer(0, disc);
				pass.draw(0, 10);
			}
			if (!v.reported) { v.reported = true; System.out.println("[WDBG] " + v.name + " sky: desenhando"); }
			return true;
		} catch (Throwable t) {
			v.failed = true;
			System.out.println("[WDBG] " + v.name + " sky: erro ao desenhar: " + t);
			t.printStackTrace();
			return false;
		}
	}
}
