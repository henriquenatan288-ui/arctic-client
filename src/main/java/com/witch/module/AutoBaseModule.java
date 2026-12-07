package com.witch.module;

import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto Base: voce marca 4 pontos (cantos), o modulo quebra o retangulo que os contem, camada por camada.
 * Ao terminar uma camada comeca a proxima, para baixo ou para cima (quebrando o "telhado").
 * Nao anda sozinho: quebra o que estiver ao alcance e avisa onde ir quando faltar bloco fora do alcance.
 */
public class AutoBaseModule extends Module {
	private static final int MAX_SIDE = 96;       // lado maximo da area, protege contra pontos errados
	private static final int SCAN_EVERY = 10;     // ticks entre varreduras completas da camada
	private static final int STALL_TICKS = 200;   // desiste de um bloco que nao quebra

	private final IntSetting mark = add(new IntSetting("Mark point (0/1)", 0, 1, 0, ""));
	private final IntSetting clear = add(new IntSetting("Clear points (0/1)", 0, 1, 0, ""));
	private final IntSetting height = add(new IntSetting("Height", 1, 64, 1, " layers"));
	private final IntSetting dir = add(new IntSetting("Direction (0 down/1 up)", 0, 1, 0, ""));
	private final IntSetting perTick = add(new IntSetting("Blocks per tick", 1, 4, 1, ""));

	private final List<BlockPos> points = new ArrayList<>();
	private int layer = 0;
	private int scanIn = 0;
	private int remaining = 0;
	private BlockPos farBlock = null;
	private BlockPos current = null;
	private int stall = 0;
	private long lastMsg = 0L;
	private boolean done = false;
	private final java.util.Set<Long> skipped = new java.util.HashSet<>();

	public AutoBaseModule() {
		super("Auto Base", Category.UTILITY);
	}

	@Override
	protected void onEnable() {
		layer = 0; scanIn = 0; remaining = 0; farBlock = null; current = null; stall = 0; done = false;
		skipped.clear();
	}

	@Override
	protected void onDisable() {
		var mc = Minecraft.getInstance();
		if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();
		current = null;
	}

	private void say(LocalPlayer p, String s) {
		long now = System.currentTimeMillis();
		if (now - lastMsg < 1500L) return;
		lastMsg = now;
		p.displayClientMessage(Component.literal("[Auto Base] " + s), true);
	}

	/** Retangulo (minX, maxX, minZ, maxZ) que contem os 4 pontos. */
	private int[] rect() {
		int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
		for (BlockPos b : points) {
			x0 = Math.min(x0, b.getX()); x1 = Math.max(x1, b.getX());
			z0 = Math.min(z0, b.getZ()); z1 = Math.max(z1, b.getZ());
		}
		return new int[] {x0, x1, z0, z1};
	}

	private int layerY() {
		int y0 = points.get(0).getY();
		return dir.get() == 0 ? y0 - layer : y0 + layer;
	}

	private static boolean breakable(net.minecraft.world.level.Level level, BlockPos pos) {
		BlockState st = level.getBlockState(pos);
		if (st.isAir() || !st.getFluidState().isEmpty()) return false;
		return st.getDestroySpeed(level, pos) >= 0f; // bedrock e afins: ignorados
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null || mc.gameMode == null) return;

