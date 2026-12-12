package com.witch.module;

import com.mojang.blaze3d.platform.InputConstants;
import com.witch.render.EspRenderer.Esp;
import com.witch.render.EspSource;
import com.witch.setting.ColorSetting;
import com.witch.setting.IntSetting;
import com.witch.setting.KeybindSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sus Finder: o Sus Chunk Finder e o Sus Solo Finder num modulo so.
 * Uma varredura por chunk (coluna inteira) acha sinais de base. Chunks coladas se FUNDEM numa base unica:
 * um contorno so em volta do conjunto (sem quadrado por chunk), parede fraca, placa no solo e uma katana no centro.
 * Cor = chance de base (heuristica pelo peso dos blocos): vermelho 25%, amarelo 50%, verde 75%, branco 81%+.
 * Soma obsidiana, ancoras de respawn e cristais e marca "possivelmente raidada" / "raidada".
 * Trial chamber, Cidade Antiga e aldeias nao contam como base.
 */
public class SusFinderModule extends Module implements EspSource {
	private static final long[] SCAN_BUDGET_NS = {3_000_000L, 6_000_000L, 12_000_000L};
	private static final int[] MAX_SCANS_PER_TICK = {8, 16, 40};
	private static final int MEMORY_CAP = 4000;
	private static final long ALERT_DISPLAY_MS = 2800L;
	private static final int RAID_COLOR = 0xFFFF7A2E;
	private static final int RAIDED_COLOR = 0xFFEF4444;
	private static final long RESCAN_QUIET = 2400L;
	private static final long RESCAN_ACTIVE = 600L;
	/** chance = score/(score+K): K=40 -> 25% ~ 13 pts, 50% = 40, 75% = 120, 81% ~ 170. */
	private static final double K = 40.0;
	private static final int RED = 0xFFFF1F4B, YELLOW = 0xFFFFF01F, GREEN = 0xFF39FF14, WHITE = 0xFFFFFFFF;

	private static SusFinderModule instance;

	private final IntSetting radius = add(new IntSetting("Chunk radius (so ate onde o servidor manda chunks)", 1, 64, 16, ""));
	private final IntSetting threshold = add(new IntSetting("Min score", 5, 200, 30, ""));
	private final IntSetting weak = add(new IntSetting("Sinal fraco a partir de (0=desligado)", 0, 100, 12, ""));
	private final IntSetting power = add(new IntSetting("Intensidade da varredura (1 leve, 3 pesada)", 1, 3, 3, ""));
	private final IntSetting remember = add(new IntSetting("Lembrar chunks vistas na sessao (0/1)", 0, 1, 1, ""));
	private final IntSetting vrange = add(new IntSetting("Vertical +/- blocos (400 = coluna toda)", 16, 400, 400, ""));
	private final IntSetting maxAlerts = add(new IntSetting("Max alerts", 1, 20, 6, ""));
	private final IntSetting byChance = add(new IntSetting("Cor pela chance de base (0/1)", 0, 1, 1, ""));
	private final ColorSetting color = add(new ColorSetting("Color (se nao for pela chance)", 5));
	private final IntSetting fill = add(new IntSetting("Fill opacity", 5, 60, 25, "%"));
	private final IntSetting autoWp = add(new IntSetting("Auto waypoint (0/1)", 0, 1, 0, ""));
	private final IntSetting raidObs = add(new IntSetting("Obsidiana p/ 'possivelmente raidada' (raidada = 3x)", 20, 2000, 150, ""));
	private final IntSetting showList = add(new IntSetting("Lista de bases na tela (0/1)", 0, 1, 1, ""));
	private final IntSetting plateOn = add(new IntSetting("Imagem na placa (0/1) - pasta 'placas' do jogo", 0, 1, 0, ""));
	private final IntSetting plateRes = add(new IntSetting("Resolucao da imagem (1 16x16, 2 32x32)", 1, 2, 1, ""));
	private final IntSetting plateTint = add(new IntSetting("Cor da chance sobre a imagem", 0, 50, 15, "%"));
	private final IntSetting katanaOn = add(new IntSetting("Katana (0/1)", 0, 1, 1, ""));
	private final IntSetting katanaSize = add(new IntSetting("Tamanho da katana", 2, 12, 5, ""));
	private final IntSetting katanaGlow = add(new IntSetting("Brilho do fio", 0, 100, 60, "%"));
	private final KeybindSetting reloadKey = add(new KeybindSetting("Reload chunks"));

