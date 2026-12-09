package com.witch.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Caixas (quads) + tracers (linhas) por cima das paredes. 1.21.11: os vertices vao para o buffer de render do proprio
 * mundo (context.consumers()) em dois RenderTypes sem teste de profundidade; o jogo desenha com as matrizes certas.
 * A origem dos tracers e o centro da tela a 0,3 bloco do olho (sem compensar o balanco de andar, que na 26.2 era
 * calculado a partir de um estado de camera que a 1.21.11 nao tem).
 */
public final class EspRenderer {
	private static final RenderPipeline PIPELINE_FILLED = RenderPipelines.register(
			RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath("witch", "pipeline/esp_filled"))
					.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
					.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
					.withDepthWrite(false)
					.withCull(false)
					.build()
	);

	private static final RenderPipeline PIPELINE_LINES = RenderPipelines.register(
			RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath("witch", "pipeline/esp_lines"))
					.withVertexFormat(DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH, VertexFormat.Mode.LINES)
					.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
					.withDepthWrite(false)
					.build()
	);

	/** Laser angelical: quads com UV (u = largura -1..1, v = altura 0..1) e shader proprio, soma luz (aditivo), com teste de profundidade. */
	private static final RenderPipeline PIPELINE_BEAM = RenderPipelines.register(
			RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath("witch", "pipeline/esp_angel_beam"))
					.withVertexShader(Identifier.withDefaultNamespace("core/position_tex_color"))
					.withFragmentShader(Identifier.fromNamespaceAndPath("witch", "core/witch_angel_beam"))
					.withUniform("Globals", com.mojang.blaze3d.shaders.UniformType.UNIFORM_BUFFER)
					.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
					.withBlend(com.mojang.blaze3d.pipeline.BlendFunction.ADDITIVE)
					.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
					.withDepthWrite(false)
					.withCull(false)
					.build()
	);

	private static RenderType typeFilled, typeLines, typeBeam;

	private static RenderType typeBeam() {
		if (typeBeam == null) typeBeam = RenderType.create("witch_esp_angel_beam",
				RenderSetup.builder(PIPELINE_BEAM).bufferSize(RenderType.SMALL_BUFFER_SIZE).createRenderSetup());
		return typeBeam;
	}

	private static RenderType typeFilled() {
		if (typeFilled == null) typeFilled = RenderType.create("witch_esp_filled",
				RenderSetup.builder(PIPELINE_FILLED).bufferSize(RenderType.SMALL_BUFFER_SIZE).createRenderSetup());
		return typeFilled;
	}

	private static RenderType typeLines() {
		if (typeLines == null) typeLines = RenderType.create("witch_esp_lines",
				RenderSetup.builder(PIPELINE_LINES).bufferSize(RenderType.SMALL_BUFFER_SIZE).createRenderSetup());
		return typeLines;
	}

	private static final List<EspSource> SOURCES = new ArrayList<>();
	private static boolean inited = false;
	private static final float K = 0.0012f;

	private EspRenderer() {}

	public static void clearSources() {
		SOURCES.clear();
	}

	public static void register(EspSource source) {
		SOURCES.add(source);
	}

	public static void init() {
		if (inited) return;
		inited = true;
		WorldRenderEvents.AFTER_ENTITIES.register(EspRenderer::onRender);
	}

	private static void onRender(WorldRenderContext context) {
		boolean any = false;
		for (EspSource s : SOURCES) {
			if (s.active()) {
				any = true;
				break;
			}
		}
		if (!any) return;

		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);

		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 cam = context.worldState().cameraRenderState.pos;
		var q = camera.rotation();
		Vector3f fwdV = q.transform(new Vector3f(0f, 0f, -1f));
		Vector3f downV = q.transform(new Vector3f(0f, -1f, 0f));
		Vec3 origin = new Vec3(cam.x + fwdV.x * 0.3, cam.y + fwdV.y * 0.3, cam.z + fwdV.z * 0.3);
		Vec3 originBottom = new Vec3(origin.x + downV.x * 0.15, origin.y + downV.y * 0.15, origin.z + downV.z * 0.15);
		hudCam = cam;
		hudRot = new org.joml.Quaternionf(q);

		PoseStack pose = context.matrices();
		pose.pushPose();
		pose.translate(-cam.x, -cam.y, -cam.z);
		Esp esp = new Esp(context.consumers(), pose.last().pose(), cam, pt, origin, new Vec3(fwdV.x, fwdV.y, fwdV.z));
		esp.startBottom = originBottom;
		for (EspSource s : SOURCES) {
			if (s.active()) s.collect(esp);
		}
		pose.popPose();
	}

	private static volatile Vec3 hudCam;
	private static volatile org.joml.Quaternionf hudRot;

	/**
	 * Projeta um ponto do mundo para a tela (coordenadas da GUI). Retorna {x, y, estado, dirX, dirY}:
	 * estado 0 = visivel, 1 = fora da tela (na frente), 2 = atras da camera; dir = direcao na tela a partir do centro.
	 * Null se ainda nao houve frame com ESP. A projecao e reconstruida da FOV das opcoes (nao leva em conta o efeito de
	 * FOV de correr/pocao), entao o ponto pode errar um pouco na borda.
	 */
	public static float[] toScreen(double x, double y, double z, int gw, int gh) {
		org.joml.Quaternionf rot = hudRot;
		Vec3 cam = hudCam;
		if (rot == null || cam == null) return null;
		Minecraft mc = Minecraft.getInstance();
		float aspect = (float) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
		float fov = (float) Math.toRadians(mc.options.fov().get());
		Matrix4f proj = new Matrix4f().perspective(fov, aspect, 0.05f, 1024f);
		Matrix4f viewRot = new Matrix4f().rotation(new org.joml.Quaternionf(rot).conjugate());
		Matrix4f pv = new Matrix4f(proj).mul(viewRot);
		float rx = (float) (x - cam.x), ry = (float) (y - cam.y), rz = (float) (z - cam.z);
		Vector4f v = new Vector4f(rx, ry, rz, 1f).mul(pv);
		if (v.w > 0.01f) {
			float nx = v.x / v.w, ny = v.y / v.w;
			float sx = (nx * 0.5f + 0.5f) * gw, sy = (1f - (ny * 0.5f + 0.5f)) * gh;
			boolean in = Math.abs(nx) <= 1f && Math.abs(ny) <= 1f;
			float l = (float) Math.sqrt(nx * nx + ny * ny);
			if (l < 1e-4f) { nx = 0f; ny = 1f; l = 1f; }
			return new float[]{sx, sy, in ? 0f : 1f, nx / l, -ny / l};
		}
		Vector3f vv = viewRot.transformPosition(rx, ry, rz, new Vector3f());
		float l = (float) Math.sqrt(vv.x * vv.x + vv.y * vv.y);
		if (l < 1e-4f) { vv.x = 0f; vv.y = -1f; l = 1f; }
		return new float[]{0f, 0f, 2f, vv.x / l, -vv.y / l};
	}

	public static final class Esp {
		private final Matrix4fc m;
		private final Vec3 cam;
		private final float partial;
		private final Vec3 start;
		/** Direcao para onde a camera olha (mundo): serve para cortar linhas que passam por tras dela. */
		private final Vec3 fwd;
		private Vec3 startBottom;
		private boolean useBottom;

		/** Origem dos tracers: false = centro da mira, true = base da tela. */
		public void originBottom(boolean b) {
			useBottom = b;
		}

		private Vec3 st() {
			return useBottom && startBottom != null ? startBottom : start;
		}

		/**
		 * Linhas com um ponta atras da camera viravam faixas horizontais na tela inteira (a projecao inverte).
		 * Corta o segmento no plano proximo; devolve null se ele inteiro esta atras.
		 */
		private double[] clipNear(double sx, double sy, double sz, double tx, double ty, double tz) {
			final double eps = 0.15;
			double ds = (sx - cam.x) * fwd.x + (sy - cam.y) * fwd.y + (sz - cam.z) * fwd.z;
			double dt = (tx - cam.x) * fwd.x + (ty - cam.y) * fwd.y + (tz - cam.z) * fwd.z;
			if (ds < eps && dt < eps) return null;
			if (ds < eps) {
				double k = (eps - ds) / (dt - ds);
				sx += (tx - sx) * k; sy += (ty - sy) * k; sz += (tz - sz) * k;
			} else if (dt < eps) {
				double k = (eps - dt) / (ds - dt);
				tx += (sx - tx) * k; ty += (sy - ty) * k; tz += (sz - tz) * k;
			}
			return new double[]{sx, sy, sz, tx, ty, tz};
		}

		private final MultiBufferSource consumers;

		private Esp(MultiBufferSource consumers, Matrix4fc m, Vec3 cam, float partial, Vec3 origin, Vec3 fwd) {
			this.consumers = consumers;
			this.fwd = fwd;
			this.m = m;
			this.cam = cam;
			this.partial = partial;
			this.start = origin;
		}

		public float partial() {
			return partial;
		}

		private VertexConsumer filled() {
			return consumers.getBuffer(typeFilled());
		}

		private VertexConsumer lines() {
			return consumers.getBuffer(typeLines());
		}

		private float dist(double x, double y, double z) {
			double dx = x - cam.x;
			double dy = y - cam.y;
			double dz = z - cam.z;
			return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		}

		public void box(double x0, double y0, double z0, double x1, double y1, double z1, int argb, float fillA) {
			VertexConsumer vb = filled();
			float h = Math.max(0.011f, 0.7f * K * dist((x0 + x1) * 0.5, (y0 + y1) * 0.5, (z0 + z1) * 0.5));
			float[] line = rgba(argb, 0.9f);
			fillA *= 0.55f;
			if (fillA > 0f) {
				fillBox(vb, m, (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1,
						rgba(argb, fillA));
			}
			outline(vb, m, (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, line, h);
		}

		// ---------- caixas de cantos arredondados ----------

		/** Contorno do retangulo (x0..x1, z0..z1) com cantos arredondados de raio r: pontos em ordem, seg por canto. */
		private static double[][] roundLoop(double x0, double z0, double x1, double z1, double r, int seg) {
			r = Math.max(0.0, Math.min(r, Math.min(x1 - x0, z1 - z0) * 0.5));
			double[][] cs = {{x1 - r, z1 - r, 0}, {x0 + r, z1 - r, 90}, {x0 + r, z0 + r, 180}, {x1 - r, z0 + r, 270}};
			double[][] pts = new double[4 * (seg + 1)][];
			int k = 0;
			for (double[] c : cs) {
				for (int i = 0; i <= seg; i++) {
					double a = Math.toRadians(c[2] + 90.0 * i / seg);
					pts[k++] = new double[]{c[0] + Math.cos(a) * r, c[1] + Math.sin(a) * r};
				}
			}
			return pts;
		}

		/** Placa plana de cantos arredondados no plano y (preenchimento + contorno). */
		public void roundPlate(double x0, double y, double z0, double x1, double z1, double r, int argb, float fillA, float lineA) {
			double[][] p = roundLoop(x0, z0, x1, z1, r, 6);
			double cx = (x0 + x1) * 0.5, cz = (z0 + z1) * 0.5;
			float fa = fillA * 0.55f;
			for (int i = 0; i < p.length; i++) {
				double[] a = p[i], b = p[(i + 1) % p.length];
				if (fa > 0f) gradQuad(cx, y, cz, a[0], y, a[1], b[0], y, b[1], b[0], y, b[1], argb, fa, fa, fa, fa);
				if (lineA > 0f) ribbon(a[0], y, a[1], b[0], y, b[1], argb, lineA, 0.7f * K, 0.011f, true);
			}
		}

		/** Caixa vertical de cantos arredondados: contorno em cima e embaixo, 4 arestas nos cantos, lado opcional. */
		public void roundBox(double x0, double y0, double z0, double x1, double y1, double z1, double r, int argb, float fillA) {
			int seg = 6;
			double[][] p = roundLoop(x0, z0, x1, z1, r, seg);
			float fa = fillA * 0.55f;
			for (int i = 0; i < p.length; i++) {
				double[] a = p[i], b = p[(i + 1) % p.length];
				ribbon(a[0], y1, a[1], b[0], y1, b[1], argb, 0.9f, 0.7f * K, 0.011f, true);
				ribbon(a[0], y0, a[1], b[0], y0, b[1], argb, 0.9f, 0.7f * K, 0.011f, true);
				if (fa > 0f) gradQuad(a[0], y0, a[1], b[0], y0, b[1], b[0], y1, b[1], a[0], y1, a[1], argb, fa, fa, fa, fa);
			}
			for (int c = 0; c < 4; c++) { // aresta no meio de cada canto arredondado
				double[] m2 = p[c * (seg + 1) + seg / 2];
				ribbon(m2[0], y0, m2[1], m2[0], y1, m2[1], argb, 0.9f, 0.7f * K, 0.011f, true);
			}
		}

		/**
		 * Laser angelical: coluna de luz (3 planos cruzados) subindo de (x,y,z), desenhada pelo shader witch_angel_beam
		 * (nucleo fino, halo, faixas de luz subindo e brilhos), em soma de luz. argb = cor da chance; o shader mistura com dourado/branco.
		 */
		public void beam(double x, double y, double z, double height, double radius, int argb, float alpha) {
			VertexConsumer vb = consumers.getBuffer(typeBeam());
			float[] c = rgba(argb, alpha);
			for (int k = 0; k < 3; k++) {
				double a = Math.toRadians(k * 60.0);
				double dx = Math.cos(a) * radius, dz = Math.sin(a) * radius;
				float[][] v = {{-1f, 0f, 0f}, {1f, 0f, 0f}, {1f, 1f, 1f}, {-1f, 1f, 1f}};
				// u = -1..1 (largura), v = 0..1 (altura)
				double[][] pos = {{x - dx, y, z - dz}, {x + dx, y, z + dz}, {x + dx, y + height, z + dz}, {x - dx, y + height, z - dz}};
				for (int i = 0; i < 4; i++) {
					vb.addVertex(m, (float) pos[i][0], (float) pos[i][1], (float) pos[i][2])
							.setUv(v[i][0], v[i][2] == 1f ? 1f : 0f)
							.setColor(c[0], c[1], c[2], c[3]);
				}
			}
		}

		public void tracer(double tx, double ty, double tz, int argb) {
			thinLine(st().x, st().y, st().z, tx, ty, tz, argb, 1f);
		}

		public void tracer(double tx, double ty, double tz, int argb, float alpha) {
			thinLine(st().x, st().y, st().z, tx, ty, tz, argb, alpha, 1.0f);
		}

		public void tracer(double tx, double ty, double tz, int argb, float alpha, float width) {
			thinLine(st().x, st().y, st().z, tx, ty, tz, argb, alpha, width);
		}

		public void solid(double x0, double y0, double z0, double x1, double y1, double z1, int argb, float alpha) {
			fillBox(filled(), m, (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, rgba(argb, alpha));
		}

		/** Quadrilatero preenchido com alpha por vertice (degrade/brilho). As duas faces sao desenhadas. */
		public void gradQuad(double ax, double ay, double az, double bx, double by, double bz,
							 double cx, double cy, double cz, double dx, double dy, double dz,
							 int argb, float a0, float a1, float a2, float a3) {
			VertexConsumer vb = filled();
			float[] c = rgba(argb, 1f);
			float[][] p = {{(float) ax, (float) ay, (float) az, a0}, {(float) bx, (float) by, (float) bz, a1},
					{(float) cx, (float) cy, (float) cz, a2}, {(float) dx, (float) dy, (float) dz, a3}};
			int[] order = {0, 1, 2, 3, 3, 2, 1, 0};
			for (int i : order) {
				vb.addVertex(m, p[i][0], p[i][1], p[i][2]).setColor(c[0], c[1], c[2], p[i][3]);
			}
		}

		public void line(double sx, double sy, double sz, double tx, double ty, double tz, int argb, float alpha) {
			ribbon(sx, sy, sz, tx, ty, tz, argb, alpha, K, 0.003f, false);
		}

		public void thinLine(double sx, double sy, double sz, double tx, double ty, double tz, int argb, float alpha) {
			thinLine(sx, sy, sz, tx, ty, tz, argb, alpha, 1.0f);
		}

		public void thinLine(double sx, double sy, double sz, double tx, double ty, double tz, int argb, float alpha,
							 float width) {
			double[] cl = clipNear(sx, sy, sz, tx, ty, tz);
			if (cl == null) return;
			sx = cl[0]; sy = cl[1]; sz = cl[2]; tx = cl[3]; ty = cl[4]; tz = cl[5];
			float[] c = rgba(argb, alpha);
			VertexConsumer vb = lines();

			float dx = (float) (tx - sx);
			float dy = (float) (ty - sy);
			float dz = (float) (tz - sz);
			float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (len < 1.0E-6f) return;
			dx /= len;
			dy /= len;
			dz /= len;

			vb.addVertex(m, (float) sx, (float) sy, (float) sz)
					.setColor(c[0], c[1], c[2], c[3])
					.setNormal(dx, dy, dz)
					.setLineWidth(width);
			vb.addVertex(m, (float) tx, (float) ty, (float) tz)
					.setColor(c[0], c[1], c[2], c[3])
					.setNormal(dx, dy, dz)
					.setLineWidth(width);
		}

		private void ribbon(double sx, double sy, double sz, double tx, double ty, double tz, int argb, float alpha,
							float kw, float minW, boolean equalWidth) {
			double[] cl = clipNear(sx, sy, sz, tx, ty, tz);
			if (cl == null) return;
			float ax = (float) cl[0], ay = (float) cl[1], az = (float) cl[2];
			float bx = (float) cl[3], by = (float) cl[4], bz = (float) cl[5];
			float dx = bx - ax, dy = by - ay, dz = bz - az;
			float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (len < 0.01f) return;
			float nx = dx / len, ny = dy / len, nz = dz / len;

			float rx = 0f, ry = 1f, rz = 0f;
			if (Math.abs(ny) > 0.99f) {
				rx = 1f;
				ry = 0f;
			}
			float ux = ny * rz - nz * ry;
			float uy = nz * rx - nx * rz;
			float uz = nx * ry - ny * rx;
			float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
			if (ul < 1.0E-6f) return;
			ux /= ul;
			uy /= ul;
			uz /= ul;
			float vx = ny * uz - nz * uy;
			float vy = nz * ux - nx * uz;
			float vz = nx * uy - ny * ux;

			float w0 = Math.max(minW, kw * dist(ax, ay, az));
			float w1 = Math.max(minW, kw * dist(bx, by, bz));
			if (equalWidth) {
				float w = Math.max(w0, w1);
				w0 = w;
				w1 = w;
			}
			float[] c = rgba(argb, alpha);
			VertexConsumer vb = filled();
			quad(vb, m, c,
					ax - ux * w0, ay - uy * w0, az - uz * w0,
					bx - ux * w1, by - uy * w1, bz - uz * w1,
					bx + ux * w1, by + uy * w1, bz + uz * w1,
					ax + ux * w0, ay + uy * w0, az + uz * w0);
			quad(vb, m, c,
					ax - vx * w0, ay - vy * w0, az - vz * w0,
					bx - vx * w1, by - vy * w1, bz - vz * w1,
					bx + vx * w1, by + vy * w1, bz + vz * w1,
					ax + vx * w0, ay + vy * w0, az + vz * w0);
		}
	}

	private static float[] rgba(int argb, float alpha) {
		return new float[]{
				((argb >> 16) & 0xFF) / 255f,
				((argb >> 8) & 0xFF) / 255f,
				(argb & 0xFF) / 255f,
				alpha
		};
	}

	private static void fillBox(VertexConsumer buf, Matrix4fc m,
								float bx0, float by0, float bz0, float bx1, float by1, float bz1, float[] c) {
		float e = 0.003f;
		float x0 = bx0 - e, y0 = by0 - e, z0 = bz0 - e;
		float x1 = bx1 + e, y1 = by1 + e, z1 = bz1 + e;

		quad(buf, m, c, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
		quad(buf, m, c, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
		quad(buf, m, c, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
		quad(buf, m, c, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
		quad(buf, m, c, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
		quad(buf, m, c, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
	}

	private static void outline(VertexConsumer buf, Matrix4fc m,
								float x0, float y0, float z0, float x1, float y1, float z1, float[] c, float h) {
		float[] ys = {y0, y1};
		float[] zs = {z0, z1};
		float[] xs = {x0, x1};

		for (float y : ys) {
			for (float z : zs) {
				edge(buf, m, c, h, x0, y, z, x1, y, z, 0f, 1f, 0f, 0f, 0f, 1f);
			}
		}
		for (float x : xs) {
			for (float z : zs) {
				edge(buf, m, c, h, x, y0, z, x, y1, z, 1f, 0f, 0f, 0f, 0f, 1f);
			}
		}
		for (float x : xs) {
			for (float y : ys) {
				edge(buf, m, c, h, x, y, z0, x, y, z1, 1f, 0f, 0f, 0f, 1f, 0f);
			}
		}
	}

	private static void edge(VertexConsumer buf, Matrix4fc m, float[] c, float h,
							 float px, float py, float pz, float qx, float qy, float qz,
							 float ux, float uy, float uz, float vx, float vy, float vz) {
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
