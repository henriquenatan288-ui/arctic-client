package com.witch.module;

import com.witch.gui.FontUtil;
import com.witch.gui.RenderUtil;
import com.witch.gui.Theme;
import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Lista cargos da tab. Os cargos que voce marca com "Alert this rank" disparam alerta
 * quando um player daquele cargo entra a < 20 blocos: overlay estilo guardian (fadiga),
 * mas com a cabeca da skin do player + nick pequeno de quem esta te observando.
 */
public class AntiVanishModule extends Module {
	private static final double ALERT_RANGE = 20.0;
	private static final long ALERT_HOLD_MS = 3200L;
	/** Depois de alertar, so alerta de novo se o player ficar fora do alcance por este tempo. */
	private static final long REARM_MS = 8000L;
	private final Map<String, Long> lastInRange = new java.util.HashMap<>();

	private static AntiVanishModule instance;
	private static volatile Map<String, List<String>> ranks = new LinkedHashMap<>();
	/** nome do player -> cargo (atualizado junto com ranks). */
	private static volatile Map<String, String> playerRank = new LinkedHashMap<>();

	/** Botao (toggle 0/1): ao ligar abre a lista de jogadores e volta a 0. */
	private final IntSetting pick = add(new IntSetting("Select players (0/1)", 0, 1, 0, ""));

	/** Nomes (minusculos) dos jogadores marcados como perigosos. */
	private static final Set<String> DANGEROUS = java.util.Collections.synchronizedSet(new HashSet<>());
	private int cooldown = 0;

	/** Alerta ativo: quem esta perto. */
	private volatile String alertName = null;
	private volatile AbstractClientPlayer alertPlayer = null;
	private volatile long alertUntil = 0L;
	private long alertStarted = 0L;

	public AntiVanishModule() {
		super("Vanish Revealer", Category.UTILITY);
		instance = this;
	}

	@Override
	protected void onDisable() {
		ranks = new LinkedHashMap<>();
		playerRank = new LinkedHashMap<>();
		alertName = null;
		alertPlayer = null;
		alertUntil = 0L;
		lastInRange.clear();
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();

		if (pick.get() == 1) {
			pick.set(0);
			if (mc.player != null) mc.setScreen(new com.witch.gui.AntiVanishScreen(mc.screen));
		}

		if (--cooldown <= 0) {
			cooldown = 10;
			refreshRanks(mc);
		}

		// players com cargo selecionado dentro de 20 blocos
		var level = mc.level;
		var me = mc.player;
		if (level == null || me == null || DANGEROUS.isEmpty()) {
			if (System.currentTimeMillis() > alertUntil) {
				alertName = null;
				alertPlayer = null;
			}
			return;
		}

		long now = System.currentTimeMillis();
		AbstractClientPlayer fresh = null;
		String freshName = null;
		double best = ALERT_RANGE * ALERT_RANGE;
		for (Player p : level.players()) {
			if (p == me || p.isSpectator() || !(p instanceof AbstractClientPlayer acp)) continue;
			String name = p.getGameProfile().name();
			String key = name.toLowerCase(java.util.Locale.ROOT);
			if (!DANGEROUS.contains(key)) continue;
			double dx = p.getX() - me.getX();
			double dy = p.getY() - me.getY();
			double dz = p.getZ() - me.getZ();
			double d2 = dx * dx + dy * dy + dz * dz;
			if (d2 > ALERT_RANGE * ALERT_RANGE) continue;
			// "novo" = nao estava no alcance recentemente; so esses disparam alerta
			Long seen = lastInRange.put(key, now);
			boolean isNew = seen == null || now - seen > REARM_MS;
			if (isNew && d2 <= best) {
				best = d2;
				fresh = acp;
				freshName = name;
			}
		}
		if (fresh != null) {
			alertName = freshName;
			alertPlayer = fresh;
			alertStarted = now;
			alertUntil = now + ALERT_HOLD_MS;
		} else if (now > alertUntil) {
			alertName = null;
			alertPlayer = null;
		}
		if (lastInRange.size() > 64) lastInRange.values().removeIf(t -> now - t > REARM_MS);
	}