	private final Map<Block, Integer> weights = buildWeights();
	private final Set<Block> trialBlocks = buildTrialBlocks();
	private final Set<Block> villageMarkers = buildVillageMarkers();
	/** cx, cz, lo, hi, score, nivel de raid, y do solo. */
	private final Map<Long, int[]> found = new HashMap<>();
	private final Set<Long> seen = new HashSet<>();
	private final Set<Long> trialZone = new HashSet<>();
	private final Map<Long, int[]> extras = new HashMap<>();
	private final Map<Long, Long> lastScan = new HashMap<>();
	private volatile List<Base> groups = List.of();
	private final Set<Long> raidAlerted = new HashSet<>();
	private int groupCooldown = 0;
	private boolean lastInteresting;
	private net.minecraft.client.multiplayer.ClientLevel lastLevel;

	private volatile int[] plate;
	private volatile int plateN;
	private volatile boolean plateLoading;
	private long plateStamp = -1;
	private int plateCheck = 0;
	private boolean plateWarned;

	private int[][] offsets = null;
	private int offsetsRadius = -1;
	private int cursor = 0;
	private int cooldown = 0;
	private int alertCount = 0;
	private long lastReloadNs;
	private volatile String alertText = null;
	private volatile long alertUntil = 0L;

	/** Uma base: chunks coladas fundidas, com o contorno ja calculado. */
	public static final class Base {
		int[][] chunks;           // {cx, cz, ground, score}
		double[][] edges;         // {x0, z0, x1, z1, groundY} so nas bordas externas
		double[][] corners;       // {x, z}
		int lo, hi, level, obsidian, anchors, crystals, score, chance;
		boolean faint;
		double dist, phase;
		int katanaChunk;          // indice da chunk mais central
		String text() {
			String t = "Base " + chunks.length + (chunks.length == 1 ? " chunk" : " chunks") + " | " + chance + "% | obs " + obsidian + " | anc " + anchors + " | cri " + crystals;
			return level == 2 ? t + " | RAIDADA" : level == 1 ? t + " | possivelmente raidada" : t;
		}
	}

	public SusFinderModule() {
		super("Sus Finder", Category.VISUALS);
		instance = this;
	}

	static int colorFor(int chance) {
		if (chance >= 81) return WHITE;
		if (chance >= 75) return GREEN;
		if (chance >= 50) return YELLOW;
		return RED;
	}

	static int weightOf(String n) {
		// quase nunca aparecem sozinhos
		if (n.endsWith("shulker_box") || n.equals("ender_chest") || n.equals("beacon")
				|| n.equals("enchanting_table")) {
			return 10;
		}
		if (n.equals("hopper") || n.equals("dropper") || n.equals("dispenser") || n.equals("observer")
				|| n.equals("piston") || n.equals("sticky_piston") || n.equals("repeater")
				|| n.equals("comparator") || n.equals("redstone_lamp") || n.equals("note_block")
				|| n.equals("daylight_detector")) {
			return 8;
		}
		// containers e estacoes de trabalho
		if (n.equals("chest") || n.equals("trapped_chest") || n.equals("barrel") || n.equals("furnace")
				|| n.equals("blast_furnace") || n.equals("smoker") || n.equals("anvil")
				|| n.equals("chipped_anvil") || n.equals("damaged_anvil") || n.equals("brewing_stand")
				|| n.equals("smithing_table")) {
			return 4;
		}
		// sinais fortes de jogador: cobre encerado, blocos de metal, tnt, ancora, lodestone, conduit
		if (n.startsWith("waxed_") || n.equals("tnt") || n.equals("respawn_anchor") || n.equals("lodestone")
				|| n.equals("conduit") || n.equals("crafter") || n.equals("jukebox")) {
			return 3;
		}
		// sinais que quase nao nascem sozinhos: bases pequenas e escondidas
		if (n.endsWith("_bed") || n.equals("end_rod") || n.equals("lightning_rod") || n.equals("target")
				|| n.equals("slime_block") || n.equals("honey_block") || n.equals("beehive") || n.equals("bee_nest")
				|| n.equals("cake") || n.equals("flower_pot") || n.equals("lectern") && false) {
			return 3;
		}
		if (n.endsWith("_banner") || n.endsWith("_hanging_sign") || n.endsWith("_wall_hanging_sign")
				|| n.equals("sea_lantern") || n.equals("dried_kelp_block") || n.equals("scaffolding")
				|| n.equals("copper_block") || n.equals("waxed_copper_block")
				|| n.endsWith("_candle") || n.equals("candle") || n.equals("soul_lantern") || n.equals("lantern")) {
			return 2;
		}
		if (n.equals("iron_block") || n.equals("gold_block") || n.equals("diamond_block") || n.equals("emerald_block")
				|| n.equals("netherite_block") || n.equals("redstone_block") || n.equals("lapis_block")) {
			return 2;
		}
		// decoracao que nao nasce natural
		if (n.equals("crafting_table") || n.endsWith("_wool") || n.contains("concrete")
				|| n.endsWith("stained_glass") || n.endsWith("stained_glass_pane")
				|| n.endsWith("glazed_terracotta")) {
			return 2;
		}
		return 0;
	}

