package com.witch.gui;

import com.witch.module.AntiVanishModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lista de jogadores (cabeca, nome, cargo). Os marcados viram os "perigosos" do Anti Vanish.
 * Digite para filtrar por nome ou cargo. Marcados que nao estao online tambem aparecem (como "Offline"),
 * para poderem ser desmarcados.
 */
public class AntiVanishScreen extends Screen {
	private static final int ROW = 20;
	private static final int FILTER_H = 14;
	private static final int FILTER_MAX = 24;
	/** A lista e remontada no maximo a cada tanto (e na hora ao marcar/filtrar), nao a cada frame. */
	private static final long CACHE_MS = 500L;
	private static final String OFFLINE = "Offline";

	private final Screen parent;
	private float scroll = 0f;
	private boolean pressed, moved;
	private double pressY, scrollStart;
	/** Jogador sob o clique; guardado pelo nome porque a lista pode mudar entre apertar e soltar. */
	private String pressedName = null;

	private String filter = "";
	private List<Row> cache = List.of();
	private long cacheAt = 0L;
	private boolean dirty = true;
	private int marked = 0;

	public AntiVanishScreen(Screen parent) {
		super(Component.literal("Anti Vanish"));
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(parent);
	}

	/** info e null para marcado que nao esta online. */
	private record Row(PlayerInfo info, String name, String rank, boolean danger) {}

	private List<Row> rows() {
		long now = System.currentTimeMillis();
		if (dirty || now - cacheAt > CACHE_MS) {
			cache = build();
			cacheAt = now;
			dirty = false;
		}
		return cache;
	}

	private static boolean matches(String f, String name, String rank) {
		return f.isEmpty() || name.toLowerCase(Locale.ROOT).contains(f) || rank.toLowerCase(Locale.ROOT).contains(f);
	}

	private List<Row> build() {
		String f = filter.toLowerCase(Locale.ROOT);
		List<Row> out = new ArrayList<>();
		Set<String> online = new HashSet<>();
		var conn = Minecraft.getInstance().getConnection();
		var me = Minecraft.getInstance().player;
		if (conn != null) {
			for (PlayerInfo i : conn.getOnlinePlayers()) {
				String n = i.getProfile().name();
				online.add(n.toLowerCase(Locale.ROOT));
				if (me != null && n.equals(me.getGameProfile().name())) continue;
				String rank = AntiVanishModule.rankOf(i);
				if (matches(f, n, rank)) out.add(new Row(i, n, rank, AntiVanishModule.isDangerous(n)));
			}
		}
		// Marcados que nao estao online: sem isso nao havia como desmarca-los por esta tela.
		List<String> names = AntiVanishModule.dangerousNames();
		marked = names.size();
		for (String n : names) {
			if (online.contains(n)) continue;
			if (matches(f, n, OFFLINE)) out.add(new Row(null, n, OFFLINE, true));
		}
		out.sort(Comparator.comparing((Row r) -> !r.danger())
				.thenComparing(r -> r.rank().toLowerCase(Locale.ROOT))
				.thenComparing(r -> r.name().toLowerCase(Locale.ROOT)));
		return out;
	}

	private int bw() { return Math.min(this.width - 12, 300); }
	private int bx() { return (this.width - bw()) / 2; }
	private int by() { return 8; }
	private int bh() { return this.height - 16; }
	private int filterY() { return by() + 32; }
	private int listTop() { return filterY() + FILTER_H + 4; }
	private int listBottom() { return by() + bh() - 22; }

	private float maxScroll(int n) {
		return Math.max(0, n * ROW - (listBottom() - listTop()));
	}

