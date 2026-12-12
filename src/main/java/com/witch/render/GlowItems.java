package com.witch.render;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Linha brilhante na borda dos itens (shader proprio; um pipeline por cor, cores quantizadas em 8 niveis). */
public final class GlowItems {
	private GlowItems() {}

	private static final Map<Integer, RenderType> CACHE = new HashMap<>();
	private static boolean failed;
	public static volatile String status;
	public static volatile boolean statusOk;

	/** Raio do contorno no espaco do item (1 unidade = o item inteiro; 1 texel de 16 = 0.0625). */
	public static float radius() {
		var m = com.witch.module.GlowItemsModule.instance;
		return 0.022f * (m == null ? 2 : m.thickness.get());
	}

	/** Diagnostico (mostrado em toast pelo modulo): copias desenhadas e ultimo erro do contorno. */
	public static volatile int hits;
	public static volatile String lastError;

	public static boolean wants(ItemStack stack) {
		return com.witch.module.GlowItemsModule.on && !failed && stack != null && !stack.isEmpty();
	}

	/** RenderType da cor atual do modulo, ou null se o shader nao funcionar (vale o item normal). */
	public static RenderType type() {
		return type(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_ITEMS);
	}

	/** Idem, usando o atlas do proprio modelo (pacotes de textura com modelos 3D usam o atlas de blocos). */
	public static RenderType type(Identifier atlas) {
		if (failed) return null;
		var m = com.witch.module.GlowItemsModule.instance;
		int rgb = m == null ? 0x22D3EE : m.color.get() & 0xFFFFFF;
		boolean items = net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_ITEMS.equals(atlas);
		int q = (items ? 0 : 1 << 9) | (((rgb >> 16) & 0xFF) >> 5) << 6 | (((rgb >> 8) & 0xFF) >> 5) << 3 | ((rgb & 0xFF) >> 5);
		RenderType c = CACHE.get(q);
		if (c != null) return c;
		try {
			float r = ((q >> 6) & 7) / 7f, g = ((q >> 3) & 7) / 7f, b = (q & 7) / 7f;
			var pipe = com.mojang.blaze3d.pipeline.RenderPipeline.builder(net.minecraft.client.renderer.RenderPipelines.ENTITY_SNIPPET)
					.withLocation("pipeline/witch_glow_item_" + q)
					.withFragmentShader(Identifier.fromNamespaceAndPath("witch", "core/witch_glow_item"))
					.withShaderDefine("ALPHA_CUTOUT", 0.1f)
					.withShaderDefine("GLOW_R", r)
					.withShaderDefine("GLOW_G", g)
					.withShaderDefine("GLOW_B", b)
					.withSampler("Sampler1")
					.withDepthBias(1.0f, 2.0f) // empurra a silhueta para tras: o item sempre ganha onde se sobrepoem
					.withCull(false)
					.build();
			try {
				pipe = net.minecraft.client.renderer.RenderPipelines.register(pipe);
			} catch (Throwable t) {
				System.out.println("[Night] glow items: register falhou: " + t);
			}
			var compiled = com.mojang.blaze3d.systems.RenderSystem.getDevice().precompilePipeline(pipe);
			if (compiled == null || !compiled.isValid()) throw new IllegalStateException("shader nao compilou neste aparelho");
			var setup = net.minecraft.client.renderer.rendertype.RenderSetup.builder(pipe)
					.withTexture("Sampler0", atlas)
					.useLightmap().useOverlay().affectsCrumbling()
					.createRenderSetup();
			c = net.minecraft.client.renderer.rendertype.RenderType.create("witch_glow_item_" + q, setup);
			CACHE.put(q, c);
			status = "shader OK";
			statusOk = true;
			return c;
		} catch (Throwable t) {
			failed = true;
			status = "shader FALHOU (item normal)";
			statusOk = false;
			System.out.println("[Night] glow items: motivo: " + t);
			t.printStackTrace();
			return null;
		}
	}
}