		if (mark.get() == 1) {
			mark.set(0);
			BlockPos b = null;
			if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) b = bhr.getBlockPos();
			if (b == null) b = p.blockPosition().below();
			if (points.size() >= 4) points.clear();
			points.add(b.immutable());
			layer = 0; done = false; skipped.clear();
			p.displayClientMessage(Component.literal("[Auto Base] ponto " + points.size() + "/4: "
					+ b.getX() + " " + b.getY() + " " + b.getZ()), false);
		}
		if (clear.get() == 1) {
			clear.set(0);
			points.clear();
			layer = 0; done = false; skipped.clear();
			p.displayClientMessage(Component.literal("[Auto Base] pontos limpos"), false);
		}

		if (mc.screen != null || !p.isAlive() || p.isSpectator()) return;
		if (points.size() < 4) { say(p, "marque 4 pontos (" + points.size() + "/4)"); return; }
		if (done) return;

		int[] r = rect();
		if (r[1] - r[0] >= MAX_SIDE || r[3] - r[2] >= MAX_SIDE) {
			say(p, "area grande demais (max " + MAX_SIDE + " blocos de lado)");
			return;
		}

		// varredura completa da camada (so de tempos em tempos): quantos faltam e qual o mais perto
		if (--scanIn <= 0) {
			scanIn = SCAN_EVERY;
			scanLayer(mc, p, r);
			if (remaining == 0) {
				layer++;
				skipped.clear();
				current = null;
				mc.gameMode.stopDestroyBlock();
				if (layer >= height.get()) {
					done = true;
					p.displayClientMessage(Component.literal("[Auto Base] pronto: " + height.get() + " camada(s)"), false);
					return;
				}
				scanIn = 0;
				return;
			}
		}

		double reach = p.blockInteractionRange() - 0.6;
		int broken = 0;
		for (int n = 0; n < perTick.get(); n++) {
			if (current == null || !breakable(mc.level, current) || stall > STALL_TICKS || !inReach(p, current, reach)) {
				if (current != null && stall > STALL_TICKS) skipped.add(current.asLong());
				current = nearestReachable(mc, p, r, reach);
				stall = 0;
				if (current == null) break;
				mc.gameMode.startDestroyBlock(current, Direction.UP);
			}
			mc.gameMode.continueDestroyBlock(current, Direction.UP);
			p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
			stall++;
			broken++;
			if (breakable(mc.level, current)) break; // survival: este bloco ainda leva ticks
		}
		if (broken == 0 && farBlock != null) {
			say(p, "chegue perto: " + farBlock.getX() + " " + farBlock.getY() + " " + farBlock.getZ()
					+ " (" + remaining + " faltam, camada " + (layer + 1) + "/" + height.get() + ")");
		}
	}

	private static boolean inReach(LocalPlayer p, BlockPos b, double reach) {
		Vec3 eye = p.getEyePosition();
		return eye.distanceToSqr(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5) <= reach * reach;
	}

	private void scanLayer(Minecraft mc, LocalPlayer p, int[] r) {
		int y = layerY();
		remaining = 0;
		farBlock = null;
		double best = Double.MAX_VALUE;
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		for (int x = r[0]; x <= r[1]; x++) {
			for (int z = r[2]; z <= r[3]; z++) {
				m.set(x, y, z);
				if (skipped.contains(m.asLong()) || !breakable(mc.level, m)) continue;
				remaining++;
				double d = p.distanceToSqr(x + 0.5, y + 0.5, z + 0.5);
				if (d < best) { best = d; farBlock = m.immutable(); }
			}
		}
	}

	private BlockPos nearestReachable(Minecraft mc, LocalPlayer p, int[] r, double reach) {
		int y = layerY();
		int px = p.blockPosition().getX(), pz = p.blockPosition().getZ();
		int rad = (int) Math.ceil(reach);
		BlockPos best = null;
		double bd = Double.MAX_VALUE;
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		Vec3 eye = p.getEyePosition();
		for (int x = Math.max(r[0], px - rad); x <= Math.min(r[1], px + rad); x++) {
			for (int z = Math.max(r[2], pz - rad); z <= Math.min(r[3], pz + rad); z++) {
				m.set(x, y, z);
				if (skipped.contains(m.asLong()) || !breakable(mc.level, m)) continue;
				double d = eye.distanceToSqr(x + 0.5, y + 0.5, z + 0.5);
				if (d <= reach * reach && d < bd) { bd = d; best = m.immutable(); }
			}
		}
		return best;
	}
}
