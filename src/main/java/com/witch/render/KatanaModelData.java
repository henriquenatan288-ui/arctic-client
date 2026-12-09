package com.witch.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Pecas (cubos) do modelo do Katana 3D (assets/witch/models/item/katana_diamond_sword.json), lidas do proprio mod.
 * Ignora a rotacao diagonal de item: a katana fica reta. Cada peca: x0,y0,z0,x1,y1,z1 (unidades de modelo) e a chave
 * de textura (0 lamina, 1 fio, 2 cabo, 3 amarracao, 4 guarda).
 */
public final class KatanaModelData {
	private KatanaModelData() {}

	/** Altura total do modelo (unidades): usada para virar a katana de ponta-cabeca. */
	public static final float TOP = 27.4f;
	private static List<float[]> parts;

	public static synchronized List<float[]> parts() {
		if (parts != null) return parts;
		List<float[]> out = new ArrayList<>();
		try (InputStream in = KatanaModelData.class.getResourceAsStream("/assets/witch/models/item/katana_diamond_sword.json")) {
			if (in != null) {
				JsonObject j = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				for (JsonElement el : j.getAsJsonArray("elements")) {
					JsonObject e = el.getAsJsonObject();
					JsonArray f = e.getAsJsonArray("from"), t = e.getAsJsonArray("to");
					String tex = "b";
					for (var face : e.getAsJsonObject("faces").entrySet()) {
						String v = face.getValue().getAsJsonObject().get("texture").getAsString();
						tex = v.startsWith("#") ? v.substring(1) : v;
						break;
					}
					int key = switch (tex) { case "e" -> 1; case "h" -> 2; case "w" -> 3; case "g" -> 4; default -> 0; };
					out.add(new float[] {f.get(0).getAsFloat(), f.get(1).getAsFloat(), f.get(2).getAsFloat(),
							t.get(0).getAsFloat(), t.get(1).getAsFloat(), t.get(2).getAsFloat(), key});
				}
			}
		} catch (Throwable ignored) {
		}
		parts = out;
		return out;
	}

	/** Cor da peca: aco claro, fio na cor da chance (com brilho), cabo escuro, amarracao vermelha, guarda dourada. */
	public static int color(int key, int edgeArgb, float glow) {
		return switch (key) {
			case 1 -> brighten(edgeArgb, glow);
			case 2 -> 0x14151A;
			case 3 -> 0xA52828;
			case 4 -> 0xE6BE3C;
			default -> brighten(0xE8F2F8, glow * 0.4f);
		};
	}

	private static int brighten(int argb, float g) {
		int r = Math.min(255, Math.round(((argb >> 16) & 255) * (1f + g)));
		int gr = Math.min(255, Math.round(((argb >> 8) & 255) * (1f + g)));
		int b = Math.min(255, Math.round((argb & 255) * (1f + g)));
		return (r << 16) | (gr << 8) | b;
	}
}
