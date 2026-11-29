package com.toolx.mixin;

import com.toolx.gui.ThinModeHud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debugchart.AbstractDebugChart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractDebugChart.class)
public abstract class AbstractDebugChartMixin {
	@Unique
	private boolean toolx$clippedThinChart;

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void toolx$beginThinDebugChart(
		GuiGraphicsExtractor graphics,
		int left,
		int width,
		int bottom,
		CallbackInfo info
	) {
		this.toolx$clippedThinChart = ThinModeHud.beginThinDebugChartTransform(graphics, left, width, bottom);
	}

	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void toolx$endThinDebugChart(
		GuiGraphicsExtractor graphics,
		int left,
		int width,
		int bottom,
		CallbackInfo info
	) {
		if (this.toolx$clippedThinChart) {
			this.toolx$clippedThinChart = false;
			ThinModeHud.endThinF3Transform(graphics);
		}
	}
}
