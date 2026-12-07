package com.witch.module;

import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Modulos de combate extras: Kill Aura, Aim Assist, Auto Weapon. */
public final class CombatExtras {
	private CombatExtras() {}

	static LivingEntity nearest(Minecraft mc, double range, boolean players, boolean mobs) {
		LivingEntity best = null;
		double bd = range * range;
		var p = mc.player;
		for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range))) {
			if (e == p || !e.isAlive() || e.isSpectator()) continue;
			boolean isPlayer = e instanceof Player;
			if (isPlayer ? !players : !mobs) continue;
			double d = e.distanceToSqr(p);
			if (d < bd) { bd = d; best = e; }
		}
		return best;
	}

	public static final class KillAura extends Module {
		private final IntSetting range = add(new IntSetting("Range", 2, 6, 4, " blocks"));
		private final IntSetting players = add(new IntSetting("Players (0/1)", 0, 1, 1, ""));
		private final IntSetting mobs = add(new IntSetting("Mobs (0/1)", 0, 1, 0, ""));
		public KillAura() { super("Kill Aura", Category.COMBAT); }
		@Override public void onTick() {
			Minecraft mc = Minecraft.getInstance();
			var p = mc.player;
			if (p == null || mc.level == null || mc.gameMode == null || mc.screen != null || !p.isAlive() || p.isSpectator() || p.isUsingItem()) return;
			if (p.getAttackStrengthScale(0f) < 0.95f) return;
			LivingEntity t = nearest(mc, range.get(), players.get() == 1, mobs.get() == 1);
			if (t == null) return;
			mc.gameMode.attack(p, t);
			p.swing(InteractionHand.MAIN_HAND);
		}
	}

	/**
	 * Aim Assist: puxa a mira para o jogador mais proximo DA MIRA (nao do corpo), so se ele estiver dentro do FOV e visivel.
	 * Roda por frame (nao por tick), com velocidade maxima em graus/segundo e passo que diminui perto do alvo; para de
	 * ajudar quando voce ja esta mirando nele, ou por um instante quando voce vira o mouse para longe do alvo.
	 */
	public static final class AimAssist extends Module {
		private final IntSetting range = add(new IntSetting("Range", 2, 8, 5, " blocks"));
		private final IntSetting smooth = add(new IntSetting("Smoothness", 1, 10, 6, ""));
		private final IntSetting fov = add(new IntSetting("FOV", 10, 180, 90, "deg"));
		private final IntSetting speed = add(new IntSetting("Max Speed", 1, 10, 4, ""));
		private final IntSetting vertical = add(new IntSetting("Vertical (0/1)", 0, 1, 1, ""));
		private final IntSetting visibleOnly = add(new IntSetting("Visible Only (0/1)", 0, 1, 1, ""));
		private final IntSetting onlyAttacking = add(new IntSetting("Only While Attacking (0/1)", 0, 1, 1, ""));
		private final IntSetting aimPoint = add(new IntSetting("Aim Point (0 head, 1 chest)", 0, 1, 1, ""));

		private float lastYaw, lastPitch;
		private boolean haveLast;
		private float pause; // segundos restantes sem ajudar (voce esta virando para longe)
		private int targetId = -1; // alvo travado: so troca se sair do FOV, morrer ou ficar fora de alcance/visao

		public AimAssist() { super("Aim Assist", Category.COMBAT); }

		@Override protected void onDisable() { haveLast = false; pause = 0f; targetId = -1; }

		private Vec3 point(LivingEntity e) {
			double h = e.getBbHeight();
			return new Vec3(e.getX(), e.getY() + h * (aimPoint.get() == 0 ? 0.9 : 0.65), e.getZ());
		}

		private boolean visible(Minecraft mc, LocalPlayer p, LivingEntity e, Vec3 to) {
			if (visibleOnly.get() == 0) return true;
			Vec3 from = p.getEyePosition();
			var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, to,
					net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
			return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
					|| hit.getLocation().distanceToSqr(from) >= to.distanceToSqr(from) - 0.5;
		}

		/** {dyaw, dpitch} em graus do olhar atual ate o ponto. */
		private float[] delta(LocalPlayer p, Vec3 to) {
			Vec3 d = to.subtract(p.getEyePosition());
			float ty = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
			float tp = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
			return new float[]{Mth.wrapDegrees(ty - p.getYRot()), tp - p.getXRot()};
		}

		@Override public void onFrame(float dt) {
			Minecraft mc = Minecraft.getInstance();
			LocalPlayer p = mc.player;
			if (p == null || mc.level == null || mc.screen != null || !p.isAlive() || p.isSpectator()) { haveLast = false; return; }

			// quanto voce mexeu a mira desde que eu mexi pela ultima vez (= entrada do mouse)
			float userYaw = 0f, userPitch = 0f;
			if (haveLast) {
				userYaw = Mth.wrapDegrees(p.getYRot() - lastYaw);
				userPitch = p.getXRot() - lastPitch;
			}
			if (pause > 0f) pause -= dt;

			if (onlyAttacking.get() == 1 && !mc.options.keyAttack.isDown()) { remember(p); return; }

			LivingEntity t = pick(mc, p);
			if (t == null) { targetId = -1; remember(p); return; }
			targetId = t.getId();

			// ja esta mirando no alvo: nao mexe (evita tremer em cima do hitbox)
			if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() == t) { remember(p); return; }

			float[] d = delta(p, point(t));
			// voce esta virando o mouse para o lado oposto ao alvo: respeita por 0,15 s
			if (Math.abs(userYaw) > 0.6f && Math.signum(userYaw) != Math.signum(d[0])) pause = 0.15f;
			if (pause > 0f) { remember(p); return; }

			float dist = (float) Math.sqrt(d[0] * d[0] + d[1] * d[1]);
			// taxa de aproximacao: smoothness maior = mais lento. Perto do alvo o passo encolhe (sem passar do ponto)
			float rate = 14f / (1f + smooth.get() * 0.9f);
			float k = 1f - (float) Math.exp(-rate * dt);
			float near = Mth.clamp(dist / 6f, 0.25f, 1f);
			float maxStep = (60f + speed.get() * 45f) * dt;
			float stepYaw = clampAbs(d[0] * k * near, maxStep);
			float stepPitch = vertical.get() == 1 ? clampAbs(d[1] * k * near, maxStep * 0.7f) : 0f;
			// micro-variacao lenta para nao ficar perfeito (amplitude < 0,1 grau)
			float tNow = (System.nanoTime() / 1_000_000L) / 1000f;
			stepYaw += (float) Math.sin(tNow * 3.1) * 0.05f * Math.min(1f, dist / 3f);
			stepPitch += (float) Math.sin(tNow * 2.3 + 1.7) * 0.04f * Math.min(1f, dist / 3f);

			p.setYRot(p.getYRot() + stepYaw);
			p.setXRot(Mth.clamp(p.getXRot() + stepPitch, -90f, 90f));
			p.yRotO = p.getYRot();
			p.xRotO = p.getXRot();
			remember(p);
		}

		private void remember(LocalPlayer p) {
			lastYaw = p.getYRot();
			lastPitch = p.getXRot();
			haveLast = true;
		}

		private static float clampAbs(float v, float max) {
			return Mth.clamp(v, -max, max);
		}

		/** Escolhe o alvo: mantem o atual enquanto valido; senao o jogador com menor distancia angular dentro do FOV. */
		private LivingEntity pick(Minecraft mc, LocalPlayer p) {
			double r = range.get();
			float half = fov.get() / 2f;
			LivingEntity best = null;
			float bestScore = Float.MAX_VALUE;
			for (Player e : mc.level.getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(r))) {
				if (e == p || !e.isAlive() || e.isSpectator()) continue;
				if (e.distanceTo(p) > r) continue;
				Vec3 pt = point(e);
				float[] d = delta(p, pt);
				if (Math.abs(d[0]) > half || (vertical.get() == 1 && Math.abs(d[1]) > half)) continue;
				if (!visible(mc, p, e, pt)) continue;
				float score = d[0] * d[0] + d[1] * d[1];
				if (e.getId() == targetId) score *= 0.35f; // prefere continuar no mesmo alvo (nao fica trocando)
				if (score < bestScore) { bestScore = score; best = e; }
			}
			return best;
		}
	}

	public static final class AutoWeapon extends Module {
		public AutoWeapon() { super("Auto Weapon", Category.COMBAT); }
		private static boolean weapon(ItemStack s) {
			String n = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
			return n.endsWith("_sword") || n.endsWith("_axe") || n.equals("mace");
		}
		private static int score(ItemStack s) {
			String n = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
			int base = n.startsWith("netherite") ? 6 : n.startsWith("diamond") ? 5 : n.startsWith("iron") ? 4 : n.startsWith("stone") ? 3 : n.startsWith("golden") ? 2 : 1;
			if (n.equals("mace")) base = 5;
			return base * 2 + (n.endsWith("_sword") ? 1 : 0);
		}
		@Override public void onTick() {
			Minecraft mc = Minecraft.getInstance();
			var p = mc.player;
			if (p == null || mc.screen != null) return;
			if (!mc.options.keyAttack.isDown() || !(mc.hitResult instanceof EntityHitResult)) return;
			if (weapon(p.getMainHandItem())) return;
			int bestSlot = -1, bs = 0;
			for (int i = 0; i < 9; i++) {
				ItemStack s = p.getInventory().getItem(i);
				if (s.isEmpty() || !weapon(s)) continue;
				int sc = score(s);
				if (sc > bs) { bs = sc; bestSlot = i; }
			}
			if (bestSlot >= 0) p.getInventory().setSelectedSlot(bestSlot);
		}
	}
}