	private void refreshRanks(Minecraft mc) {
		var conn = mc.getConnection();
		if (conn == null) return;
		Map<String, List<String>> tmp = new TreeMap<>();
		Map<String, String> pr = new LinkedHashMap<>();
		for (var info : conn.getOnlinePlayers()) {
			String name = info.getProfile().name();
			String r = rankOf(info);
			tmp.computeIfAbsent(r, k -> new ArrayList<>()).add(name);
			pr.put(name, r);
		}
		List<Map.Entry<String, List<String>>> sorted = new ArrayList<>(tmp.entrySet());
		sorted.sort((a, b) -> b.getValue().size() - a.getValue().size());
		Map<String, List<String>> out = new LinkedHashMap<>();
		for (var e : sorted) {
			e.getValue().sort(String.CASE_INSENSITIVE_ORDER);
			out.put(e.getKey(), e.getValue());
		}
		ranks = out;
		playerRank = pr;
	}

	/** Nome de um player marcado que esteja carregado no mundo (qualquer distancia), ou null. Vale mesmo com este modulo desligado. */
	public static String markedPlayerInWorld() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || DANGEROUS.isEmpty()) return null;
		for (Player p : mc.level.players()) {
			if (p == mc.player) continue;
			String n = p.getGameProfile().name();
			if (DANGEROUS.contains(n.toLowerCase(java.util.Locale.ROOT))) return n;
		}
		return null;
	}

	public static boolean isDangerous(String name) {
		return DANGEROUS.contains(name.toLowerCase(java.util.Locale.ROOT));
	}

	public static void toggleDangerous(String name) {
		String k = name.toLowerCase(java.util.Locale.ROOT);
		if (!DANGEROUS.remove(k)) DANGEROUS.add(k);
		com.witch.config.Config.save();
	}

	public static List<String> dangerousNames() {
		synchronized (DANGEROUS) { return new ArrayList<>(DANGEROUS); }
	}

	public static void setDangerous(java.util.Collection<String> names) {
		DANGEROUS.clear();
		for (String n : names) DANGEROUS.add(n.toLowerCase(java.util.Locale.ROOT));
	}

	/** Cargo (prefixo da tab) de um jogador online; "Sem cargo" se nao tiver. Funciona mesmo com o modulo parado. */
	public static String rankOf(net.minecraft.client.multiplayer.PlayerInfo info) {
		String name = info.getProfile().name();
		String full = name;
		try {
			// o mesmo texto que o tab mostra: display name OU nome com prefixo do time (cargo do scoreboard)
			full = strip(Minecraft.getInstance().gui.getTabList().getNameForDisplay(info).getString()).trim();
		} catch (Throwable ignored) { }
		int idx = full.indexOf(name);
		String r;
		if (idx > 0) {
			r = full.substring(0, idx).trim();
		} else {
			// nick diferente do nome real: cargo = tudo antes da ultima palavra
			int sp = full.lastIndexOf(' ');
			r = sp > 0 ? full.substring(0, sp).trim() : "";
		}
		return r.isEmpty() ? "Sem cargo" : r;
	}

	private static String strip(String s) {
		return s.replaceAll("§.", "");
	}

	/** Painel de cargos + overlay estilo guardian. */
	public static void drawHud(GuiGraphics g) {
		if (instance == null || !instance.isEnabled()) return;
		drawRankPanel(g);
		drawGuardianAlert(g);
	}

	private static void drawRankPanel(GuiGraphics g) {
		if (ranks.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		int focus = 0;
		List<String> keys = new ArrayList<>(ranks.keySet());
		int lh = com.witch.gui.Hud.th() + 2;
		int lines = 1 + keys.size();
		if (focus >= 1 && focus <= keys.size()) {
			lines += 1 + ranks.get(keys.get(focus - 1)).size();
		}
		int w = 0;
		String title = "Cargos online";
		w = Math.max(w, com.witch.gui.Hud.tw(title));
		for (String k : keys) w = Math.max(w, com.witch.gui.Hud.tw("! 9. " + k + " (99)"));
		if (focus >= 1 && focus <= keys.size()) {
			for (String n : ranks.get(keys.get(focus - 1))) w = Math.max(w, com.witch.gui.Hud.tw(n) + 6);
		}
		w += 14;
		int h = lines * lh + 6;
		int x = mc.getWindow().getGuiScaledWidth() - w - 5;
		int y = com.witch.gui.Hud.takeRight(h);
		com.witch.gui.Hud.pill(g, x, y, w, h, 1f);
		int ty = y + 4;
		com.witch.gui.Hud.text(g, title, x + 7, ty, com.witch.gui.Hud.DIM);
		ty += lh;
		for (int i = 0; i < keys.size(); i++) {
			String key = keys.get(i);
			boolean focused = (i + 1) == focus;
			boolean alert = false;
			for (String n : ranks.get(key)) if (DANGEROUS.contains(n.toLowerCase(java.util.Locale.ROOT))) alert = true;
			String line = (alert ? "! " : "") + (i + 1) + ". " + key + " (" + ranks.get(key).size() + ")";
			int col = alert ? 0xFFE5646C : (focused ? 0xFFFFFFFF : com.witch.gui.Hud.WHITE);
			com.witch.gui.Hud.text(g, line, x + 7, ty, col);
			ty += lh;
		}
		if (focus >= 1 && focus <= keys.size()) {
			com.witch.gui.Hud.text(g, "- " + keys.get(focus - 1), x + 7, ty, com.witch.gui.Hud.DIM);
			ty += lh;
			for (String n : ranks.get(keys.get(focus - 1))) {
				com.witch.gui.Hud.text(g, n, x + 13, ty, com.witch.gui.Hud.WHITE);
				ty += lh;
			}
		}
	}

	/**
	 * Overlay estilo elder guardian / mining fatigue:
	 * cabeca grande no centro com fade + nick pequeno de quem observa.
	 */
	private static void drawGuardianAlert(GuiGraphics g) {
		String name = instance.alertName;
		AbstractClientPlayer player = instance.alertPlayer;
		long until = instance.alertUntil;
		long now = System.currentTimeMillis();
		if (name == null || now > until) return;

		Minecraft mc = Minecraft.getInstance();
		int sw = mc.getWindow().getGuiScaledWidth();
		int sh = mc.getWindow().getGuiScaledHeight();

		// alpha: sobe rapido, segura, desce no final (parecido com o efeito do guardian)
		long age = now - instance.alertStarted;
		long left = until - now;
		float a;
		if (age < 400) a = age / 400f;
		else if (left < 600) a = left / 600f;
		else a = 1f;
		a = Mth.clamp(a, 0f, 1f);
		// pulso leve
		float pulse = 0.85f + 0.15f * (float) Math.sin(now / 180.0);
		float alpha = a * pulse;

		// vinheta escura suave (estilo fadiga)
		int dark = RenderUtil.alpha(0xFF000000, 0.35f * alpha);
		g.fill(0, 0, sw, sh, dark);

		// tamanho grande da cabeca (estilo guardian)
		int size = Math.min(sw, sh) / 3;
		int hx = (sw - size) / 2;
		int hy = (sh - size) / 2 - 12;

		int faceColor = RenderUtil.alpha(0xFFFFFFFF, alpha);
		if (player != null) {
			try {
				var skin = player.getSkin();
				PlayerFaceRenderer.draw(g, skin, hx, hy, size, faceColor);
			} catch (Throwable t) {
				// fallback: tenta pela textura do body
				try {
					var tex = player.getSkin().body().texturePath();
					PlayerFaceRenderer.draw(g, tex, hx, hy, size, true, false, faceColor);
				} catch (Throwable ignored) {
					RenderUtil.roundRect(g, hx, hy, size, size, 8, RenderUtil.alpha(0xFF4A2060, alpha));
				}
			}
		} else {
			RenderUtil.roundRect(g, hx, hy, size, size, 8, RenderUtil.alpha(0xFF4A2060, alpha));
		}

		// nick pequeno embaixo da cabeca
		String label = name;
		int tw = FontUtil.width(label);
		int tx = (sw - tw) / 2;
		int ty = hy + size + 6;
		FontUtil.draw(g, label, tx + 1, ty + 1, RenderUtil.alpha(0xFF000000, alpha * 0.7f));
		FontUtil.draw(g, label, tx, ty, RenderUtil.alpha(0xFFFFE8A0, alpha));
	}
}
