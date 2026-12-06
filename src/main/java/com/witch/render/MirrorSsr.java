package com.witch.render;

import java.util.Collection;

/**
 * PORT 1.21.11: o reflexo SSR do Mirror Floor ainda nao foi portado (a versao original esta em src/disabled/MirrorSsr.java.txt).
 * Este stub mantem a API: working fica sempre false, entao o modulo cai no modo sem reflexo.
 */
public final class MirrorSsr {
	private MirrorSsr() {}

	public static volatile boolean working;

	public interface Source {
		boolean ssrWanted();

		/** cada item: {x, y, z, forca 0..1} */
		Collection<float[]> ssrTiles();

		/** cor de fallback (rgb 0..1) quando o raio nao acha nada */
		float[] ssrTint();
	}

	public static Source source;

	public static void init() {
		// nao portado
	}
}
