package com.witch.module;

import com.witch.setting.IntSetting;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Otimizacao: baixa as opcoes de video que mais pesam com muitas chunks (particulas, mistura de bioma,
 * sombras, nuvens, distancia de entidades, folhas rapidas...). Guarda os valores originais num arquivo de backup e
 * devolve tudo ao desligar (ou ao abrir o jogo de novo, se ele fechou com o modulo ligado).
 * Nao mexe na distancia de renderizacao.
 * Nivel 1: sombras/nuvens/fade/particulas. Nivel 2: + mistura de bioma, clima, distancia de entidades, folhas rapidas.
 * Nivel 3: mais agressivo e sem oclusao ambiente nem transparencia melhorada.
 */
public class OptimizationModule extends Module {
	public final IntSetting level = add(new IntSetting("Nivel (1 leve, 2 medio, 3 maximo)", 1, 3, 2, ""));

	private boolean applied;
	private int appliedLevel;
	private final Properties orig = new Properties();

	public OptimizationModule() {
		super("Performance Mode", Category.UTILITY);
	}

	private static Path backupFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("witch-optimization-backup.properties");
	}

	@Override
	public void onTick() {
		if (Minecraft.getInstance().options == null) return;
		if (!applied || appliedLevel != level.get()) apply();
	}

	@Override
	protected void onDisable() {
		restore(true);
		applied = false;
	}

	/** Roda a troca de UMA opcao: um erro nela (valor ausente/invalido no backup) nao impede as demais. */
	private static void guard(String what, Runnable r) {
		try {
			r.run();
		} catch (Throwable t) {
			System.out.println("[Night] optimization: " + what + ": " + t);
		}
	}

	private int origInt(String k) { return Integer.parseInt(orig.getProperty(k)); }
	private double origDouble(String k) { return Double.parseDouble(orig.getProperty(k)); }
	private boolean origBool(String k) { return Boolean.parseBoolean(orig.getProperty(k)); }

	private void capture(Options o) {
		orig.setProperty("particles", o.particles().get().name());
		orig.setProperty("clouds", o.cloudStatus().get().name());
		orig.setProperty("shadows", String.valueOf(o.entityShadows().get()));
		orig.setProperty("fade", String.valueOf(o.chunkSectionFadeInTime().get()));
		orig.setProperty("blend", String.valueOf(o.biomeBlendRadius().get()));
		orig.setProperty("weather", String.valueOf(o.weatherRadius().get()));
		orig.setProperty("entdist", String.valueOf(o.entityDistanceScaling().get()));
		orig.setProperty("ao", String.valueOf(o.ambientOcclusion().get()));
		orig.setProperty("leaves", String.valueOf(o.cutoutLeaves().get()));
		orig.setProperty("transp", String.valueOf(o.improvedTransparency().get()));
		store();
	}

	private void store() {
		try (OutputStream out = Files.newOutputStream(backupFile())) {
			orig.store(out, "Valores originais (Witch Optimization)");
		} catch (Throwable t) {
			// sem backup em disco os originais so sobrevivem enquanto o jogo estiver aberto
			System.out.println("[Night] optimization: nao consegui salvar o backup: " + t);
		}
	}

	private void loadBackup() {
		orig.clear();
		try (InputStream in = Files.newInputStream(backupFile())) {
			orig.load(in);
		} catch (Throwable ignored) {
			// normal na primeira vez: ainda nao existe backup
		}
	}

	/** Devolve os valores originais; deleteBackup = true quando o modulo foi desligado de vez. */
	private void restore(boolean deleteBackup) {
		Options o = Minecraft.getInstance().options;
		if (o == null) return;
		if (orig.isEmpty()) loadBackup();
		if (orig.isEmpty()) return;
		guard("particles", () -> o.particles().set(ParticleStatus.valueOf(orig.getProperty("particles"))));
		guard("clouds", () -> o.cloudStatus().set(CloudStatus.valueOf(orig.getProperty("clouds"))));
		guard("shadows", () -> o.entityShadows().set(origBool("shadows")));
		guard("fade", () -> o.chunkSectionFadeInTime().set(origDouble("fade")));
		guard("blend", () -> o.biomeBlendRadius().set(origInt("blend")));
		guard("weather", () -> o.weatherRadius().set(origInt("weather")));
		guard("entdist", () -> o.entityDistanceScaling().set(origDouble("entdist")));
		guard("ao", () -> o.ambientOcclusion().set(origBool("ao")));
		if (orig.containsKey("leaves")) guard("leaves", () -> o.cutoutLeaves().set(origBool("leaves")));
		if (orig.containsKey("transp")) guard("transp", () -> o.improvedTransparency().set(origBool("transp")));
		if (deleteBackup) {
			orig.clear();
			try {
				Files.deleteIfExists(backupFile());
			} catch (Throwable ignored) {
			}
		}
	}

	private void apply() {
		Options o = Minecraft.getInstance().options;
		if (o == null) return;
		if (!applied) {
			loadBackup(); // se o jogo fechou ligado, os originais estao no backup (nao nas opcoes atuais)
			if (orig.isEmpty()) {
				capture(o);
			} else {
				// Backup de uma versao anterior nao tem as chaves novas. Aquela versao nunca mexeu nessas duas opcoes,
				// entao o valor atual delas e o original: completa o backup para o restore poder devolve-las.
				boolean added = false;
				if (!orig.containsKey("leaves")) { orig.setProperty("leaves", String.valueOf(o.cutoutLeaves().get())); added = true; }
				if (!orig.containsKey("transp")) { orig.setProperty("transp", String.valueOf(o.improvedTransparency().get())); added = true; }
				if (added) store();
			}
		}
		final int lv = level.get();
		// Cada opcao recebe o valor FINAL de uma vez: o do nivel, ou o original se esse nivel nao mexe nela. Antes, cada
		// troca de nivel devolvia tudo ao original e aplicava de novo, e opcoes como a mistura de bioma recarregam as
		// chunks a cada mudanca de valor (duas recargas por troca).
		guard("shadows", () -> o.entityShadows().set(false));
		guard("clouds", () -> o.cloudStatus().set(CloudStatus.OFF));
		guard("fade", () -> o.chunkSectionFadeInTime().set(0.0));
		guard("particles", () -> o.particles().set(lv >= 3 ? ParticleStatus.MINIMAL : ParticleStatus.DECREASED));
		guard("blend", () -> o.biomeBlendRadius().set(lv >= 3 ? 0 : lv >= 2 ? 1 : origInt("blend")));
		guard("weather", () -> o.weatherRadius().set(lv >= 3 ? 3 : lv >= 2 ? 5 : origInt("weather")));
		guard("entdist", () -> o.entityDistanceScaling().set(lv >= 3 ? 0.5 : lv >= 2 ? 0.75 : origDouble("entdist")));
		guard("ao", () -> o.ambientOcclusion().set(lv >= 3 ? false : origBool("ao")));
		guard("leaves", () -> o.cutoutLeaves().set(lv >= 2 ? false : origBool("leaves")));
		guard("transp", () -> o.improvedTransparency().set(lv >= 3 ? false : origBool("transp")));
		applied = true;
		appliedLevel = lv;
	}
}
