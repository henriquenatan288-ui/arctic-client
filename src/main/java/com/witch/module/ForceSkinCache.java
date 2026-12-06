package com.witch.module;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Resolve, em segundo plano, a skin publica de um nick: nick -> UUID (API publica da Mojang) -> perfil na sessionserver
 * -> SkinManager do proprio jogo (que baixa e registra a textura). Tudo e cache, com limite de pedidos simultaneos,
 * intervalo minimo entre pedidos e espera depois de falha, para nunca martelar a API nem travar a renderizacao:
 * {@link #get} nunca bloqueia, devolve null enquanto a skin nao chegou.
 */
final class ForceSkinCache {
	private ForceSkinCache() {}

	private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
	private static final String[] LOOKUP = {
			"https://api.minecraftservices.com/minecraft/profile/lookup/name/",
			"https://api.mojang.com/users/profiles/minecraft/"
	};
	private static final int MAX_INFLIGHT = 2;
	private static final long MIN_GAP_MS = 400L;
	private static final long NOT_FOUND_MS = 10 * 60_000L;
	private static final long ERROR_MS = 60_000L;

	private static final class Entry {
		volatile PlayerSkin skin;
		volatile boolean pending;
		/** Depois desse instante (ms) pode tentar de novo; so vale se skin == null e !pending. */
		volatile long retryAt;
	}

	private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();
	private static final AtomicInteger INFLIGHT = new AtomicInteger();
	private static long lastStart;

	/** Skin ja resolvida para o nick, ou null (ainda carregando, nick sem conta original, ou em espera apos falha). */
	static PlayerSkin get(String name) {
		if (name == null || !NAME.matcher(name).matches()) return null;
		String key = name.toLowerCase(Locale.ROOT);
		Entry e = CACHE.get(key);
		if (e != null) {
			if (e.skin != null) return e.skin;
			if (e.pending || System.currentTimeMillis() < e.retryAt) return null;
		}
		start(key, e);
		return null;
	}

	/** Esquece tudo (ex.: ao desligar o modulo), inclusive as esperas apos falha. */
	static void clear() {
		CACHE.clear();
	}

	private static synchronized void start(String key, Entry old) {
		long now = System.currentTimeMillis();
		if (INFLIGHT.get() >= MAX_INFLIGHT || now - lastStart < MIN_GAP_MS) return;
		Entry e = old != null ? old : new Entry();
		if (e.pending) return;
		e.pending = true;
		CACHE.put(key, e);
		lastStart = now;
		INFLIGHT.incrementAndGet();
		Minecraft mc = Minecraft.getInstance();
		CompletableFuture
				.supplyAsync(() -> {
					try {
						return lookupId(key);
					} catch (Exception ex) {
						throw new CompletionException(ex);
					}
				}, Util.ioPool())
				.thenCompose(id -> {
					if (id.isEmpty()) return CompletableFuture.completedFuture(Optional.<PlayerSkin>empty());
					return CompletableFuture
							.supplyAsync(() -> mc.services().sessionService().fetchProfile(id.get(), true), Util.ioPool())
							.thenCompose(res -> {
								GameProfile p = res != null ? res.profile() : null;
								if (p == null) return CompletableFuture.completedFuture(Optional.<PlayerSkin>empty());
								return mc.getSkinManager().get(p);
							});
				})
				.whenComplete((opt, err) -> {
					INFLIGHT.decrementAndGet();
					e.pending = false;
					if (err != null) e.retryAt = System.currentTimeMillis() + ERROR_MS;
					else if (opt.isPresent()) e.skin = opt.get();
					else e.retryAt = System.currentTimeMillis() + NOT_FOUND_MS;
				});
	}

	/** UUID da conta original com esse nick; vazio se o nick nao existe. Lanca em erro de rede (o chamador espera e tenta depois). */
	private static Optional<UUID> lookupId(String name) throws IOException {
		IOException last = null;
		for (String base : LOOKUP) {
			HttpURLConnection c = null;
			try {
				c = (HttpURLConnection) URI.create(base + name).toURL().openConnection();
				c.setConnectTimeout(5000);
				c.setReadTimeout(5000);
				c.setRequestProperty("Accept", "application/json");
				int code = c.getResponseCode();
				if (code == 404 || code == 204) return Optional.empty();
				if (code != 200) {
					last = new IOException("HTTP " + code);
					continue;
				}
				try (InputStream in = c.getInputStream()) {
					String body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
					String id = JsonParser.parseString(body).getAsJsonObject().get("id").getAsString();
					return Optional.of(parseUuid(id));
				}
			} catch (IOException | RuntimeException ex) {
				last = ex instanceof IOException io ? io : new IOException(ex);
			} finally {
				if (c != null) c.disconnect();
			}
		}
		throw last != null ? last : new IOException("lookup falhou");
	}

	private static UUID parseUuid(String hex) {
		return UUID.fromString(hex.replaceFirst(
				"(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{12})", "$1-$2-$3-$4-$5"));
	}
}