	static Map<Block, Integer> buildWeights() {
		Map<Block, Integer> m = new HashMap<>();
		for (Block b : BuiltInRegistries.BLOCK) {
			int w = weightOf(BuiltInRegistries.BLOCK.getKey(b).getPath());
			if (w > 0) m.put(b, w);
		}
		return m;
	}

	/** Blocos tipicos de trial chamber (cobre/tuff/vault). Varios deles na mesma chunk = camara, nao base. */
	static Set<Block> buildTrialBlocks() {
		Set<Block> set = new HashSet<>();
		for (Block b : BuiltInRegistries.BLOCK) {
			String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
			if (n.equals("trial_spawner") || n.equals("vault") || n.contains("copper_bulb")
					|| n.contains("chiseled_copper") || n.contains("copper_grate")
					|| n.equals("tuff_bricks") || n.equals("chiseled_tuff_bricks")
					// cidade antiga e fortaleza: muitos baus, mas nao e base
					|| n.equals("reinforced_deepslate") || n.equals("sculk_shrieker") || n.equals("sculk_catalyst")
					|| n.equals("end_portal_frame")) {
				set.add(b);
			}
		}
		return set;
	}

	/** Blocos que quase so existem em aldeia (jogador raramente junta varios). */
	static Set<Block> buildVillageMarkers() {
		Set<Block> set = new HashSet<>();
		for (Block b : BuiltInRegistries.BLOCK) {
			String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
			if (n.equals("bell") || n.equals("hay_block") || n.equals("composter") || n.equals("lectern")
					|| n.equals("loom") || n.equals("stonecutter") || n.equals("fletching_table")
					|| n.equals("cartography_table") || n.equals("grindstone") || n.equals("cauldron")
					|| n.equals("farmland") || n.equals("path") || n.equals("dirt_path")) {
				set.add(b);
			}
		}
		return set;
	}

	static boolean isTrialSpawner(Block b) {
		String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
		return n.equals("trial_spawner");
	}

	private static boolean isObsidianLike(Block b) {
		return b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN;
	}


	@Override
	public boolean active() {
		return isEnabled();
	}

