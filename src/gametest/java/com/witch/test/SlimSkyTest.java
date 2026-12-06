package com.witch.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Verificacao visual do Slim Sky (noite, 4 direcoes) e do plasma (para confirmar que a refatoracao do PlasmaSky nao o quebrou). */
public class SlimSkyTest implements FabricClientGameTest {
	private static void mode(ClientGameTestContext c, int m) {
		c.runOnClient(mc -> {
			var sky = com.witch.module.ModuleManager.byName("Sky");
			if (sky == null) { System.out.println("WTEST MISSING Sky"); return; }
			if (!sky.isEnabled()) sky.toggle();
			for (var st : sky.settings()) if (st.name.startsWith("Mode")) st.fromNumber(m);
			System.out.println("WTEST sky mode=" + m);
		});
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		c.waitTicks(20);
		try (var sp = c.worldBuilder().create()) {
			sp.getClientLevel().waitForChunksRender();
			var srv = sp.getServer();
			c.waitTicks(30);
			srv.runCommand("time set midnight");
			srv.runCommand("weather clear");
			mode(c, 3);
			c.waitTicks(40);
			for (int i = 0; i < 4; i++) {
				final float yaw = i * 90f;
				c.runOnClient(mc -> { mc.player.setYRot(yaw); mc.player.setXRot(-12f); });
				c.waitTicks(10);
				c.takeScreenshot("20-slimsky-" + (i * 90));
			}
			mode(c, 2);
			c.runOnClient(mc -> { mc.player.setYRot(0f); mc.player.setXRot(-12f); });
			c.waitTicks(40);
			c.takeScreenshot("21-plasma-0");
		}
		System.out.println("WTEST FIM slimsky");
	}
}
