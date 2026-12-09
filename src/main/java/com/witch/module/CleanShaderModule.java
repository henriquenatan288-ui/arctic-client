package com.witch.module;

import com.witch.gui.Toasts;
import com.witch.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Shaders: Clean - post effect que deixa o mundo mais limpo e bonito (nitidez, cor, contraste, brilho suave,
 * vinheta). Cede a vez para Filter e Cosmic FX (so um post effect por vez) e para a visao de creeper/aranha.
 */
public class CleanShaderModule extends Module {
	public final IntSetting style = add(new IntSetting("Estilo (1 natural 2 vivo 3 cinema 4 fantasia 5 love 6 por do sol)", 1, 6, 2, ""));
	public final IntSetting level = add(new IntSetting("Intensidade (1 leve ... 3 forte)", 1, 3, 2, ""));
	/** Luz do bloco segurado na mao ilumina o terreno ao redor (ver HeldLight). */
	public final IntSetting heldLight = add(new IntSetting("Luz na mao (0/1)", 0, 1, 1, ""));

	private Identifier applied;
	private boolean warned;

	public CleanShaderModule() {
		super("Shaders: Clean", Category.SHADERS);
	}

	private static boolean ours(Identifier id) {
		return id != null && "witch".equals(id.getNamespace());
	}

	private static boolean otherOurs() {
		return (FilterModule.instance != null && FilterModule.instance.isEnabled())
				|| (CosmicFxModule.instance != null && CosmicFxModule.instance.isEnabled());
	}

	@Override
	public void onTick() {
		var gr = Minecraft.getInstance().gameRenderer;
		if (gr == null) return;
		Identifier cur = gr.currentPostEffect();
		if (otherOurs()) { // Filter/Cosmic mandam; nao brigar pelo efeito
			if (applied != null && ours(cur) && cur.equals(applied)) gr.clearPostEffect();
			applied = null;
			return;
		}
		if (cur != null && !ours(cur)) return; // visao de creeper/aranha: deixa o jogo mandar
		Identifier want = Identifier.fromNamespaceAndPath("witch", "clean_" + style.get() + "_" + level.get());
		if (want.equals(cur) && want.equals(applied)) return;
		try {
			gr.setPostEffect(want);
			applied = want;
		} catch (Throwable t) {
			if (!warned) {
				warned = true;
				Toasts.push("Shaders: Clean - nao consegui ativar", false);
				System.out.println("[Night] clean shader: " + t);
			}
		}
	}

	@Override
	protected void onDisable() {
		applied = null;
		try {
			var gr = Minecraft.getInstance().gameRenderer;
			if (gr != null && ours(gr.currentPostEffect()) && !otherOurs()) gr.clearPostEffect();
		} catch (Throwable ignored) {
		}
	}
}
