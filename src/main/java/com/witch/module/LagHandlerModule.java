package com.witch.module;

import com.witch.setting.IntSetting;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

/**
 * Lag Handler: segura os pacotes de MOVIMENTO que o client envia (o servidor deixa de ver voce andar) e solta tudo de uma vez.
 * Modo 1: segura enquanto ligado. Modo 2: pulsos (segura X ms, solta, repete).
 * So pacotes de movimento do jogador sao retidos: keep-alive e o resto passam, entao a conexao nao cai por timeout.
 * Anticheats costumam detectar o "burst" de posicoes; use por sua conta e risco.
 */
public class LagHandlerModule extends Module {
	private static LagHandlerModule instance;

	private final IntSetting mode = add(new IntSetting("Modo (1 segurar, 2 pulsos)", 1, 2, 1, ""));
	private final IntSetting pulse = add(new IntSetting("Pulso (ms)", 100, 3000, 500, "ms"));
	private final IntSetting max = add(new IntSetting("Maximo segurado (s)", 1, 20, 10, "s"));

	private final ArrayDeque<Packet<?>> held = new ArrayDeque<>();
	private boolean flushing;
	private long since;

	public LagHandlerModule() {
		super("Lag Handler", Category.MOVEMENT);
		instance = this;
	}

	/** Chamado pelo mixin em ClientCommonPacketListenerImpl.send. true = pacote retido (nao enviar agora). */
	public static boolean intercept(Packet<?> p) {
		LagHandlerModule m = instance;
		if (m == null || !m.isEnabled() || m.flushing) return false;
		if (!(p instanceof ServerboundMovePlayerPacket)) return false;
		if (Minecraft.getInstance().player == null) return false;
		if (m.held.isEmpty()) m.since = System.currentTimeMillis();
		m.held.add(p);
		return true;
	}

	@Override
	public void onTick() {
		var p = Minecraft.getInstance().player;
		if (p == null) {
			held.clear();
			return;
		}
		if (held.isEmpty()) return;
		long age = System.currentTimeMillis() - since;
		long limit = mode.get() == 2 ? Math.min(pulse.get(), max.get() * 1000L) : max.get() * 1000L;
		if (age >= limit) flush();
	}

	@Override
	protected void onDisable() {
		flush();
	}

	private void flush() {
		var p = Minecraft.getInstance().player;
		if (p == null || p.connection == null) {
			held.clear();
			return;
		}
		flushing = true;
		try {
			Packet<?> pk;
			while ((pk = held.poll()) != null) p.connection.send(pk);
		} finally {
			flushing = false;
		}
		since = System.currentTimeMillis();
	}
}
