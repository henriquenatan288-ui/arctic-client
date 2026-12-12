package com.witch.module;

import com.witch.gui.Toasts;
import com.witch.render.GlowItems;
import com.witch.setting.ColorSetting;

/** Linha brilhante em volta dos itens (na mao, no chao e em quadros). */
public class GlowItemsModule extends Module {
	public static GlowItemsModule instance;
	public static volatile boolean on;

	public final ColorSetting color = add(new ColorSetting("Color", 7));
	public final com.witch.setting.IntSetting thickness = add(new com.witch.setting.IntSetting("Espessura (1 fina ... 8)", 1, 8, 3, ""));
	private String shown;

	public GlowItemsModule() {
		super("Item Outline", Category.VISUALS);
		instance = this;
	}

	@Override
	protected void onEnable() {
		on = true;
		since = 0L; okShown = false; hintShown = false; errShown = null;
		shown = null;
		GlowItems.status = null;
	}

	@Override
	protected void onDisable() {
		on = false;
	}

	private long since = 0L;
	private boolean okShown, hintShown;
	private String errShown;

	@Override
	public void onTick() {
		if (!on) return;
		long now = System.currentTimeMillis();
		if (since == 0L) since = now;
		String err = GlowItems.lastError;
		if (err != null && !err.equals(errShown)) {
			errShown = err;
			Toasts.push("Item Outline: erro no contorno: " + err, false);
		} else if (GlowItems.hits > 0 && !okShown) {
			okShown = true;
			Toasts.push("Item Outline: contorno desenhando", true);
		} else if (GlowItems.hits == 0 && !hintShown && now - since > 6000L && GlowItems.statusOk) {
			hintShown = true;
			Toasts.push("Item Outline: shader ok, mas nenhum contorno desenhado (segure uma espada; se nada aparecer o mixin nao entrou)", false);
		}
		String st = GlowItems.status;
		if (st != null && !st.equals(shown)) {
			shown = st;
			Toasts.push("Item Outline: " + st, GlowItems.statusOk);
		}
	}
}
