package com.witch.module;

import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Auto Mace em 3 modos (escolha um):
 * - Aura (padrao): estilo killaura. Bate em quem estiver ao alcance SEM voce olhar: a rotacao e a mace sao
 *   trocadas so para o servidor, dentro do mesmo tick, e voltam em seguida. Sua camera e seu slot nunca mexem.
 * - Aim only: so bate se a sua mira (calculada neste tick) passa pelo alvo.
 * - Assist aim: vira a camera para o alvo e bate.
 * No ar (queda >= Min fall) bate com a mace (smash); no chao so em modo Aura, respeitando o cooldown da mace.
 */
public class AutoMaceModule extends Module {
	private final IntSetting minFall = add(new IntSetting("Min fall", 2, 30, 2, " blocks"));
	private final IntSetting players = add(new IntSetting("Players (0/1)", 0, 1, 1, ""));
	private final IntSetting mobs = add(new IntSetting("Mobs (0/1)", 0, 1, 0, ""));
	private final IntSetting aura = add(new IntSetting("Aura: bate sem olhar, silencioso (0/1)", 0, 1, 1, ""));
	private final IntSetting aimOnly = add(new IntSetting("Aim only: so bate se a mira passa no alvo (0/1)", 0, 1, 0, ""));
	private final IntSetting assist = add(new IntSetting("Assist aim: vira a camera pro alvo (0/1)", 0, 1, 0, ""));

	private static final int GROUND_CD = 36;  // ticks entre golpes no chao (a mace carrega em ~1.7 s)
	private static final int AIR_GAP = 4;     // ticks entre as 2 tentativas do smash

	private int cd = 0;           // espera do golpe no chao
	private int busy = 0;         // folga depois de o jogador usar item
	private boolean smashed = false;
	private int swings = 0, gap = 0;

	public AutoMaceModule() {
		super("Auto Mace", Category.UTILITY);
	}

	@Override
	protected void onEnable() {
		cd = 0; busy = 0; smashed = false; swings = 0; gap = 0;
	}

	// ---------- alvo ----------

	private boolean valid(LocalPlayer p, LivingEntity le) {
		if (le == p || !le.isAlive() || le instanceof ArmorStand) return false;
		if (le instanceof Player pl) {
			if (players.get() == 0 || pl.isSpectator() || pl.isCreative()) return false;
		} else if (mobs.get() == 0) {
			return false;
		}
		return p.isWithinEntityInteractionRange(le, 0.0) && p.hasLineOfSight(le);
	}

	/** A mira DESTE tick (nao a do quadro anterior) atravessa o alvo? Margem pequena pra nao errar por pixel. */
	private static boolean looksAt(LocalPlayer p, LivingEntity le) {
		Vec3 eye = p.getEyePosition();
		Vec3 end = eye.add(p.getLookAngle().scale(p.entityInteractionRange() + 0.5));
		var box = le.getBoundingBox().inflate(0.25);
		return box.contains(eye) || box.clip(eye, end).isPresent();
	}

