package com.witch.module;

import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Caindo com um alvo ao alcance: troca pra mace e ataca (smash). Depois volta pro slot anterior.
 * Por padrao o alvo e o mais perto ao alcance (nao precisa estar exatamente na mira: na queda a mira
 * quase nunca ficava no alvo e o modulo raramente atacava). "Aim only" volta ao modo antigo.
 */
public class AutoMaceModule extends Module {
	private final IntSetting minFall = add(new IntSetting("Min fall", 2, 30, 2, " blocks"));
	private final IntSetting players = add(new IntSetting("Players (0/1)", 0, 1, 1, ""));
	private final IntSetting mobs = add(new IntSetting("Mobs (0/1)", 0, 1, 0, ""));
	private final IntSetting aura = add(new IntSetting("Aura (0/1)", 0, 1, 1, ""));
	private final IntSetting aimOnly = add(new IntSetting("Aim only (0/1)", 0, 1, 0, ""));
	private final IntSetting assist = add(new IntSetting("Assist aim: vira a camera pro alvo (0/1)", 0, 1, 0, ""));

	private static final int LOSE_TICKS = 8;   // ticks sem alvo antes de devolver o slot (histerese)

	private int back = -1;        // slot da hotbar a restaurar (mace ja estava na hotbar)
	private int swapMenu = -1;    // slot do menu (9..35) de onde a mace veio, se veio do inventario
	private int swapHotbar = -1;  // slot da hotbar usado no swap
	private int noTarget = 0;
	private boolean smashed = false; // ja atacou nesta queda
	private int swings = 0, gap = 0;
	private int busy = 0;         // ticks de folga depois de o jogador usar item (vento, perola...)

	public AutoMaceModule() {
		super("Auto Mace", Category.UTILITY);
	}

	@Override
	protected void onEnable() {
		back = -1; swapMenu = -1; swapHotbar = -1; noTarget = 0; smashed = false; swings = 0; gap = 0; busy = 0;
	}

	@Override
	protected void onDisable() {
		var p = Minecraft.getInstance().player;
		if (p != null) restore(Minecraft.getInstance(), p);
	}

	/** O raio da mira DESTE tick (nao o do quadro anterior) atravessa o alvo? Margem pequena pra nao errar por pixel. */
	private static boolean looksAt(net.minecraft.client.player.LocalPlayer p, LivingEntity le) {
		var eye = p.getEyePosition();
		double reach = p.entityInteractionRange() + 0.5;
		var end = eye.add(p.getLookAngle().scale(reach));
		var box = le.getBoundingBox().inflate(0.25);
		return box.contains(eye) || box.clip(eye, end).isPresent();
	}

