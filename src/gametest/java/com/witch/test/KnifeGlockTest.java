package com.witch.test;

import com.witch.module.ModuleManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Karambit 3D, Glock 3D (+ disparo) e Item Outline: screenshots em primeira/terceira pessoa e no chao. */
public class KnifeGlockTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("WTEST " + s); }
	static void mod(ClientGameTestContext c, String n, boolean on) {
		c.runOnClient(mc -> {
			var m = ModuleManager.byName(n);
			if (m == null) { log("MISSING " + n); return; }
			if (m.isEnabled() != on) m.toggle();
		});
	}
	static void hold(ClientGameTestContext c, net.minecraft.world.item.Item it) {
		c.runOnClient(mc -> { mc.player.getInventory().setItem(0, new ItemStack(it)); mc.player.getInventory().setSelectedSlot(0); });
	}
	static void cam(ClientGameTestContext c, CameraType t) { c.runOnClient(mc -> mc.options.setCameraType(t)); }

	@Override public void runTest(ClientGameTestContext c) {
		c.waitTicks(20);
		try (var sp = c.worldBuilder().create()) {
			c.waitTicks(80);
			var srv = sp.getServer();
			srv.runCommand("time set day");
			srv.runCommand("weather clear");
			c.runOnClient(mc -> { mc.options.hideGui = false; mc.player.setXRot(15f); });
			c.waitTicks(20);

			// ---- Karambit ----
			mod(c, "Knife 3D", true);
			hold(c, Items.NETHERITE_SWORD);
			c.waitTicks(15);
			c.takeScreenshot("k1-karambit-1p");
			cam(c, CameraType.THIRD_PERSON_FRONT); c.waitTicks(8);
			c.takeScreenshot("k2-karambit-3p");
			cam(c, CameraType.FIRST_PERSON);
			srv.runCommand("kill @e[type=item]");
			srv.runCommand("summon minecraft:item ^ ^ ^1.6 {Item:{id:\"minecraft:netherite_sword\",count:1},PickupDelay:32767,Motion:[0.0,0.0,0.0]}");
			c.runOnClient(mc -> mc.player.setXRot(60f));
			c.waitTicks(25);
			c.takeScreenshot("k3-karambit-ground");
			mod(c, "Knife 3D", false);

			// ---- Glock ----
			c.runOnClient(mc -> mc.player.setXRot(15f));
			mod(c, "Glock 3D", true);
			hold(c, Items.BOW);
			c.waitTicks(15);
			c.takeScreenshot("g1-glock-1p");
			cam(c, CameraType.THIRD_PERSON_FRONT); c.waitTicks(8);
			c.takeScreenshot("g2-glock-3p");
			cam(c, CameraType.FIRST_PERSON);
			c.runOnClient(mc -> com.witch.module.GlockModule.shoot(mc));
			c.waitTicks(2);
			c.takeScreenshot("g3-glock-shot");
			mod(c, "Glock 3D", false);

			// ---- Item Outline ----
			c.runOnClient(mc -> mc.player.setXRot(15f));
			hold(c, Items.NETHERITE_SWORD);
			mod(c, "Item Outline", true);
			c.waitTicks(40);
			c.runOnClient(mc -> log("OUTLINE status=" + com.witch.render.GlowItems.status + " ok=" + com.witch.render.GlowItems.statusOk
					+ " hits=" + com.witch.render.GlowItems.hits + " err=" + com.witch.render.GlowItems.lastError));
			c.takeScreenshot("o1-outline-1p");
			c.runOnClient(mc -> mc.player.setXRot(45f));
			c.waitTicks(10);
			c.takeScreenshot("o2-outline-ground");
			cam(c, CameraType.THIRD_PERSON_FRONT); c.waitTicks(8);
			c.takeScreenshot("o3-outline-3p");
			c.runOnClient(mc -> log("OUTLINE final hits=" + com.witch.render.GlowItems.hits + " err=" + com.witch.render.GlowItems.lastError));
			mod(c, "Item Outline", false);
			// ---- variantes de pegada (modelos so do teste): primeira pessoa ----
			c.runOnClient(mc -> mc.player.setXRot(15f));
			for (String base : new String[] {"karambit", "glock"}) {
				for (int v = 1; v <= 4; v++) {
					final String nm = base + "_v" + v;
					cam(c, CameraType.FIRST_PERSON);
					c.runOnClient(mc -> {
						var st = new ItemStack(Items.NETHERITE_SWORD);
						st.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.fromNamespaceAndPath("witch", nm));
						mc.player.getInventory().setItem(0, st); mc.player.getInventory().setSelectedSlot(0);
					});
					c.waitTicks(12);
					c.takeScreenshot("v-" + nm);
				}
			}
			log("FIM");
		}
	}
}