	private LivingEntity pick(Minecraft mc, LocalPlayer p) {
		LivingEntity best = null;
		double bd = 1e9;
		for (LivingEntity le : mc.level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(p.entityInteractionRange() + 1.5))) {
			if (!valid(p, le)) continue;
			if (aimOnly.get() == 1 && !looksAt(p, le)) continue;
			double d = le.getBoundingBox().distanceToSqr(p.getEyePosition());
			if (d < bd) { bd = d; best = le; }
		}
		return best;
	}

	private static Vec3 aimPoint(LocalPlayer p, LivingEntity le) {
		var b = le.getBoundingBox();
		double y = Mth.clamp(p.getEyePosition().y, b.minY + 0.2, b.maxY - 0.2);
		return new Vec3(le.getX(), y, le.getZ());
	}

	private static float[] anglesTo(LocalPlayer p, Vec3 t) {
		Vec3 eye = p.getEyePosition();
		double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
		float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		return new float[] {yaw, Mth.clamp(pitch, -90f, 90f)};
	}

	private static void faceTarget(LocalPlayer p, LivingEntity le) {
		float[] a = anglesTo(p, aimPoint(p, le));
		p.setYRot(a[0]); p.setXRot(a[1]);
		p.yRotO = a[0]; p.xRotO = a[1];
	}

	private static int findMace(LocalPlayer p) {
		for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(Items.MACE)) return 36 + i;
		for (int i = 9; i < 36; i++) if (p.getInventory().getItem(i).is(Items.MACE)) return i;
		return -1;
	}

	// ---------- golpe ----------

	/**
	 * Um golpe completo dentro de UM tick: mace na mao (so pro servidor), mira no alvo (so pro servidor), ataque,
	 * e tudo volta ao que era. O jogador nunca ve a troca de item nem a camera mexer.
	 * Retorna false se nao tem mace.
	 */
	private boolean strike(Minecraft mc, LocalPlayer p, LivingEntity t) {
		int m = findMace(p);
		if (m < 0) return false;
		int sel = p.getInventory().getSelectedSlot();
		boolean held = p.getMainHandItem().is(Items.MACE);
		int cid = p.inventoryMenu.containerId;
		if (!held) {
			if (m >= 36) p.getInventory().setSelectedSlot(m - 36);
			else mc.gameMode.handleInventoryMouseClick(cid, m, sel, ClickType.SWAP, p);
		}
		boolean silentAim = assist.get() == 0 && aimOnly.get() == 0;
		float oy = p.getYRot(), ox = p.getXRot();
		try {
			if (silentAim) {
				float[] a = anglesTo(p, aimPoint(p, t));
				p.connection.send(new ServerboundMovePlayerPacket.Rot(a[0], a[1], p.onGround(), p.horizontalCollision));
			}
			mc.gameMode.attack(p, t);
			p.swing(InteractionHand.MAIN_HAND);
		} finally {
			if (silentAim) {
				p.connection.send(new ServerboundMovePlayerPacket.Rot(oy, ox, p.onGround(), p.horizontalCollision));
			}
			if (!held) {
				if (m >= 36) p.getInventory().setSelectedSlot(sel);
				else mc.gameMode.handleInventoryMouseClick(cid, m, sel, ClickType.SWAP, p);
			}
		}
		return true;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null || mc.level == null || mc.gameMode == null || mc.screen != null || p.connection == null) return;
		if (cd > 0) cd--;
		if (!p.isAlive() || p.isSpectator()) return;
		// o jogador esta usando item (clique direito, carga de vento, perola, comer...): nao interfere
		if (mc.options.keyUse.isDown() || p.isUsingItem()) busy = 8;
		if (busy > 0) { busy--; return; }
		if (findMace(p) < 0) return;

		boolean grounded = p.onGround() || p.isFallFlying() || p.getAbilities().flying || p.isInWater();
		if (grounded) {
			smashed = false; swings = 0; gap = 0;
			if (aura.get() == 0 && aimOnly.get() == 0 && assist.get() == 0) return;
			if (aura.get() == 0 && aimOnly.get() == 0) {
				// so assist ligado: no chao tambem
			}
			if (cd > 0) return;
			LivingEntity t = pick(mc, p);
			if (t == null) return;
			if (assist.get() == 1) {
				if (!looksAt(p, t)) { faceTarget(p, t); return; }
			}
			if (strike(mc, p, t)) cd = GROUND_CD;
			return;
		}

		// no ar: smash
		if (smashed || p.fallDistance < minFall.get()) return;
		LivingEntity t = pick(mc, p);
		if (t == null) return;
		if (assist.get() == 1 && !looksAt(p, t)) { faceTarget(p, t); gap = 0; return; }
		if (swings > 0 && ++gap < AIR_GAP) return;
		if (strike(mc, p, t)) {
			gap = 0;
			if (++swings >= 2) smashed = true;
		}
	}
}
