package com.toolx.mixin;

import com.google.common.base.Strings;
import com.mojang.datafixers.util.Pair;
import com.toolx.ToolXConfig;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugColumn;
import net.minecraft.client.gui.components.debug.DebugCustomRenderer;
import net.minecraft.client.gui.components.debug.DebugGroupContents;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DebugGroupContents.class)
public abstract class DebugGroupContentsMixin {
	@Unique
	private static final int CLEAN_EDGE_MARGIN = 2;

	@Unique
	private static final int CLEAN_TEXT_COLOR = 0xFFE0E0E0;

	@Shadow
	@Final
	private List<String> lines;

	@Shadow
	@Final
	private List<Pair<String, Component>> facts;

	@Shadow
	@Final
	private List<DebugCustomRenderer> customRenderers;

	@Inject(method = "extract", at = @At("HEAD"), cancellable = true)
	private void toolx$extractCleanDebugGroup(
		GuiGraphicsExtractor graphics,
		int y,
		Font font,
		DebugColumn.Side side,
		int screenWidth,
		CallbackInfoReturnable<Rect2i> cir
	) {
		if (!ToolXConfig.get().cleanF3) {
			return;
		}

		boolean isLeft = side == DebugColumn.Side.LEFT;
		int maxWidth = 0;
		int curY = y;

		for (Pair<String, Component> fact : this.facts) {
			String prefix = fact.getFirst() + ": ";
			Component value = fact.getSecond();
			int prefixW = font.width(prefix);
			int rowW = prefixW + font.width(value);
			maxWidth = Math.max(maxWidth, rowW);
			int drawX = isLeft ? CLEAN_EDGE_MARGIN : screenWidth - CLEAN_EDGE_MARGIN - rowW;
			graphics.text(font, prefix, drawX, curY, CLEAN_TEXT_COLOR, true);
			graphics.text(font, value, drawX + prefixW, curY, CLEAN_TEXT_COLOR, true);
			curY += font.lineHeight;
		}

		if (!this.facts.isEmpty() && !this.lines.isEmpty()) {
			curY += 2;
		}

		for (String line : this.lines) {
			if (!Strings.isNullOrEmpty(line)) {
				int lineW = font.width(line);
				maxWidth = Math.max(maxWidth, lineW);
				int drawX = isLeft ? CLEAN_EDGE_MARGIN : screenWidth - CLEAN_EDGE_MARGIN - lineW;
				graphics.text(font, line, drawX, curY, CLEAN_TEXT_COLOR, true);
			}
			curY += font.lineHeight;
		}

		for (DebugCustomRenderer renderer : this.customRenderers) {
			int rw = renderer.width(maxWidth);
			maxWidth = Math.max(maxWidth, rw);
			int drawX = isLeft ? CLEAN_EDGE_MARGIN : screenWidth - CLEAN_EDGE_MARGIN - rw;
			renderer.extract(graphics, drawX, curY, side);
			curY += renderer.height();
		}

		int boxX = isLeft ? CLEAN_EDGE_MARGIN : screenWidth - CLEAN_EDGE_MARGIN - maxWidth;
		cir.setReturnValue(new Rect2i(boxX, y, maxWidth, Math.max(0, curY - y)));
	}
}