	@Override
	public void collect(Esp esp) {
		List<Base> gs = groups;
		if (gs.isEmpty()) return;
		var pl = Minecraft.getInstance().player;
		long now = System.currentTimeMillis();
		float fa = fill.get() / 100f;
		int[] img = plateOn.get() == 1 ? plate : null;
		int n = plateN;
		int budget = n >= 32 ? 3 : 8;
		int used = 0;
		for (Base b : gs) {
			int argb = b.level == 2 ? RAIDED_COLOR : b.level == 1 ? RAID_COLOR : byChance.get() == 1 ? colorFor(b.chance) : color.get();
			float fm = b.faint ? 0.45f : 1f;
			float pulse = 0.5f + 0.5f * (float) Math.sin(now / 600.0 + b.phase);
			double y0 = b.lo, y1 = b.hi + 1;
			double near = pl == null ? 0 : b.dist * 16.0;
			boolean full = near < 260; // paredes e linhas altas so de perto
			// paredes fracas e contorno do conjunto (uma linha so em volta de tudo, sem quadrado por chunk)
			for (double[] e : b.edges) {
				if (full) {
					float wa = fa * 0.5f * fm;
					esp.gradQuad(e[0], y0, e[1], e[2], y0, e[3], e[2], y1, e[3], e[0], y1, e[1], argb, wa, wa, wa * 0.15f, wa * 0.15f);
					esp.thinLine(e[0], y0, e[1], e[2], y0, e[3], argb, 0.45f * fm, 1.3f);
					esp.thinLine(e[0], y1, e[1], e[2], y1, e[3], argb, 0.45f * fm, 1.3f);
				}
				double gy = e[4] + 0.15;
				esp.thinLine(e[0], gy, e[1], e[2], gy, e[3], argb, (0.16f + 0.14f * pulse) * fm, 4.5f); // brilho
				esp.thinLine(e[0], gy, e[1], e[2], gy, e[3], argb, 0.95f * fm, 1.8f);
			}
			if (full) for (double[] c : b.corners) esp.thinLine(c[0], y0, c[1], c[0], y1, c[1], argb, 0.5f * fm, 1.2f);
			// placa no solo: um quadrado por chunk, mas sem borda entre elas (parece uma peca so)
			for (int[] c : b.chunks) {
				double x0 = c[0] * 16.0, z0 = c[1] * 16.0, y = c[2] + 0.12;
				if (img != null && used < budget && near < 120) {
					used++;
					drawImage(esp, img, n, x0, c[2], z0, argb, fa);
				} else {
					float pa = fa * fm;
					esp.gradQuad(x0, y, z0, x0 + 16, y, z0, x0 + 16, y, z0 + 16, x0, y, z0 + 16, argb, pa, pa, pa, pa);
				}
			}
			if (katanaOn.get() == 1 && b.chunks.length > 0) {
				int[] c = b.chunks[b.katanaChunk];
				float yaw = (now % 14000L) / 14000f * 360f;
				double bob = Math.sin(now / 900.0 + b.phase) * 0.15;
				esp.katana(c[0] * 16 + 8, c[2] + 0.2 + bob, c[1] * 16 + 8, katanaSize.get(), yaw, argb, katanaGlow.get() / 100f * (0.6f + 0.6f * pulse) * fm);
			}
		}
	}