	private void refilter() {
		scroll = 0f;
		dirty = true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		List<Row> rows = rows();
		scroll = Mth.clamp(scroll, 0f, maxScroll(rows.size()));
		int fh = FontUtil.height();
		int accent = Theme.accent() | 0xFF000000;
		g.fill(0, 0, this.width, this.height, 0xA0000000);
		RenderUtil.roundRect(g, bx(), by(), bw(), bh(), 6, RenderUtil.alpha(Theme.SURFACE, 0.96f));
		RenderUtil.roundRect(g, bx(), by(), 3, bh(), 1, accent);
		FontUtil.draw(g, "Anti Vanish - marque os perigosos", bx() + 10, by() + 8, Theme.TXT_HI);
		FontUtil.draw(g, marked + " marcado(s) | toque para marcar", bx() + 10, by() + 8 + fh + 2, Theme.TXT_LOW);

		// campo de filtro (digite para filtrar)
		int fy = filterY();
		RenderUtil.roundRect(g, bx() + 8, fy, bw() - 16, FILTER_H, 4, Theme.WELL);
		boolean noFilter = filter.isEmpty();
		String shown = noFilter ? "Digite para filtrar por nome ou cargo"
				: filter + ((System.currentTimeMillis() / 500L) % 2L == 0L ? "_" : "");
		FontUtil.draw(g, ModuleRow.fit(shown, bw() - 28), bx() + 13, fy + (FILTER_H - fh) / 2,
				noFilter ? Theme.TXT_MUTE : Theme.TXT_HI);

		int top = listTop(), bot = listBottom();
		g.enableScissor(bx(), top, bx() + bw(), bot);
		int y = top - Math.round(scroll);
		for (Row r : rows) {
			if (y + ROW > top && y < bot) {
				boolean hov = RenderUtil.inside(mx, my, bx() + 4, y, bw() - 8, ROW - 2) && my >= top && my < bot;
				RenderUtil.roundRect(g, bx() + 4, y, bw() - 8, ROW - 2, 4,
						r.danger() ? 0x50FF4040 : (hov ? Theme.BORDER : Theme.SURFACE_HI));
				if (r.info() != null) {
					try {
						PlayerFaceExtractor.extractRenderState(g, r.info().getSkin(), bx() + 8, y + 2, ROW - 6, 0xFFFFFFFF);
					} catch (Throwable ignored) { }
				} else {
					RenderUtil.roundRect(g, bx() + 8, y + 2, ROW - 6, ROW - 6, 3, Theme.TRACK);
				}
				int tx = bx() + 8 + ROW - 6 + 6;
				FontUtil.draw(g, r.name(), tx, y + (ROW - 2 - fh) / 2, r.danger() ? 0xFFFF8A8A : Theme.TXT_HI);
				String rk = ModuleRow.fit(r.rank(), bw() / 3);
				int rw = FontUtil.width(rk);
				FontUtil.draw(g, rk, bx() + bw() - 34 - rw, y + (ROW - 2 - fh) / 2, Theme.TXT_LOW);
				// caixa de marcacao
				int cx = bx() + bw() - 24, cy = y + (ROW - 2 - 10) / 2;
				RenderUtil.roundRect(g, cx, cy, 10, 10, 3, Theme.BORDER_HI);
				RenderUtil.roundRect(g, cx + 1, cy + 1, 8, 8, 2, Theme.WELL);
				if (r.danger()) RenderUtil.roundRect(g, cx + 2, cy + 2, 6, 6, 1, 0xFFFF5555);
			}
			y += ROW;
		}
		g.disableScissor();
		if (rows.isEmpty()) {
			FontUtil.draw(g, noFilter ? "Nenhum jogador online" : "Nenhum resultado para o filtro",
					bx() + 10, top + 6, Theme.TXT_LOW);
		}

		// botao Pronto
		int dw = 70, dx = bx() + (bw() - dw) / 2, dy = by() + bh() - 18;
		boolean dh = RenderUtil.inside(mx, my, dx, dy, dw, 14);
		RenderUtil.roundRect(g, dx, dy, dw, 14, 5, dh ? Theme.BORDER_HI : Theme.TRACK);
		String d = "Pronto";
		FontUtil.draw(g, d, dx + (dw - FontUtil.width(d)) / 2, dy + (14 - fh) / 2, Theme.TXT_HI);
	}

	private int rowAt(double my, int n) {
		if (my < listTop() || my >= listBottom()) return -1;
		int i = (int) ((my - listTop() + scroll) / ROW);
		return i >= 0 && i < n ? i : -1;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		double mx = click.x(), my = click.y();
		int dw = 70, dx = bx() + (bw() - dw) / 2, dy = by() + bh() - 18;
		if (RenderUtil.inside(mx, my, dx, dy, dw, 14)) {
			onClose();
			return true;
		}
		List<Row> rows = rows();
		int idx = rowAt(my, rows.size());
		pressedName = idx >= 0 ? rows.get(idx).name() : null;
		pressed = true;
		moved = false;
		pressY = my;
		scrollStart = scroll;
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		if (!pressed) return false;
		double dy = click.y() - pressY;
		if (Math.abs(dy) > 4) moved = true;
		if (moved) scroll = Mth.clamp((float) (scrollStart - dy), 0f, maxScroll(rows().size()));
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		if (pressed && !moved && pressedName != null) {
			AntiVanishModule.toggleDangerous(pressedName);
			dirty = true;
		}
		pressed = false;
		pressedName = null;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		scroll = Mth.clamp(scroll - (float) verticalAmount * ROW, 0f, maxScroll(rows().size()));
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent input) {
		int cp = input.codepoint();
		if (cp >= 32 && cp != 127 && Character.isValidCodePoint(cp) && filter.length() < FILTER_MAX) {
			filter += new String(Character.toChars(cp));
			refilter();
			return true;
		}
		return super.charTyped(input);
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		int key = input.key();
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			// Esc limpa o filtro primeiro; com o filtro vazio, fecha a tela.
			if (!filter.isEmpty()) {
				filter = "";
				refilter();
			} else {
				onClose();
			}
			return true;
		}
		if (key == GLFW.GLFW_KEY_BACKSPACE && !filter.isEmpty()) {
			filter = filter.substring(0, filter.offsetByCodePoints(filter.length(), -1));
			refilter();
			return true;
		}
		return super.keyPressed(input);
	}
}
