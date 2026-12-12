package com.witch.config;

import java.util.HashMap;
import java.util.Map;

/** Nomes antigos dos modulos: a config salva com o nome velho continua valendo depois da renomeacao. */
public final class ModuleRenames {
	private ModuleRenames() {}

	private static final Map<String, String> OLD_TO_NEW = new HashMap<>();

	static {
		String[] p = {
			"Cosmic FX", "Space Effects",
			"Night Theme", "Night Mood",
			"Filter", "Color Filter",
			"Galaxy", "Galaxy Items",
			"Players Galaxy", "Galaxy Players",
			"Elytra Shader", "Galaxy Elytra",
			"Frame Fix", "FPS Stabilizer",
			"Optimization", "Performance Mode",
			"Shaders: Clean", "Clean Shader",
			"Sky", "Custom Sky",
			"Bounce", "Landing Bounce",
			"Pogo", "Pogo Jump",
			"Sink", "Fast Sink",
			"Hover", "Air Hover",
			"Launch", "Launch Up",
			"Break Wave", "Break Effect",
			"Straight Swing", "Classic Swing",
			"Slow Hit Visual", "Slow Swing",
			"Spinner", "Spin Player",
			"Dolphin", "Swim Speed",
			"Ambient Dust", "Floating Dust",
			"Mirror Floor", "Floor Reflections",
			"Glow Items", "Item Outline",
			"Glow Players", "Player Outline",
			"Fire Head", "Flaming Head",
			"Ancient Finder", "Debris Finder",
			"Sus Hole Finder", "Hole Finder",
			"Entity Alert", "Villager Finder",
			"Anti Vanish", "Vanish Revealer",
			"Cooldown Guard", "Swing Guard",
			"Strafe", "Air Strafe",
			"Slide", "Ice Slide",
			"Speed", "Walk Speed",
			"Auto Miner", "Ore Miner Bot",
			"Auto Mine", "Hold Break",
			"Auto Base", "Area Breaker",
			"Weather Off", "No Weather",
			"Better Rain", "Rain Ripples",
			"Block Outline", "Block Highlight",
			"Hide Name", "Hide Scoreboard",
			"Nametags", "Health Nametags",
			"Spider", "Wall Climb",
			"Lag Handler", "Lag Switch",
			"Crosshair", "Custom Crosshair",
			"Sus Chunk Finder", "Sus Finder"
		};
		for (int i = 0; i + 1 < p.length; i += 2) OLD_TO_NEW.put(p[i], p[i + 1]);
	}

	/** Nome atual do modulo para uma chave salva (o proprio nome, se nao foi renomeado). */
	public static String migrate(String saved) {
		return OLD_TO_NEW.getOrDefault(saved, saved);
	}
}