	/** Imagem como grade de quadrados coloridos no chao; a cor da chance entra so de leve por cima. */
	private void drawImage(Esp esp, int[] img, int n, double x0, double gy, double z0, int chanceArgb, float fa) {
		double cs = 16.0 / n;
		float t = plateTint.get() / 100f;
		float base = Math.min(1f, fa * 3f);
		int cr = (chanceArgb >> 16) & 255, cg = (chanceArgb >> 8) & 255, cb = chanceArgb & 255;
		double y = gy + 0.06;
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < n; i++) {
				int c = img[j * n + i];
				int a = c >>> 24;
				if (a < 10) continue;
				int r = Math.round(((c >> 16) & 255) * (1f - t) + cr * t);
				int g = Math.round(((c >> 8) & 255) * (1f - t) + cg * t);
				int b = Math.round((c & 255) * (1f - t) + cb * t);
				float al = a / 255f * base;
				double ax = x0 + i * cs, az = z0 + j * cs;
				esp.gradQuad(ax, y, az, ax + cs, y, az, ax + cs, y, az + cs, ax, y, az + cs,
						0xFF000000 | (r << 16) | (g << 8) | b, al, al, al, al);
			}
		}
	}

	private void refreshPlate() {
		if (plateOn.get() == 0 || plateLoading) return;
		java.nio.file.Path dir = com.witch.config.Folders.get("placas");
		java.nio.file.Path f = PlateImage.find(dir);
		int n = plateRes.get() == 2 ? 32 : 16;
		long stamp = -2;
		try { if (f != null) stamp = java.nio.file.Files.getLastModifiedTime(f).toMillis() * 4 + n; } catch (Throwable ignored) { }
		if (stamp == plateStamp) return;
		plateStamp = stamp;
		if (f == null) {
			plate = null;
			if (!plateWarned) {
				plateWarned = true;
				try { java.nio.file.Files.createDirectories(dir); } catch (Throwable ignored) { }
				com.witch.gui.Toasts.push("Sus Solo: coloque um png/jpg na pasta 'placas' do jogo", false);
			}
			return;
		}
		plateLoading = true;
		final java.nio.file.Path ff = f;
		Thread th = new Thread(() -> {
			int[] px = PlateImage.load(ff, n);
			plateN = n;
			plate = px;
			if (px == null) {
				Minecraft.getInstance().execute(() -> com.witch.gui.Toasts.push("Sus Solo: nao consegui ler a imagem (jpg pode nao funcionar neste aparelho; use png)", false));
			}
			plateLoading = false;
		}, "witch-plate");
		th.setDaemon(true);
		th.start();
	}


	@Override
	protected void onEnable() {
		plateStamp = -1;
		plateWarned = false;
		cooldown = 0;
		cursor = 0;
		alertCount = 0;
		seen.clear();
	}

	@Override
	protected void onDisable() {
		reset();
	}

	private void reset() {
		lastScan.clear();
		found.clear();
		seen.clear();
		trialZone.clear();
		extras.clear();
		groups = List.of();
		raidAlerted.clear();
		alertText = null;
		alertUntil = 0L;
		alertCount = 0;
		cursor = 0;
		cooldown = 0;
	}

	private void buildOffsets(int r) {
		List<int[]> list = new ArrayList<>();
		for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) list.add(new int[]{dx, dz});
		list.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
		offsets = list.toArray(new int[0][]);
		offsetsRadius = r;
		cursor = 0;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		int rk = reloadKey.key();
		if (rk != 0) {
			boolean down = InputConstants.isKeyDown(mc.getWindow(), rk);
			if (down && !reloadKey.wasDown && mc.screen == null && System.nanoTime() - lastReloadNs > 3_000_000_000L) {
				lastReloadNs = System.nanoTime();
				reset();
			}
			reloadKey.wasDown = down;
		} else {
			reloadKey.wasDown = false;
		}
		if (--plateCheck <= 0) {
			plateCheck = 60;
			refreshPlate();
		}
		if (--cooldown > 0) return;
		cooldown = 1;

		var level = mc.level;
		var player = mc.player;
		if (player == null || level == null) {
			found.clear();
			groups = List.of();
			lastLevel = null;
			return;
		}
		if (level != lastLevel) {
			lastLevel = level;
			reset();
		}
		int r = radius.get();
		if (offsets == null || offsetsRadius != r) buildOffsets(r);
		BlockPos pp = player.blockPosition();
		int pcx = pp.getX() >> 4;
		int pcz = pp.getZ() >> 4;

		long t0 = System.nanoTime();
		int scanned = 0;
		int pw = Math.max(0, Math.min(2, power.get() - 1));
		for (int steps = 0; steps < offsets.length && steps < 600 * (pw + 1); steps++) {
			int[] off = offsets[cursor];
			cursor = (cursor + 1) % offsets.length;
			int cx = pcx + off[0];
			int cz = pcz + off[1];
			if (!level.getChunkSource().hasChunk(cx, cz)) continue;
			long ck = key(cx, cz);
			Long due = lastScan.get(ck);
			long gt = level.getGameTime();
			if (due != null && gt < due) continue;
			lastInteresting = false;
			scanChunk(level, cx, cz, pp.getY(), player);
			lastScan.put(ck, gt + (lastInteresting ? RESCAN_ACTIVE : RESCAN_QUIET));
			scanned++;
			if (scanned >= MAX_SCANS_PER_TICK[pw] || System.nanoTime() - t0 > SCAN_BUDGET_NS[pw]) break;
		}

		if (lastScan.size() > 40000) lastScan.clear();
		if (remember.get() == 1) {
			if (found.size() > MEMORY_CAP) {
				List<int[]> far = new ArrayList<>(found.values());
				far.sort((a, b) -> Integer.compare(Math.abs(b[0] - pcx) + Math.abs(b[1] - pcz), Math.abs(a[0] - pcx) + Math.abs(a[1] - pcz)));
				for (int i = 0; i < far.size() - MEMORY_CAP; i++) found.remove(key(far.get(i)[0], far.get(i)[1]));
			}
		} else {
			found.values().removeIf(v -> Math.abs(v[0] - pcx) > r + 1 || Math.abs(v[1] - pcz) > r + 1);
			extras.keySet().removeIf(k -> Math.abs((int) (k >> 32) - pcx) > r + 2 || Math.abs((int) (long) k - pcz) > r + 2);
		}
		if (extras.size() > MEMORY_CAP) extras.keySet().removeIf(k -> Math.abs((int) (k >> 32) - pcx) > r + 8 || Math.abs((int) (long) k - pcz) > r + 8);
		if (--groupCooldown <= 0) {
			groupCooldown = 10;
			buildGroups(level, pcx, pcz);
		}
	}

	/** Funde chunks coladas (8 vizinhas) numa base, calcula o contorno externo, soma obsidiana/ancoras/cristais e classifica. */
	private void buildGroups(net.minecraft.client.multiplayer.ClientLevel level, int pcx, int pcz) {
		if (found.isEmpty()) {
			groups = List.of();
			return;
		}
		Map<Long, Integer> crystals = new HashMap<>();
		for (var e : level.entitiesForRendering()) {
			if (e instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal) {
				crystals.merge(key((int) Math.floor(e.getX()) >> 4, (int) Math.floor(e.getZ()) >> 4), 1, Integer::sum);
			}
		}
		Set<Long> left = new HashSet<>(found.keySet());
		List<Base> out = new ArrayList<>();
		int T = raidObs.get();
		int thr = threshold.get();
		while (!left.isEmpty()) {
			long start = left.iterator().next();
			List<Long> comp = new ArrayList<>();
			java.util.ArrayDeque<Long> q = new java.util.ArrayDeque<>();
			q.add(start);
			left.remove(start);
			while (!q.isEmpty()) {
				long k = q.poll();
				comp.add(k);
				int kx = (int) (k >> 32), kz = (int) k;
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						long nk = key(kx + dx, kz + dz);
						if (left.remove(nk)) q.add(nk);
					}
				}
			}
			Set<Long> inComp = new HashSet<>(comp);
			Set<Long> area = new HashSet<>();
			for (long k : comp) {
				int kx = (int) (k >> 32), kz = (int) k;
				for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) area.add(key(kx + dx, kz + dz));
			}
			int obs = 0, anc = 0, cri = 0;
			for (long k : area) {
				int[] ex = extras.get(k);
				if (ex != null) { obs += ex[0]; anc += ex[1]; }
				Integer c = crystals.get(k);
				if (c != null) cri += c;
			}
			int lvl = obs >= T * 3 || (obs >= T && cri >= 2) ? 2 : obs >= T ? 1 : 0;
			Base b = new Base();
			b.chunks = new int[comp.size()][];
			List<double[]> edges = new ArrayList<>();
			Set<Long> cornerSet = new HashSet<>();
			List<double[]> corners = new ArrayList<>();
			int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, total = 0, maxScore = 0;
			double sx = 0, sz = 0;
			for (long k : comp) {
				sx += (int) (k >> 32); sz += (int) k;
			}
			sx /= comp.size(); sz /= comp.size();
			double bestD = 1e18;
			int i = 0;
			for (long k : comp) {
				int kx = (int) (k >> 32), kz = (int) k;
				int[] v = found.get(k);
				if (v == null) { b.chunks[i++] = new int[]{kx, kz, 64, 0}; continue; }
				v[5] = lvl;
				b.chunks[i] = new int[]{kx, kz, v[6], v[4]};
				if (v[2] < lo) lo = v[2];
				if (v[3] > hi) hi = v[3];
				total += v[4];
				maxScore = Math.max(maxScore, v[4]);
				double d = (kx - sx) * (kx - sx) + (kz - sz) * (kz - sz);
				if (d < bestD) { bestD = d; b.katanaChunk = i; }
				double x0 = kx * 16.0, z0 = kz * 16.0, x1 = x0 + 16, z1 = z0 + 16;
				double gy = v[6];
				// so as bordas sem vizinha de 4 lados dentro do mesmo conjunto
				if (!inComp.contains(key(kx, kz - 1))) edges.add(new double[]{x0, z0, x1, z0, gy});
				if (!inComp.contains(key(kx, kz + 1))) edges.add(new double[]{x0, z1, x1, z1, gy});
				if (!inComp.contains(key(kx - 1, kz))) edges.add(new double[]{x0, z0, x0, z1, gy});
				if (!inComp.contains(key(kx + 1, kz))) edges.add(new double[]{x1, z0, x1, z1, gy});
				i++;
			}
			for (double[] e : edges) {
				for (int p = 0; p < 2; p++) {
					double cx = e[p * 2], cz = e[p * 2 + 1];
					if (cornerSet.add(((long) Math.round(cx) << 32) ^ (Math.round(cz) & 0xFFFFFFFFL))) corners.add(new double[]{cx, cz});
				}
			}
			b.edges = edges.toArray(new double[0][]);
			b.corners = corners.toArray(new double[0][]);
			b.lo = lo == Integer.MAX_VALUE ? 0 : lo;
			b.hi = hi == Integer.MIN_VALUE ? 0 : hi;
			b.level = lvl;
			b.obsidian = obs; b.anchors = anc; b.crystals = cri;
			b.score = total;
			b.chance = (int) Math.min(99, Math.round(total * 100.0 / (total + K)));
			b.faint = maxScore < thr;
			b.dist = Math.hypot(sx - pcx, sz - pcz);
			b.phase = (start & 0xFF) * 0.7;
			if (lvl > 0 && raidAlerted.add(start)) {
				alertText = lvl == 2 ? "Base raidada" : "Base possivelmente raidada";
				alertUntil = System.currentTimeMillis() + ALERT_DISPLAY_MS;
			}
			out.add(b);
		}
		out.sort((a, c) -> Double.compare(a.dist, c.dist));
		groups = out;
	}

	private static long key(int cx, int cz) {
		return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
	}

	private void scanChunk(net.minecraft.client.multiplayer.ClientLevel level, int cx, int cz, int py,
			net.minecraft.client.player.LocalPlayer player) {
		int vr = vrange.get();
		int minY = Math.max(level.getMinY(), py - vr);
		int maxY = Math.min(level.getMaxY(), py + vr);
		long key = key(cx, cz);
		boolean deep = false;
		try {
			int bx = cx * 16 + 8, bz = cz * 16 + 8;
			for (int by = -48; by <= -16 && !deep; by += 16) {
				if (by >= level.getMinY() && by <= level.getMaxY()
						&& level.getBiome(new BlockPos(bx, by, bz)).is(Biomes.DEEP_DARK)) deep = true;
			}
		} catch (Throwable ignored) { }
		if (deep) {
			ignoreZone(cx, cz);
			return;
		}
		int[] acc = {0, Integer.MAX_VALUE, Integer.MIN_VALUE, 0, 0, 0, 0, 0};
		boolean[] trial = {false};
		SectionScan.chunk(level, cx, cz, minY, maxY,
				st -> weights.containsKey(st.getBlock()) || trialBlocks.contains(st.getBlock())
						|| villageMarkers.contains(st.getBlock()) || isObsidianLike(st.getBlock()),
				(x, y, z, st) -> {
					Block block = st.getBlock();
					boolean any = false;
					if (isObsidianLike(block)) acc[4]++;
					if (block == Blocks.RESPAWN_ANCHOR) acc[5]++;
					if (villageMarkers.contains(block)) acc[6]++;
					if (isTrialSpawner(block)) { trial[0] = true; any = true; }
					if (trialBlocks.contains(block)) { acc[3]++; any = true; }
					Integer w = weights.get(block);
					if (w != null) {
						acc[0] += w;
						if (w <= 4) acc[7] += w;
						any = true;
					}
					if (any) {
						if (y < acc[1]) acc[1] = y;
						if (y > acc[2]) acc[2] = y;
					}
				});
		int score = acc[0];
		int lo = acc[1], hi = acc[2];
		int markers = acc[3];
		if (acc[4] > 0 || acc[5] > 0) extras.put(key, new int[]{acc[4], acc[5]});
		else extras.remove(key);
		lastInteresting = score > 0 || markers > 0 || acc[4] > 0;
		if (trial[0] || markers >= 6) {
			ignoreZone(cx, cz);
			return;
		}
		if (trialZone.contains(key)) {
			found.remove(key);
			seen.add(key);
			return;
		}
		if (acc[6] >= 3) score -= acc[7];

		boolean strong = score >= threshold.get();
		boolean faint = !strong && weak.get() > 0 && score >= weak.get();
		if (strong || faint) {
			int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, cx * 16 + 8, cz * 16 + 8);
			boolean isNew = !found.containsKey(key);
			int[] old = found.get(key);
			found.put(key, new int[]{cx, cz, lo, hi, score, old == null ? 0 : old[5], ground});
			if (isNew && strong) {
				tryAlert(key, cx, cz, player, score, (lo + hi) / 2);
				if (autoWp.get() == 1 && !nearSeen(cx, cz, key)) Waypoints.addAuto("Base", cx * 16 + 8, (lo + hi) / 2, cz * 16 + 8);
			}
		} else {
			found.remove(key);
		}
	}

	private boolean nearSeen(int cx, int cz, long self) {
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			long k = key(cx + dx, cz + dz);
			if (k != self && seen.contains(k)) return true;
		}
		return false;
	}

	private void ignoreZone(int cx, int cz) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				long nk = key(cx + dx, cz + dz);
				trialZone.add(nk);
				found.remove(nk);
				seen.add(nk);
			}
		}
	}

	/** Avisa uma vez por base: se uma chunk vizinha ja avisou, esta so entra em "seen" (e a mesma base crescendo). */
	private void tryAlert(long key, int cx, int cz, net.minecraft.client.player.LocalPlayer player, int score, int midY) {
		if (seen.contains(key)) return;
		boolean same = nearSeen(cx, cz, key);
		seen.add(key);
		if (same) return;
		if (alertCount >= maxAlerts.get()) return;
		alertCount++;
		int chance = (int) Math.min(99, Math.round(score * 100.0 / (score + K)));
		alertText = "Base suspeita: " + chance + "%  (Y " + midY + ")";
		alertUntil = System.currentTimeMillis() + ALERT_DISPLAY_MS;
		if (GuiSettingsModule.sounds()) Sfx.alert(chance >= 75 ? 1.3f : 1.0f); else player.playSound(SoundEvents.PLAYER_LEVELUP, 0.7f, 1.0f);
	}

	public static void drawHud(GuiGraphics g) {
		if (instance == null || !instance.isEnabled()) return;
		instance.drawList(g);
		String text = instance.alertText;
		long until = instance.alertUntil;
		if (text == null || System.currentTimeMillis() > until) return;
		long left = until - System.currentTimeMillis();
		float a = left > 500 ? 1f : Math.max(0f, left / 500f);
		com.witch.gui.Hud.alert(g, text, 0xFFE8C56A, a);
	}

	private void drawList(GuiGraphics g) {
		if (showList.get() == 0) return;
		List<Base> gs = groups;
		if (gs.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		int sh = mc.getWindow().getGuiScaledHeight();
		int n = Math.min(4, gs.size());
		int h = com.witch.gui.Hud.rowH();
		int y = sh / 2 - 20;
		for (int i = 0; i < n; i++) {
			Base gr = gs.get(i);
			String t = gr.text();
			int w = com.witch.gui.Hud.tw(t) + 17;
			int accent = gr.level == 2 ? RAIDED_COLOR : gr.level == 1 ? RAID_COLOR : colorFor(gr.chance);
			com.witch.gui.Hud.pill(g, 5, y, w, h, 1f);
			com.witch.gui.Hud.dot(g, 11, y + h / 2, accent);
			com.witch.gui.Hud.text(g, t, 17, y + (h - com.witch.gui.Hud.th()) / 2, com.witch.gui.Hud.WHITE);
			y += h + 2;
		}
	}
}
