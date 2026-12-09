package com.witch.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.witch.module.ModuleManager;
import com.witch.module.Module;
import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Luz do bloco segurado na mao: envia ao shader do terreno (UBO "WitchHeldLight") o centro da luz em coordenadas
 * relativas a camera, o raio e a cor. O shader soma a luz por vertice com queda suave. Sem o item de luz (ou com o
 * modulo desligado) a intensidade vai a zero, sem tocar no visual.
 * O UBO e declarado nas pipelines de terreno por {@code RenderPipelineBuilderMixin} e ligado por {@code ChunkSectionsToRenderMixin}.
 */
public final class HeldLight {
	public static final String UBO = "WitchHeldLight";
	private static final long SIZE = 32L; // 2 x vec4 (std140)
	private static GpuBufferSlice slice;
	public static volatile int builderHits, bindCalls;
	private static boolean toasted;

	private HeldLight() {}

	/** Liga so com o shader Clean ligado e a opcao "Luz na mao" dele em 1. */
	private static boolean enabled() {
		Module clean = ModuleManager.byName("Shaders: Clean");
		if (clean == null || !clean.isEnabled()) return false;
		for (var s : clean.settings()) {
			if (s instanceof IntSetting i && i.name.startsWith("Luz na mao")) return i.get() == 1;
		}
		return false;
	}

	/** Emissao de luz (0..15) do item na mao principal; 0 se nao for bloco ou nao emite. */
	private static int heldEmission(Minecraft mc) {
		if (mc.player == null) return 0;
		ItemStack st = mc.player.getMainHandItem();
		if (!(st.getItem() instanceof BlockItem bi)) return 0;
		return bi.getBlock().defaultBlockState().getLightEmission();
	}

	/** Atualiza o UBO com o estado atual. Chamado no tick do cliente (fora de render pass). */
	private static int logs = 0;

	public static void update() {
		Minecraft mc = Minecraft.getInstance();
		if (logs++ % 120 == 0 && logs < 600) {
			System.out.println("WHELD enabled=" + enabled() + " emit=" + (mc.player == null ? -1 : heldEmission(mc))
					+ " item=" + (mc.player == null ? "-" : mc.player.getMainHandItem().getItem()));
		}
		if (mc.player == null || mc.level == null || mc.gameRenderer == null) return;
		if (slice == null) {
			GpuBuffer buf = RenderSystem.getDevice().createBuffer(() -> "witch held light", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
			slice = buf.slice();
		}
		int emit = enabled() ? heldEmission(mc) : 0;
		if (emit > 0 && !toasted) {
			toasted = true;
			com.witch.gui.Toasts.push("Luz na mao: pipelines=" + builderHits + " binds=" + bindCalls + (builderHits == 0 ? " (mixin do terreno NAO entrou)" : ""), builderHits > 0);
		}
		if (emit == 0) toasted = false;
		float cx = 0, cy = 0, cz = 0, radius = 0, r = 0, g = 0, b = 0, strength = 0;
		if (emit > 0) {
			Vec3 cam = mc.gameRenderer.getMainCamera().position();
			Vec3 p = mc.player.position().add(0, 1.0, 0); // altura da mao
			cx = (float) (p.x - cam.x);
			cy = (float) (p.y - cam.y);
			cz = (float) (p.z - cam.z);
			radius = 3.0f + emit * 0.6f;      // blocos
			strength = 0.25f + emit * 0.03f;  // intensidade da luz somada
			r = 1.0f; g = 0.82f; b = 0.58f;   // cor quente de tocha
		}
		ByteBuffer bb = ByteBuffer.allocateDirect((int) SIZE).order(ByteOrder.nativeOrder());
		bb.putFloat(cx).putFloat(cy).putFloat(cz).putFloat(radius);
		bb.putFloat(r).putFloat(g).putFloat(b).putFloat(strength);
		bb.flip();
		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(slice, bb);
	}

	/** Liga o UBO ao pass de terreno (so liga; a escrita e feita no tick, fora do render pass). */
	public static void bind(RenderPass pass) {
		bindCalls++;
		if (slice != null) pass.setUniform(UBO, slice);
	}
}
