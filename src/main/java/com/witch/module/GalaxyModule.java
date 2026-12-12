package com.witch.module;

import com.witch.gui.Toasts;
import com.witch.render.GalaxyTools;
import com.witch.setting.IntSetting;

/**
 * Efeito galaxia nas ferramentas de diamante e netherite. Desligado = texturas normais do client.
 * Modo 1 (animada): textura animada pela troca de modelo, sem shader; a ferramenta nunca some.
 * Modo 2 (shader): shader proprio, camadas de estrelas em espaco de tela (precisa compilar no aparelho).
 * Itens extras (totem, maca dourada, elytra, armadura, ou todos) sempre usam o shader, em qualquer modo.
 */
public class GalaxyModule extends Module {
	public static GalaxyModule instance;
	/** Lido pelo render de itens a cada frame; mantido em dia por onEnable/onDisable. */
	public static volatile boolean on;

	public final IntSetting model3d = add(new IntSetting("Espada 3D na mao (0 normal, 1 modelo 3D) - modo 1", 0, 1, 0, ""));
	public final IntSetting mode = add(new IntSetting("Modo (1 animada, 2 shader)", 1, 2, 1, ""));
	public final IntSetting scope = add(new IntSetting("Itens (1 ferramentas, 2 +totem/maca/elytra/armadura, 3 todos na mao/chao; hotbar so 1 e 2)", 1, 3, 2, ""));
	public final IntSetting whole = add(new IntSetting("Ferramenta (1 so lamina/cabeca, 2 inteira) - modo 2", 1, 2, 2, ""));
	public final IntSetting gui = add(new IntSetting("Hotbar e inventario (1 normal, 2 galaxia)", 1, 2, 2, ""));
	public final IntSetting style = add(new IntSetting("Estilo (1 ciano 2 roxo 3 fogo 4 vazio 5 aurora 6 rosa 7 arco-iris 8 plasma)", 1, 8, 1, ""));
	private String shown;
	private int lastMode = -1;

	public GalaxyModule() {
		super("Galaxy Items", Category.VISUALS);
		instance = this;
	}

	@Override
	protected void onEnable() {
		on = true;
		shown = null;
	}

	@Override
	protected void onDisable() {
		on = false;
	}

	@Override
	public void onTick() {
		if (!on) return;
		int m = mode.get() * 100 + style.get() * 10 + scope.get() + whole.get() * 1000 + gui.get() * 10000;
		if (m != lastMode) { // trocou o modo: pede um novo aviso de estado
			lastMode = m;
			shown = null;
			GalaxyTools.status = null;
		}
		String st = GalaxyTools.status;
		if (st != null && !st.equals(shown)) {
			shown = st;
			Toasts.push("Galaxy: " + st, GalaxyTools.statusOk);
		}
	}
}