	private LivingEntity pick(Minecraft mc, net.minecraft.client.player.LocalPlayer p) {
		boolean needAim = aimOnly.get() == 1 || assist.get() == 0;
		LivingEntity best = null;
		double bd = 1e9;
		for (LivingEntity le : mc.level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(p.entityInteractionRange() + 1.5))) {
			if (!valid(p, le)) continue;
			if (needAim && !looksAt(p, le)) continue;
			double d = le.getBoundingBox().distanceToSqr(p.getEyePosition());
			if (d < bd) { bd = d; best = le; }
		}
		return best;
	}

	/** O jogador esta com item de utilidade na mao (vento, perola, foguete): o modulo nao mexe. */
	private static boolean utilityInHand(net.minecraft.client.player.LocalPlayer p) {
		var it = p.getMainHandItem();
		return it.is(Items.WIND_CHARGE) || it.is(Items.ENDER_PEARL) || it.is(Items.FIREWORK_ROCKET);
	}

	private boolean valid(net.minecraft.client.player.LocalPlayer p, LivingEntity le) {
		if (le == p || !le.isAlive() || le instanceof ArmorStand) return false;
		if (le instanceof Player pl) {
			if (players.get() == 0 || pl.isSpectator() || pl.isCreative()) return false;
		} else if (mobs.get() == 0) {
			return false;
		}
		return p.isWithinEntityInteractionRange(le, 0.0);
	}

	private static net.minecraft.world.phys.Vec3 aimPoint(net.minecraft.client.player.LocalPlayer p, LivingEntity le) {
		var b = le.getBoundingBox();
		var eye = p.getEyePosition();
		double y = Mth.clamp(eye.y, b.minY + 0.2, b.maxY - 0.2); // altura do olho, dentro da hitbox
		return new net.minecraft.world.phys.Vec3(le.getX(), y, le.getZ());
	}

	private static float[] anglesTo(net.minecraft.client.player.LocalPlayer p, net.minecraft.world.phys.Vec3 t) {
		var eye = p.getEyePosition();
		double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
		float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		return new float[] {yaw, Mth.clamp(pitch, -90f, 90f)};
	}

	private static boolean aimedAt(net.minecraft.client.player.LocalPlayer p, LivingEntity le) {
		float[] a = anglesTo(p, aimPoint(p, le));
		return Math.abs(Mth.wrapDegrees(a[0] - p.getYRot())) < 6f && Math.abs(a[1] - p.getXRot()) < 8f;
	}

	private static void faceTarget(net.minecraft.client.player.LocalPlayer p, LivingEntity le) {
		float[] a = anglesTo(p, aimPoint(p, le));
		p.setYRot(a[0]); p.setXRot(a[1]);
		p.yRotO = a[0]; p.xRotO = a[1];
	}

	/** Procura a mace: hotbar (0..8) ou inventario principal (menu 9..35). Retorna indice de menu ou -1. */
	private static int findMace(net.minecraft.client.player.LocalPlayer p) {
		for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(Items.MACE)) return 36 + i;
		for (int i = 9; i < 36; i++) if (p.getInventory().getItem(i).is(Items.MACE)) return i;
		return -1;
	}

	/** Garante a mace na mao. Retorna true se ja esta (ou ficou) na mao principal. */
	private boolean equip(Minecraft mc, net.minecraft.client.player.LocalPlayer p) {
		if (p.getMainHandItem().is(Items.MACE)) return true;
		int m = findMace(p);
		if (m < 0) return false;
		int sel = p.getInventory().getSelectedSlot();
		if (m >= 36) {
			if (back < 0 && swapMenu < 0) back = sel;
			p.getInventory().setSelectedSlot(m - 36);
		} else {
			if (swapMenu < 0) { swapMenu = m; swapHotbar = sel; }
			mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, m, sel, ClickType.SWAP, p);
		}
		return p.getMainHandItem().is(Items.MACE);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null || mc.level == null || mc.gameMode == null || mc.screen != null) return;
		// o jogador esta usando item (clique direito, carga de vento, perola...): devolve o slot e nao interfere
		if (mc.options.keyUse.isDown() || p.isUsingItem()) busy = 8;
		if (busy > 0) {
			busy--;
			restore(mc, p);
			return;
		}
		boolean grounded = !p.isAlive() || p.isSpectator() || p.onGround() || p.isFallFlying() || p.getAbilities().flying;
		if (grounded) {
			smashed = false; swings = 0; gap = 0;
			// modo aura: no chao tambem bate em quem estiver ao alcance (golpe normal, com cooldown carregado)
			if (aura.get() == 1 && p.isAlive() && !p.isSpectator() && findMace(p) >= 0) {
				LivingEntity t = pick(mc, p);
				if (t != null) {
					noTarget = 0;
					if (utilityInHand(p) && !p.getMainHandItem().is(Items.MACE)) return;
					if (!equip(mc, p)) return;
					if (assist.get() == 1 && !looksAt(p, t)) { faceTarget(p, t); return; }
					if (p.getAttackStrengthScale(0f) >= 0.95f) {
						mc.gameMode.attack(p, t);
						p.swing(InteractionHand.MAIN_HAND);
					}
					return;
				}
				if (++noTarget <= LOSE_TICKS) return;
			}
			restore(mc, p);
			return;
		}
		if (smashed || p.fallDistance < minFall.get()) {
			if (smashed) noTarget++;
			if (noTarget > LOSE_TICKS) restore(mc, p);
			return;
		}
		// passou da altura minima: so pega a mace quando ha alvo na mira (ou ao alcance, com assist aim)
		LivingEntity le = pick(mc, p);
		if (le == null) {
			if (++noTarget > LOSE_TICKS) restore(mc, p);
			return;
		}
		if (utilityInHand(p) && !p.getMainHandItem().is(Items.MACE)) return;
		if (!equip(mc, p)) return;
		noTarget = 0;
		// NAO espera o cooldown: trocar de item zera o cooldown de ataque (a mace leva ~1.6 s pra carregar),
		// entao esperar carga fazia o modulo nunca bater durante a queda. O bonus do smash vem da queda.
		// Anticheats (Grim, Vulcan...) descartam o hit se a mira que o SERVIDOR conhece nao passa pelo alvo.
		// Alvo escolhido por proximidade nao esta na mira, entao: vira pra ele neste tick e ataca no proximo,
		// depois do pacote de rotacao ter sido enviado.
		if (assist.get() == 1 && !looksAt(p, le)) { faceTarget(p, le); gap = 0; return; }
		if (swings > 0 && ++gap < 3) return;
		mc.gameMode.attack(p, le);
		p.swing(InteractionHand.MAIN_HAND);
		gap = 0;
		noTarget = 0;
		if (++swings >= 2) smashed = true; // 2 tentativas por queda (a 2a cobre ataque recusado pelo servidor)
	}

	private void restore(Minecraft mc, net.minecraft.client.player.LocalPlayer p) {
		if (swapMenu >= 0 && mc.gameMode != null && mc.screen == null) {
			mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, swapMenu, swapHotbar, ClickType.SWAP, p);
		}
		if (back >= 0 && back < 9) p.getInventory().setSelectedSlot(back);
		back = -1; swapMenu = -1; swapHotbar = -1; noTarget = 0;
	}
}
