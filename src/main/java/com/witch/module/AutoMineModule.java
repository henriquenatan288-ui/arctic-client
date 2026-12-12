package com.witch.module;

import com.mojang.blaze3d.platform.InputConstants;
import com.witch.setting.IntSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Auto Mine (bot): escolhe um minerio, acha o mais proximo, traca um caminho SEGURO (A*) e minera ate la, cavando
 * tuneis e escadas quando preciso. Mata monstros que chegam perto e para se a vida ficar baixa.
 *
 * Seguranca do caminho: nunca pisa nem cava ao lado de agua/lava, nao cai mais de 1 bloco, nao cava debaixo de
 * areia/cascalho, nao quebra bau/spawner/obsidiana, evita fogo, teia, cacto e magma.
 * Limites: nao desvia de buracos que ele nao ve, nao come, nao esvazia inventario cheio. Servidores com anticheat
 * podem detectar movimento/mineracao automatica.
 */
public class AutoMineModule extends Module {
	private final IntSetting ore = add(new IntSetting("Minerio (1 Diamante 2 Ferro 3 Ouro 4 Redstone 5 Lapis 6 Esmeralda 7 Carvao)", 1, 7, 1, ""));
	private final IntSetting radius = add(new IntSetting("Raio de busca", 8, 40, 24, ""));
	private final IntSetting mobs = add(new IntSetting("Matar mobs (0/1)", 0, 1, 1, ""));
	private final IntSetting minHp = add(new IntSetting("Parar com vida (coracoes)", 1, 10, 4, ""));

	private static final Block[][] ORES = {
		{Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE},
		{Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE},
		{Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE},
		{Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE},
		{Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE},
		{Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE},
		{Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE},
	};
	private static final String[] NAMES = {"diamante", "ferro", "ouro", "redstone", "lapis", "esmeralda", "carvao"};

	private static final int MAX_NODES = 5000;
	private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	private BlockPos target;
	private List<BlockPos> path = new ArrayList<>();
	private int idx;
	private int nodeTicks, replans, searchCd, waitAfterBreak, fightWait, stuckTicks;
	private BlockPos breaking;
	private final Set<Long> bad = new HashSet<>();
	private final Map<Integer, Long> ignoreMob = new HashMap<>();
	private boolean keysHeld;
	private int savedSlot = -1;
	private long lastMsg;
	private long tickNo;

	public AutoMineModule() {
		super("Ore Miner Bot", Category.UTILITY);
	}

	@Override
	protected void onEnable() {
		reset();
	}

	@Override
	protected void onDisable() {
		var mc = Minecraft.getInstance();
		if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();
		releaseKeys(mc);
		restoreSlot(mc);
		reset();
	}

	private void reset() {
		target = null;
		path = new ArrayList<>();
		idx = 0;
		nodeTicks = replans = searchCd = waitAfterBreak = fightWait = stuckTicks = 0;
		breaking = null;
		bad.clear();
		ignoreMob.clear();
	}

	// ---------------- tick ----------------

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		tickNo++;
		if (p == null || mc.level == null || mc.gameMode == null) return;
		if (mc.screen != null || !p.isAlive() || p.isSpectator()) {
			releaseKeys(mc);
			return;
		}
		if (p.getHealth() <= minHp.get() * 2f) {
			stop(mc, p, "vida baixa - bot parado");
			return;
		}
		if (p.isInLava() || p.isOnFire()) {
			stop(mc, p, "fogo/lava - bot parado");
			return;
		}
		if (mobs.get() == 1 && fight(mc, p)) return;

		if (waitAfterBreak > 0) { waitAfterBreak--; releaseKeys(mc); return; }

