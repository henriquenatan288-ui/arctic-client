package com.witch.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Ceus com shader proprio (plasma e Slim Sky) desenhados no lugar do disco do ceu. Reaproveita o buffer do disco do
 * jogo (formato POSITION, triangle fan) e o mesmo tipo de passe de render que o ceu normal usa. Os dois ceus usam o
 * mesmo vertex shader (witch_plasma.vsh) e mudam so o fragment shader.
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

	private static RenderPipeline.Snippet snippet(String name) throws Exception {
		var f = RenderPipelines.class.getDeclaredField(name);
		f.setAccessible(true);
		return (RenderPipeline.Snippet) f.get(null);
	}

	private static RenderPipeline pipeline(Variant v) {
		if (v.pipe != null || v.failed) return v.pipe;
		try {
			var b = RenderPipeline.builder(snippet("MATRICES_FOG_SNIPPET"))
					.withLocation("pipeline/witch_" + v.name + "_sky")
					.withVertexShader(Identifier.fromNamespaceAndPath("witch", "core/witch_plasma"))
					.withFragmentShader(Identifier.fromNamespaceAndPath("witch", v.fragment))
					.withCull(false)
					.withVertexBinding(0, DefaultVertexFormat.POSITION)
					.withPrimitiveTopology(com.mojang.blaze3d.PrimitiveTopology.TRIANGLE_FAN);
			var p = b.build();
			try {
				var r = RenderPipelines.class.getDeclaredMethod("register", RenderPipeline.class);
				r.setAccessible(true);
				p = (RenderPipeline) r.invoke(null, p);
			} catch (Throwable t) {
				System.out.println("[Night] " + v.name + ": register falhou: " + t);
			}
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
	public static boolean draw(RenderTarget target, GpuBuffer disc, int argb) {
		return draw(target, disc, argb, false);
	}

	/** mirror = metade de baixo do ceu: o mesmo disco espelhado e esticado para baixo, com o plasma continuando abaixo do horizonte. */
	public static boolean draw(RenderTarget target, GpuBuffer disc, int argb, boolean mirror) {
		return draw(PLASMA, target, disc, argb, mirror);
	}

	/** Slim Sky: ARGB com rgb = cor da faixa de brilho, a = intensidade. Mesmo contrato de {@link #draw}. */
	public static boolean drawSlim(RenderTarget target, GpuBuffer disc, int argb, boolean mirror) {
		return draw(SLIM, target, disc, argb, mirror);
	}

	private static boolean draw(Variant v, RenderTarget target, GpuBuffer disc, int argb, boolean mirror) {
		if (v.failed || target == null || disc == null) return false;
		RenderPipeline p = pipeline(v);
		if (p == null) return false;
		try {
			var mv = RenderSystem.getModelViewMatrixCopy();
			var col = ARGB.vector4fFromARGB32(argb);
			// disco achatado (y*0.05): o anel fica a ~0,1 grau do horizonte, em cima e embaixo, sem faixa escura no meio.
			// O vertex shader desfaz a escala para o shader usar a direcao real.
			mv.scale(1f, mirror ? -0.05f : 0.05f, 1f);
			if (mirror) col.w = -col.w; // alfa negativo = passe de baixo
			GpuBufferSlice t = RenderSystem.getDynamicUniforms().writeTransform(mv, col);
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
					() -> "witch " + v.name + " sky", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
				pass.setPipeline(p);
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("DynamicTransforms", t);
				pass.setVertexBuffer(0, disc.slice());
				pass.draw(10, 1, 0, 0);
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
