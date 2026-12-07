package com.witch.module;

import com.witch.setting.KeybindSetting;
import com.witch.setting.Setting;

import java.util.ArrayList;
import java.util.List;

public abstract class Module {
	public final String name;
	public Category category;
	private boolean enabled;
	/** Falhas seguidas no onTick; usado por ModuleManager.guarded. */
	int failStreak;
	private final List<Setting> settings = new ArrayList<>();
	public final KeybindSetting keybind = new KeybindSetting();

	public float hoverAnim = 0f;
	public float toggleAnim = 0f;

	protected Module(String name, Category category) {
		this.name = name;
		this.category = category;
		settings.add(keybind);
	}

	protected <T extends Setting> T add(T setting) {
		settings.add(setting);
		return setting;
	}

	public List<Setting> settings() {
		return settings;
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean value) {
		if (this.enabled == value) return;
		this.enabled = value;
		com.witch.gui.Toasts.push(name, value);
		if (value) onEnable(); else onDisable();
	}

	public void toggle() {
		boolean was = enabled;
		setEnabled(!enabled);
		if (enabled != was) Sfx.toggle(enabled);
	}

	public void onTick() {}

	/** Chamado uma vez por frame renderizado (so com mundo carregado); dt em segundos. Para coisas que precisam de suavidade acima de 20 Hz. */
	public void onFrame(float dt) {}

	protected void onEnable() {}

	protected void onDisable() {}
}