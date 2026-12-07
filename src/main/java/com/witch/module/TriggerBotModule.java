package com.witch.module;

import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/** Ataca sozinho quando a mira esta em cima de um mob ou jogador. Nao mexe na camera. */
public class TriggerBotModule extends Module {
	private final IntSetting cooldown = add(new IntSetting("Charge", 50, 100, 90, "%"));
	private final IntSetting players = add(new IntSetting("Players (0/1)", 0, 1, 1, ""));
	private final IntSetting mobs = add(new IntSetting("Mobs (0/1)", 0, 1, 1, ""));

	private final IntSetting reaction = add(new IntSetting("Reaction", 0, 400, 130, " ms"));
	private final IntSetting random = add(new IntSetting("Randomness", 0, 100, 50, "%"));
	private final IntSetting reach = add(new IntSetting("Max reach", 20, 30, 28, " /10"));
	private final IntSetting miss = add(new IntSetting("Skip chance", 0, 30, 6, "%"));

	private static final java.util.Random RNG = new java.util.Random();
	private Entity last;
	private long acquiredAt;     // quando o alvo entrou na mira
	private long reactionMs;     // reacao sorteada pra este alvo
	private float chargeNeed;    // carga exigida sorteada para o proximo golpe

	public TriggerBotModule() {
		super("Trigger Bot", Category.UTILITY);
	}

	@Override
	protected void onEnable() {
		last = null;
		chargeNeed = 0;
	}

	/** Valor base +- jitter proporcional a "Randomness". */
	private float jitter(float base, float spread) {
		return base + (RNG.nextFloat() * 2f - 1f) * spread * (random.get() / 100f);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		Player p = mc.player;
		if (p == null || mc.level == null || mc.gameMode == null || mc.screen != null) return;
		if (p.isSpectator() || !p.isAlive() || p.isUsingItem()) return;
		if (!(mc.hitResult instanceof EntityHitResult ehr)) { last = null; return; }

		Entity e = ehr.getEntity();
		if (!(e instanceof LivingEntity le) || e == p || !le.isAlive() || le.isInvulnerable()) { last = null; return; }
		boolean isPlayer = e instanceof Player;
		if (isPlayer ? players.get() == 0 : mobs.get() == 0) { last = null; return; }

		long now = System.currentTimeMillis();
		// tempo de reacao humano: so comeca a contar quando o alvo ENTRA na mira (nunca no mesmo tick)
		if (e != last) {
			last = e;
			acquiredAt = now;
			reactionMs = Math.max(0, Math.round(jitter(reaction.get(), reaction.get() * 0.5f)));
			chargeNeed = 0;
		}
		if (now - acquiredAt < reactionMs) return;

		// nao bate no limite exato do alcance (padrao tipico de hack); vanilla chega a 3.0
		double dist = p.getEyePosition().distanceTo(ehr.getLocation());
		if (dist > reach.get() / 10.0) return;

		// carga exigida varia a cada golpe (nunca o mesmo limiar fixo)
		if (chargeNeed <= 0) chargeNeed = Math.min(1f, Math.max(0.5f, jitter(cooldown.get() / 100f, 0.08f)));
		if (p.getAttackStrengthScale(0f) < chargeNeed) return;

		// as vezes deixa passar um tick, como quem hesita (e re-sorteia a carga)
		if (RNG.nextInt(100) < miss.get()) { chargeNeed = 0; return; }

		mc.gameMode.attack(p, e);
		p.swing(InteractionHand.MAIN_HAND);
		chargeNeed = 0;
		// pequena pausa extra entre golpes, variavel
		acquiredAt = now;
		reactionMs = Math.round(jitter(40f, 40f));
	}
}