		if (target == null) {
			releaseKeys(mc);
			if (--searchCd > 0) return;
			searchCd = 20;
			if (!pickTarget(mc, p)) {
				say(p, "nenhum " + NAMES[ore.get() - 1] + " por perto (raio " + radius.get() + ")");
				return;
			}
		}
		if (!mc.level.getBlockState(target).is(oreBlocks()[0]) && !mc.level.getBlockState(target).is(oreBlocks()[1])) {
			target = null; // alguem minerou, ou mudou
			return;
		}
		if (idx >= path.size()) { mine(mc, p); return; }
		follow(mc, p);
	}

	private void stop(Minecraft mc, LocalPlayer p, String why) {
		p.displayClientMessage(Component.literal("[Auto Mine] " + why), true);
		if (isEnabled()) toggle();
	}

	// ---------------- alvo ----------------

	private Block[] oreBlocks() {
		return ORES[ore.get() - 1];
	}

	private boolean pickTarget(Minecraft mc, LocalPlayer p) {
		Level lv = mc.level;
		Block[] ob = oreBlocks();
		BlockPos pp = p.blockPosition();
		int r = radius.get();
		BlockPos best = null;
		double bd = Double.MAX_VALUE;
		int y0 = Math.max(lv.getMinY(), pp.getY() - r), y1 = Math.min(lv.getMaxY(), pp.getY() + r);
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		for (int x = pp.getX() - r; x <= pp.getX() + r; x++) {
			for (int z = pp.getZ() - r; z <= pp.getZ() + r; z++) {
				if (!lv.hasChunk(x >> 4, z >> 4)) continue;
				for (int y = y0; y <= y1; y++) {
					m.set(x, y, z);
					BlockState st = lv.getBlockState(m);
					if (!st.is(ob[0]) && !st.is(ob[1])) continue;
					double d = pp.distSqr(m);
					if (d >= bd) continue;
					if (bad.contains(m.asLong()) || nearLiquid(lv, m)) continue;
					bd = d;
					best = m.immutable();
				}
			}
		}
		if (best == null) return false;
		List<BlockPos> pth = plan(lv, pp, best, r + 8);
		if (pth == null) {
			bad.add(best.asLong());
			return false;
		}
		target = best;
		path = pth;
		idx = 0;
		nodeTicks = replans = 0;
		say(p, "indo ao " + NAMES[ore.get() - 1] + " (" + best.getX() + " " + best.getY() + " " + best.getZ() + "), " + pth.size() + " passos");
		return true;
	}

	// ---------------- seguranca de blocos ----------------

	private static boolean nearLiquid(Level lv, BlockPos c) {
		for (Direction d : Direction.values()) {
			if (!lv.getBlockState(c.relative(d)).getFluidState().isEmpty()) return true;
		}
		return !lv.getBlockState(c).getFluidState().isEmpty();
	}

	private static boolean danger(BlockState st) {
		return st.is(Blocks.FIRE) || st.is(Blocks.SOUL_FIRE) || st.is(Blocks.COBWEB) || st.is(Blocks.SWEET_BERRY_BUSH)
				|| st.is(Blocks.CACTUS) || st.is(Blocks.MAGMA_BLOCK) || st.is(Blocks.POWDER_SNOW) || st.is(Blocks.CAMPFIRE)
				|| st.is(Blocks.SOUL_CAMPFIRE) || st.is(Blocks.WITHER_ROSE);
	}

	/** Livre para atravessar sem quebrar. */
	private static boolean passable(Level lv, BlockPos c) {
		BlockState st = lv.getBlockState(c);
		return st.getFluidState().isEmpty() && !danger(st) && st.getCollisionShape(lv, c).isEmpty();
	}

	/** Bloco que o bot pode quebrar para abrir caminho. */
	private static boolean minable(Level lv, BlockPos c) {
		BlockState st = lv.getBlockState(c);
		if (!st.getFluidState().isEmpty() || danger(st) || st.isAir()) return false;
		if (st.getCollisionShape(lv, c).isEmpty()) return false;
		float h = st.getDestroySpeed(lv, c);
		return h >= 0f && h <= 25f && !st.hasBlockEntity();
	}

	private static boolean gravityAbove(Level lv, BlockPos c) {
		BlockState a = lv.getBlockState(c.above());
		return a.is(Blocks.SAND) || a.is(Blocks.RED_SAND) || a.is(Blocks.GRAVEL) || a.is(Blocks.ANVIL);
	}

	/** Celula que o caminho atravessa: livre ou minavel, sem agua/lava por perto e sem cascalho caindo em cima. */
	private static int cellCost(Level lv, BlockPos c) {
		if (nearLiquid(lv, c)) return -1;
		if (passable(lv, c)) return 0;
		if (minable(lv, c) && !gravityAbove(lv, c)) return 3;
		return -1;
	}

	private static boolean floorOk(Level lv, BlockPos below) {
		BlockState st = lv.getBlockState(below);
		return st.getFluidState().isEmpty() && !danger(st) && !st.getCollisionShape(lv, below).isEmpty();
	}

	// ---------------- A* ----------------

	private static final class N {
		final int x, y, z;
		float g, f;
		N parent;
		N(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
	}

	private static boolean goal(BlockPos t, int x, int y, int z) {
		return Math.abs(x - t.getX()) + Math.abs(y - t.getY()) + Math.abs(z - t.getZ()) == 1
				|| Math.abs(x - t.getX()) + Math.abs(y + 1 - t.getY()) + Math.abs(z - t.getZ()) == 1;
	}

	private static float h(BlockPos t, int x, int y, int z) {
		return Math.max(0, Math.abs(x - t.getX()) + Math.abs(y - t.getY()) + Math.abs(z - t.getZ()) - 1);
	}

	private List<BlockPos> plan(Level lv, BlockPos start, BlockPos t, int bound) {
		PriorityQueue<N> open = new PriorityQueue<>(Comparator.comparingDouble(a -> a.f));
		Map<Long, N> seen = new HashMap<>();
		N s = new N(start.getX(), start.getY(), start.getZ());
		s.f = h(t, s.x, s.y, s.z);
		open.add(s);
		seen.put(start.asLong(), s);
		Set<Long> closed = new HashSet<>();
		int expanded = 0;
		BlockPos.MutableBlockPos a = new BlockPos.MutableBlockPos();
		while (!open.isEmpty() && expanded++ < MAX_NODES) {
			N n = open.poll();
			long nk = BlockPos.asLong(n.x, n.y, n.z);
			if (!closed.add(nk)) continue;
			if (goal(t, n.x, n.y, n.z)) {
				List<BlockPos> out = new ArrayList<>();
				for (N c = n; c.parent != null; c = c.parent) out.add(new BlockPos(c.x, c.y, c.z));
				java.util.Collections.reverse(out);
				return out;
			}
			for (int[] d : DIRS) {
				int nx = n.x + d[0], nz = n.z + d[1];
				if (Math.abs(nx - start.getX()) > bound || Math.abs(nz - start.getZ()) > bound) continue;
				for (int dy = 1; dy >= -1; dy--) {
					int ny = n.y + dy;
					if (ny < lv.getMinY() + 1 || ny > lv.getMaxY() - 3) continue;
					float cost = dy == 0 ? 1f : dy > 0 ? 1.6f : 1.4f;
					int extra = 0;
					boolean ok = true;
					// celulas que o corpo ocupa/atravessa neste passo
					int[][] cells;
					if (dy > 0) cells = new int[][] {{n.x, n.y + 2, n.z}, {nx, ny, nz}, {nx, ny + 1, nz}};
					else if (dy < 0) cells = new int[][] {{nx, n.y, nz}, {nx, n.y + 1, nz}, {nx, ny, nz}};
					else cells = new int[][] {{nx, ny, nz}, {nx, ny + 1, nz}};
					for (int[] c : cells) {
						int cc = cellCost(lv, a.set(c[0], c[1], c[2]));
						if (cc < 0) { ok = false; break; }
						extra += cc;
					}
					if (!ok) continue;
					a.set(nx, ny - 1, nz);
					if (!floorOk(lv, a) || nearLiquid(lv, a)) continue;
					// nao quebrar o proprio minerio alvo no meio do caminho (so no fim)
					if (nx == t.getX() && ny == t.getY() && nz == t.getZ()) continue;
					if (nx == t.getX() && ny + 1 == t.getY() && nz == t.getZ()) continue;
					long k = BlockPos.asLong(nx, ny, nz);
					if (closed.contains(k)) continue;
					float g = n.g + cost + extra;
					N old = seen.get(k);
					if (old != null && old.g <= g) continue;
					N nn = new N(nx, ny, nz);
					nn.g = g;
					nn.f = g + h(t, nx, ny, nz);
					nn.parent = n;
					seen.put(k, nn);
					open.add(nn);
				}
			}
		}
		return null;
	}

	// ---------------- execucao do caminho ----------------

	private void follow(Minecraft mc, LocalPlayer p) {
		Level lv = mc.level;
		BlockPos node = path.get(idx);
		BlockPos prev = idx == 0 ? null : path.get(idx - 1);
		double cx = node.getX() + 0.5, cz = node.getZ() + 0.5;
		boolean at = p.blockPosition().equals(node) && Math.abs(p.getX() - cx) < 0.35 && Math.abs(p.getZ() - cz) < 0.35;
		if (at) { idx++; nodeTicks = 0; stuckTicks = 0; return; }

		if (++nodeTicks > 140) { replan(mc, p); return; }

		// reconfere a seguranca do proximo passo (lava pode ter escorrido)
		if (nearLiquid(lv, node) || nearLiquid(lv, node.above())) { replan(mc, p); return; }

		// celulas do passo que ainda estao solidas: quebra uma de cada vez, parado
		BlockPos[] need = {node, node.above(), prev != null && node.getY() > prev.getY() ? prev.above(2)
				: (node.getY() < p.blockPosition().getY() ? p.blockPosition().above(2) : null)};
		for (BlockPos c : need) {
			if (c == null) continue;
			if (!passable(lv, c) && lv.getBlockState(c).getFluidState().isEmpty() && !lv.getBlockState(c).getCollisionShape(lv, c).isEmpty()) {
				if (!minable(lv, c)) { replan(mc, p); return; }
				releaseKeys(mc);
				breakBlock(mc, p, c);
				return;
			}
		}
		breaking = null;

		// anda ate o centro do proximo no
		boolean aimed = turn(p, cx, p.getEyeY(), cz, 28f, true);
		keysHeld = true;
		mc.options.keyUp.setDown(aimed);
		boolean up = node.getY() > p.blockPosition().getY();
		mc.options.keyJump.setDown(p.onGround() && (up || p.horizontalCollision));
		p.setXRot(Mth.clamp(p.getXRot(), -10f, 25f));
		if (p.getDeltaMovement().horizontalDistanceSqr() < 1.0E-4 && p.onGround()) {
			if (++stuckTicks > 50) replan(mc, p);
		} else stuckTicks = 0;
	}

	private void replan(Minecraft mc, LocalPlayer p) {
		releaseKeys(mc);
		stuckTicks = 0;
		nodeTicks = 0;
		if (target == null) return;
		if (++replans > 3) {
			bad.add(target.asLong());
			target = null;
			return;
		}
		List<BlockPos> pth = plan(mc.level, p.blockPosition(), target, radius.get() + 8);
		if (pth == null) { bad.add(target.asLong()); target = null; return; }
		path = pth;
		idx = 0;
	}

	private void mine(Minecraft mc, LocalPlayer p) {
		releaseKeys(mc);
		if (nearLiquid(mc.level, target)) { bad.add(target.asLong()); target = null; return; }
		breakBlock(mc, p, target);
		if (mc.level.getBlockState(target).isAir()) {
			target = null;
			breaking = null;
			waitAfterBreak = 6;
			searchCd = 0;
		}
	}

	/** Mira no bloco, equipa a picareta e quebra ate sumir (um tick por chamada). */
	private void breakBlock(Minecraft mc, LocalPlayer p, BlockPos c) {
		equip(mc, p, "pickaxe");
		double bx = c.getX() + 0.5, by = c.getY() + 0.5, bz = c.getZ() + 0.5;
		boolean aimed = turn(p, bx, by, bz, 40f, false);
		if (!aimed) return;
		if (p.getEyePosition().distanceToSqr(bx, by, bz) > 4.6 * 4.6) { replan(mc, p); return; }
		Direction face = Direction.getApproximateNearest(p.getX() - bx, p.getEyeY() - by, p.getZ() - bz);
		if (breaking == null || !breaking.equals(c)) {
			mc.gameMode.startDestroyBlock(c, face);
			breaking = c.immutable();
		} else {
			mc.gameMode.continueDestroyBlock(c, face);
		}
		p.swing(InteractionHand.MAIN_HAND);
	}

	// ---------------- monstros ----------------

	private boolean fight(Minecraft mc, LocalPlayer p) {
		Monster best = null;
		double bd = 7.0 * 7.0;
		for (Monster m : mc.level.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(7.0))) {
			if (!m.isAlive()) continue;
			Long until = ignoreMob.get(m.getId());
			if (until != null && tickNo < until) continue;
			double d = m.distanceToSqr(p);
			if (d < bd) { bd = d; best = m; }
		}
		if (best == null) { fightWait = 0; return false; }
		releaseKeys(mc);
		if (mc.gameMode.isDestroying()) mc.gameMode.stopDestroyBlock();
		breaking = null;
		if (!equip(mc, p, "sword")) equip(mc, p, "axe");
		double dist = Math.sqrt(bd);
		boolean aimed = turn(p, best.getX(), best.getY() + best.getBbHeight() * 0.6, best.getZ(), 40f, false);
		if (dist <= 3.0) {
			fightWait = 0;
			if (aimed && p.getAttackStrengthScale(0f) >= 0.95f) {
				mc.gameMode.attack(p, best);
				p.swing(InteractionHand.MAIN_HAND);
			}
		} else if (++fightWait > 80) {
			ignoreMob.put(best.getId(), tickNo + 600);
			fightWait = 0;
		} else if (aimed && groundAhead(mc, p)) {
			keysHeld = true;
			mc.options.keyUp.setDown(true);
		}
		say(p, "lutando contra " + best.getName().getString());
		return true;
	}

	private static boolean groundAhead(Minecraft mc, LocalPlayer p) {
		double rad = Math.toRadians(p.getYRot());
		BlockPos ahead = BlockPos.containing(p.getX() - Math.sin(rad), p.getY(), p.getZ() + Math.cos(rad));
		for (int i = 0; i <= 1; i++) {
			BlockState st = mc.level.getBlockState(ahead.below(i + 1));
			if (!st.getFluidState().isEmpty() || danger(st)) return false;
			if (!st.getCollisionShape(mc.level, ahead.below(i + 1)).isEmpty()) return true;
		}
		return false;
	}

	// ---------------- util ----------------

	/** Gira a camera ate o ponto (suave). Retorna true se ja esta alinhada. yawOnly: nao mexe no pitch. */
	private static boolean turn(LocalPlayer p, double tx, double ty, double tz, float step, boolean yawOnly) {
		double dx = tx - p.getX(), dy = ty - p.getEyeY(), dz = tz - p.getZ();
		float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		float dyaw = Mth.wrapDegrees(yaw - p.getYRot()), dp = pitch - p.getXRot();
		p.setYRot(p.getYRot() + Mth.clamp(dyaw, -step, step));
		if (!yawOnly) p.setXRot(Mth.clamp(p.getXRot() + Mth.clamp(dp, -step, step), -90f, 90f));
		p.yRotO = p.getYRot();
		p.xRotO = p.getXRot();
		return Math.abs(dyaw) < (yawOnly ? 25f : 8f) && (yawOnly || Math.abs(dp) < 10f);
	}

	private boolean equip(Minecraft mc, LocalPlayer p, String kind) {
		var inv = p.getInventory();
		if (BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).getPath().endsWith(kind)) return true;
		for (int i = 0; i < 9; i++) {
			var it = inv.getItem(i).getItem();
			if (BuiltInRegistries.ITEM.getKey(it).getPath().endsWith(kind)) {
				if (savedSlot < 0) savedSlot = inv.getSelectedSlot();
				inv.setSelectedSlot(i);
				return true;
			}
		}
		return false;
	}

	private void restoreSlot(Minecraft mc) {
		if (savedSlot >= 0 && mc.player != null) mc.player.getInventory().setSelectedSlot(savedSlot);
		savedSlot = -1;
	}

	/** Devolve as teclas ao estado fisico do teclado. */
	private void releaseKeys(Minecraft mc) {
		if (!keysHeld) return;
		keysHeld = false;
		try {
			for (KeyMapping kb : new KeyMapping[] {mc.options.keyUp, mc.options.keyJump}) {
				kb.setDown(InputConstants.isKeyDown(mc.getWindow(), kb.getDefaultKey().getValue()));
			}
		} catch (Throwable t) {
			mc.options.keyUp.setDown(false);
			mc.options.keyJump.setDown(false);
		}
	}

	private void say(LocalPlayer p, String s) {
		long now = System.currentTimeMillis();
		if (now - lastMsg < 1500L) return;
		lastMsg = now;
		p.displayClientMessage(Component.literal("[Auto Mine] " + s), true);
	}
}
