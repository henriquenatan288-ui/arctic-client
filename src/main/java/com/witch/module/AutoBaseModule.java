package com.witch.module;

import com.mojang.blaze3d.platform.InputConstants;
import com.witch.setting.IntSetting;
import com.witch.setting.KeybindSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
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
	private final KeybindSetting addKey = add(new KeybindSetting("Add point key"));
	private final KeybindSetting removeKey = add(new KeybindSetting("Remove point key"));
	private final IntSetting walk = add(new IntSetting("Auto walk (0/1)", 0, 1, 1, ""));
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
	private boolean walking = false;
	private int stuck = 0;
	private net.minecraft.world.phys.Vec3 lastPos = null;
	private final java.util.Set<Long> skipped = new java.util.HashSet<>();

	public AutoBaseModule() {
		super("Area Breaker", Category.UTILITY);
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
		stopWalking(mc);
	}

	private boolean pressed(KeybindSetting k, Minecraft mc) {
		int key = k.key();
		if (key == 0) { k.wasDown = false; return false; }
		boolean down = InputConstants.isKeyDown(mc.getWindow(), key);
		boolean edge = down && !k.wasDown && mc.screen == null;
		k.wasDown = down;
		return edge;
	}

	/** Devolve as teclas de andar ao estado fisico do teclado (soltas, a menos que o usuario esteja apertando). */
	private void stopWalking(Minecraft mc) {
		if (!walking) return;
		walking = false;
		stuck = 0;
		lastPos = null;
		try {
			for (var kb : new net.minecraft.client.KeyMapping[] {mc.options.keyUp, mc.options.keyJump}) {
				kb.setDown(InputConstants.isKeyDown(mc.getWindow(), kb.getDefaultKey().getValue()));
			}
		} catch (Throwable ignored) {
			mc.options.keyUp.setDown(false);
			mc.options.keyJump.setDown(false);
		}
	}

	private void addPoint(Minecraft mc, LocalPlayer p) {
		BlockPos b = null;
		if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) b = bhr.getBlockPos();
		if (b == null) b = p.blockPosition().below();
		if (points.size() >= 4) points.clear();
		points.add(b.immutable());
		layer = 0; done = false; skipped.clear();
		p.displayClientMessage(Component.literal("[Auto Base] ponto " + points.size() + "/4: "
				+ b.getX() + " " + b.getY() + " " + b.getZ()), false);
	}

	private void removePoint(LocalPlayer p) {
		if (points.isEmpty()) return;
		BlockPos b = points.remove(points.size() - 1);
		layer = 0; done = false; skipped.clear();
		p.displayClientMessage(Component.literal("[Auto Base] ponto removido (" + b.getX() + " " + b.getY() + " " + b.getZ()
				+ "), restam " + points.size() + "/4"), false);
	}

	/** Anda ate ficar ao alcance de 'to'. Para antes de queda (>=3 blocos), lava, fogo ou magma. */
	private void walkToward(Minecraft mc, LocalPlayer p, BlockPos to) {
		double dx = to.getX() + 0.5 - p.getX(), dz = to.getZ() + 0.5 - p.getZ();
		float want = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
		float diff = Mth.wrapDegrees(want - p.getYRot());
		float step = Mth.clamp(diff, -35f, 35f);
		p.setYRot(p.getYRot() + step);
		p.yRotO = p.getYRot();
		// olha 1 bloco a frente: nao anda se for cair fundo ou entrar em lava/fogo/magma
		double rad = Math.toRadians(p.getYRot());
		BlockPos ahead = BlockPos.containing(p.getX() - Math.sin(rad) * 1.0, p.getY(), p.getZ() + Math.cos(rad) * 1.0);
		boolean ground = false, hazard = false;
		for (int i = 0; i <= 3; i++) {
			BlockState st = mc.level.getBlockState(ahead.below(i));
			if (st.is(Blocks.LAVA) || st.is(Blocks.FIRE) || st.is(Blocks.MAGMA_BLOCK) || st.is(Blocks.CACTUS)) hazard = true;
			if (!st.isAir() && st.getFluidState().isEmpty()) { ground = true; break; }
		}
		if (hazard || !ground) {
			stopWalking(mc);
			say(p, "caminho inseguro (queda/lava) - va ate " + to.getX() + " " + to.getY() + " " + to.getZ());
			return;
		}
		// travado: sem sair do lugar por ~3 s
		var pos = p.position();
		if (lastPos != null && pos.distanceToSqr(lastPos) < 0.0025) stuck++; else stuck = 0;
		lastPos = pos;
		if (stuck > 60) {
			stopWalking(mc);
			say(p, "travado - va ate " + to.getX() + " " + to.getY() + " " + to.getZ());
			return;
		}
		walking = true;
		mc.options.keyUp.setDown(Math.abs(diff) < 50f);
		mc.options.keyJump.setDown(p.onGround() && p.horizontalCollision);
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

		// um jogador marcado no Anti Vanish apareceu: desliga na hora (antes de qualquer outra coisa)
		String danger = AntiVanishModule.markedPlayerInWorld();
		if (danger != null) {
			p.displayClientMessage(Component.literal("[Auto Base] " + danger + " apareceu - desativado"), false);
			setEnabled(false);
			return;
		}

		if (pressed(addKey, mc)) addPoint(mc, p);
		if (pressed(removeKey, mc)) removePoint(p);
		if (mark.get() == 1) {
			mark.set(0);
			addPoint(mc, p);
		}
		if (clear.get() == 1) {
			clear.set(0);
			points.clear();
			layer = 0; done = false; skipped.clear();
			p.displayClientMessage(Component.literal("[Auto Base] pontos limpos"), false);
		}

		if (mc.screen != null || !p.isAlive() || p.isSpectator()) { stopWalking(mc); return; }
		if (points.size() < 4) { say(p, "marque 4 pontos (" + points.size() + "/4)"); return; }
		if (done) { stopWalking(mc); return; }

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
		if (broken == 0 && farBlock != null && walk.get() == 1) {
			walkToward(mc, p, farBlock);
			return;
		}
		if (broken > 0 || farBlock == null) stopWalking(mc);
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
