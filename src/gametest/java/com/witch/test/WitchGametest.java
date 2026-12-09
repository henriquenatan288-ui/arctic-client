package com.witch.test;

import com.witch.gui.ClickGuiScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Roda o jogo sem tela no CI e tira screenshots das telas do Witch Client. */
public class WitchGametest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.waitTicks(120);
		context.takeScreenshot("01-title");
		try (var sp = context.worldBuilder().create()) {
			context.waitTicks(60);
			context.waitTicks(20);
			context.takeScreenshot("03-world");
			// dia + shaders Clean nos 3 estilos novos (Fantasia, Love, Por do sol)
			sp.getServer().runCommand("time set day");
			context.runOnClient(mc -> {
				var cl = com.witch.module.ModuleManager.byName("Shaders: Clean");
				if (cl == null) return;
				if (!cl.isEnabled()) cl.toggle();
				for (var q : cl.settings()) if (q instanceof com.witch.setting.IntSetting i && i.name.startsWith("Estilo")) i.set(4);
			});
			context.waitTicks(30);
			context.runOnClient(mc -> { var cl = com.witch.module.ModuleManager.byName("Shaders: Clean"); if (cl != null && !cl.isEnabled()) cl.toggle(); if (cl != null) for (var q : cl.settings()) if (q instanceof com.witch.setting.IntSetting i && i.name.startsWith("Luz na mao")) i.set(1); mc.player.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH)); mc.player.getInventory().setSelectedSlot(0); });
			sp.getServer().runCommand("time set midnight");
			context.waitTicks(40);
			context.takeScreenshot("03z-torch-night");
			context.takeScreenshot("03a-clean-fantasia");
			context.runOnClient(mc -> { var cl = com.witch.module.ModuleManager.byName("Shaders: Clean"); if (cl != null) for (var q : cl.settings()) if (q instanceof com.witch.setting.IntSetting i && i.name.startsWith("Estilo")) i.set(5); });
			context.waitTicks(30);
			context.takeScreenshot("03b-clean-love");
			context.runOnClient(mc -> { var cl = com.witch.module.ModuleManager.byName("Shaders: Clean"); if (cl != null) for (var q : cl.settings()) if (q instanceof com.witch.setting.IntSetting i && i.name.startsWith("Estilo")) i.set(6); });
			context.waitTicks(30);
			context.takeScreenshot("03c-clean-porDoSol");
			context.runOnClient(mc -> { var cl = com.witch.module.ModuleManager.byName("Shaders: Clean"); if (cl != null && cl.isEnabled()) cl.toggle(); });
			context.waitTicks(10);
			context.runOnClient(mc -> {
				for (var m : com.witch.module.ModuleManager.all()) {
					if (m.name.equals("Fullbright") || m.name.equals("Tracers") || m.name.equals("Player ESP") || m.name.equals("Fly") || m.name.equals("Crosshair") || m.name.equals("Sky") || m.name.equals("Fog") || m.name.equals("Glow Players") || m.name.equals("Jump Circles") || m.name.equals("Card Particles") || m.name.equals("Filter")) m.toggle();
				}
			});
			context.waitTicks(40);
			context.runOnClient(mc -> com.witch.module.CardParticlesModule.burst(mc.player.getX(), mc.player.getY() + 1.6, mc.player.getZ() + 2.5, 14));
			context.waitTicks(8);
			context.takeScreenshot("04-hud");
			context.runOnClient(mc -> mc.player.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD)));
			context.waitTicks(10);
			context.takeScreenshot("13-karambit");
			context.runOnClient(mc -> { var gm = com.witch.module.ModuleManager.byName("Glow Items"); if (gm != null && !gm.isEnabled()) gm.toggle(); });
			context.waitTicks(10);
			context.takeScreenshot("14-glowitem");
			context.runOnClient(mc -> { var gm = com.witch.module.ModuleManager.byName("Glow Items"); if (gm != null && gm.isEnabled()) gm.toggle(); });
			context.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			context.waitTicks(30);
			context.takeScreenshot("07-inventory");
			context.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(null, mc.options)));
			context.waitTicks(30);
			context.takeScreenshot("08-options");
			context.runOnClient(mc -> mc.setScreen(new com.witch.gui.HudEditScreen()));
			context.waitTicks(20);
			context.takeScreenshot("12-hudedit");
			context.runOnClient(mc -> mc.setScreen(new ClickGuiScreen()));
			context.waitTicks(60);
			context.takeScreenshot("05-clickgui-world");
		}
		context.runOnClient(mc -> mc.setScreen(new ClickGuiScreen()));
		context.waitTicks(60);
		context.takeScreenshot("02-clickgui");
		System.setProperty("witch.noTitleSwap", "true");
		context.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));
		context.waitTicks(5);
	}
}
