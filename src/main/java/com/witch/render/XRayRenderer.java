package com.witch.render;

import com.witch.module.XRayModule;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

import java.util.List;

/**
 * Caixas por cima das paredes (blocos do XRay). 1.21.11: os vertices vao para o buffer de render do proprio mundo
 * (context.consumers()) com um RenderType sem teste de profundidade; o jogo desenha com as matrizes certas.
 */
public final class XRayRenderer {
	private static final RenderPipeline PIPELINE = RenderPipelines.register(
			RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath("witch", "pipeline/xray_through_walls"))
					.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
					.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
					.withDepthWrite(false)
					.withCull(false)
					.build()
	);
	private static RenderType type;

	private static final float HALF = 0.025f;

	private XRayRenderer() {}

	private static RenderType type() {
		if (type == null) {
			type = RenderType.create("witch_xray", RenderSetup.builder(PIPELINE).bufferSize(RenderType.SMALL_BUFFER_SIZE).createRenderSetup());
		}
		return type;
	}

	public static void init() {
		WorldRenderEvents.AFTER_ENTITIES.register(XRayRenderer::onRender);
	}

	public static void close() {
		// nada a liberar: o buffer pertence ao jogo
	}

	private static void onRender(WorldRenderContext context) {
		if (!XRayModule.active()) return;
		List<int[]> blocks = XRayModule.blocks();
		if (blocks.isEmpty()) return;
		float fillA = XRayModule.fillAlpha();

		PoseStack pose = context.matrices();
		Vec3 cam = context.worldState().cameraRenderState.pos;
		VertexConsumer builder = context.consumers().getBuffer(type());
		pose.pushPose();
		pose.translate(-cam.x, -cam.y, -cam.z);
		Matrix4fc matrix = pose.last().pose();
		for (int[] b : blocks) {
			int argb = b.length > 3 ? b[3] : 0xFF8A2BE2;
			float[] line = {
					((argb >> 16) & 0xFF) / 255f,
					((argb >> 8) & 0xFF) / 255f,
					(argb & 0xFF) / 255f,
					1f
			};
			if (fillA > 0f) {
				float[] fill = {line[0], line[1], line[2], fillA};
				fillBox(builder, matrix, b[0], b[1], b[2], fill);
			}
			outline(builder, matrix, b[0], b[1], b[2], line);
		}
		pose.popPose();
	}

	private static void fillBox(VertexConsumer buf, Matrix4fc m, int bx, int by, int bz, float[] c) {
		float e = 0.003f;
		float x0 = bx - e, y0 = by - e, z0 = bz - e;
		float x1 = bx + 1 + e, y1 = by + 1 + e, z1 = bz + 1 + e;

		quad(buf, m, c, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
		quad(buf, m, c, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
		quad(buf, m, c, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
		quad(buf, m, c, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
		quad(buf, m, c, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
		quad(buf, m, c, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
	}

	/** As 12 arestas do bloco, cada uma como duas faixas finas cruzadas. */
	private static void outline(VertexConsumer buf, Matrix4fc m, int bx, int by, int bz, float[] c) {
		float x0 = bx, y0 = by, z0 = bz;
		float x1 = bx + 1f, y1 = by + 1f, z1 = bz + 1f;
		float[] ys = {y0, y1};
		float[] zs = {z0, z1};
		float[] xs = {x0, x1};

		for (float y : ys) {
			for (float z : zs) {
				edge(buf, m, c, x0, y, z, x1, y, z, 0f, 1f, 0f, 0f, 0f, 1f);
			}
		}
		for (float x : xs) {
			for (float z : zs) {
				edge(buf, m, c, x, y0, z, x, y1, z, 1f, 0f, 0f, 0f, 0f, 1f);
			}
		}
		for (float x : xs) {
			for (float y : ys) {
				edge(buf, m, c, x, y, z0, x, y, z1, 1f, 0f, 0f, 0f, 1f, 0f);
			}
		}
	}

	private static void edge(VertexConsumer buf, Matrix4fc m, float[] c,
							 float px, float py, float pz, float qx, float qy, float qz,
							 float ux, float uy, float uz, float vx, float vy, float vz) {
		float h = HALF;
		quad(buf, m, c,
				px - ux * h, py - uy * h, pz - uz * h,
				qx - ux * h, qy - uy * h, qz - uz * h,
				qx + ux * h, qy + uy * h, qz + uz * h,
				px + ux * h, py + uy * h, pz + uz * h);
		quad(buf, m, c,
				px - vx * h, py - vy * h, pz - vz * h,
				qx - vx * h, qy - vy * h, qz - vz * h,
				qx + vx * h, qy + vy * h, qz + vz * h,
				px + vx * h, py + vy * h, pz + vz * h);
	}

	/** Escreve a face nos dois sentidos, assim nao importa se o pipeline descarta faces de tras. */
	private static void quad(VertexConsumer buf, Matrix4fc m, float[] c,
							 float ax, float ay, float az, float bx, float by, float bz,
							 float cx, float cy, float cz, float dx, float dy, float dz) {
		v(buf, m, c, ax, ay, az);
		v(buf, m, c, bx, by, bz);
		v(buf, m, c, cx, cy, cz);
		v(buf, m, c, dx, dy, dz);

		v(buf, m, c, dx, dy, dz);
		v(buf, m, c, cx, cy, cz);
		v(buf, m, c, bx, by, bz);
		v(buf, m, c, ax, ay, az);
	}

	private static void v(VertexConsumer buf, Matrix4fc m, float[] c, float x, float y, float z) {
		buf.addVertex(m, x, y, z).setColor(c[0], c[1], c[2], c[3]);
	}
}