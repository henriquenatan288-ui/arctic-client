package com.witch.mixin;

import com.witch.gui.ListStyle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Estilo das listas de mundos e de servidores (ver {@link ListStyle}). O mixin fica na lista base e cada gancho sai
 * na hora se a lista nao for uma dessas duas. Todos com require = 0: se algo mudar, a lista volta ao visual do jogo.
 */
@Mixin(AbstractSelectionList.class)
public abstract class ListStyleMixin {
	/** Quantos pushMatrix o renderItem desta chamada abriu (o RETURN fecha). */
	@org.spongepowered.asm.mixin.Unique
	private boolean witch$pushed;

	@Inject(method = "renderListBackground", at = @At("HEAD"), cancellable = true, require = 0)
	private void witch$bg(GuiGraphics g, CallbackInfo ci) {
		if (!ListStyle.applies(this)) return;
		ListStyle.backdrop(g, (AbstractSelectionList<?>) (Object) this);
		ci.cancel();
	}

	@Inject(method = "renderListSeparators", at = @At("HEAD"), cancellable = true, require = 0)
	private void witch$sep(GuiGraphics g, CallbackInfo ci) {
		if (!ListStyle.applies(this)) return;
		ListStyle.separators(g, (AbstractSelectionList<?>) (Object) this);
		ci.cancel();
	}

	/** O destaque do selecionado e o proprio cartao (desenhado em renderItem). */
	@Inject(method = "renderSelection", at = @At("HEAD"), cancellable = true, require = 0)
	private void witch$sel(GuiGraphics g, @Coerce Object e, int color, CallbackInfo ci) {
		if (ListStyle.applies(this)) ci.cancel();
	}

	@Inject(method = "renderItem", at = @At("HEAD"), require = 0)
	private void witch$itemHead(GuiGraphics g, int mx, int my, float delta, @Coerce Object e, CallbackInfo ci) {
		witch$pushed = false;
		if (!ListStyle.applies(this)) return;
		AbstractSelectionList<?> l = (AbstractSelectionList<?>) (Object) this;
		int i = l.children().indexOf(e);
		if (i < 0) return;
		int ex = l.getRowLeft(), ey = l.getRowTop(i), ew = l.getRowWidth(), eh = l.getRowBottom(i) - ey;
		float p = ListStyle.intro(this, i);
		boolean hov = mx >= ex && mx < ex + ew && my >= ey && my < ey + eh && my >= l.getY() && my < l.getBottom();
		float slide = (1f - p) * 26f;
		g.pose().pushMatrix();
		g.pose().translate(-slide, 0f);
		witch$pushed = true;
		ListStyle.card(g, e, ex, ey, ew, eh, hov, l.getSelected() == e, p);
		// o texto da linha (nome, MOTD, ping) nao pode sair do cartao
		g.enableScissor(ex, ey, ex + ew, ey + eh);
	}

	@Inject(method = "renderItem", at = @At("RETURN"), require = 0)
	private void witch$itemTail(GuiGraphics g, int mx, int my, float delta, @Coerce Object e, CallbackInfo ci) {
		if (!witch$pushed) return;
		witch$pushed = false;
		g.disableScissor();
		g.pose().popMatrix();
	}
}
