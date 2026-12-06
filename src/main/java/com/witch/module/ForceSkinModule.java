package com.witch.module;

import com.mojang.authlib.GameProfile;
import com.witch.setting.IntSetting;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Force Skin: em servidor pirata (offline-mode) o UUID do jogador nao existe na Mojang, entao a skin nunca carrega e
 * todo mundo vira Steve/Alex. Este modulo busca a skin publica da conta original com o MESMO NICK e a mostra so no
 * seu client (nao muda nada para os outros jogadores nem para o servidor). Nick sem conta original continua padrao.
 */
public class ForceSkinModule extends Module {
	private static ForceSkinModule instance;

	private final IntSetting onlyDefault = add(new IntSetting("Only default skins (0/1)", 0, 1, 1, ""));

	public ForceSkinModule() {
		super("Force Skin", Category.AVATAR);
		instance = this;
	}

	@Override
	protected void onDisable() {
		ForceSkinCache.clear();
	}

	/**
	 * Chamado pelo mixin de PlayerInfo.getSkin(), varias vezes por frame por jogador: precisa ser barato e nunca bloquear.
	 * Devolve a skin forcada, ou null para manter a original.
	 */
	public static PlayerSkin override(PlayerInfo info, PlayerSkin original) {
		ForceSkinModule m = instance;
		if (m == null || !m.isEnabled() || original == null) return null;
		GameProfile gp = info.getProfile();
		// Mesma sobrecarga que o SkinManager usa de fallback enquanto a skin nao carrega (ou nunca, em servidor pirata).
		if (m.onlyDefault.get() == 1 && !original.equals(DefaultPlayerSkin.get(gp))) return null;
		return ForceSkinCache.get(gp.name());
	}
}
