package com.toolx.mixin;

import com.toolx.KeyBindsController;
import com.toolx.PieChartController;
import com.toolx.ToolXConfig;
import com.toolx.gui.ThinModeHud;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debugchart.ProfilerPieChart;
import net.minecraft.util.profiling.ProfileResults;
import net.minecraft.util.profiling.ResultField;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ProfilerPieChart.class)
public abstract class ProfilerPieChartMixin {
	@Unique
	private boolean toolx$pushedThinPie;

	@Unique
	private int toolx$debugWidth;

	@Unique
	private int toolx$debugHeight;

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void toolx$prepareThinPieRender(GuiGraphicsExtractor graphics, int width, int height, CallbackInfo info) {
		this.toolx$pushedThinPie = false;
		this.toolx$debugWidth = width;
		this.toolx$debugHeight = height;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getDebugOverlay() == null || !mc.getDebugOverlay().showProfilerChart()) {
			info.cancel();
			return;
		}
	}

	@Redirect(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/util/profiling/ProfileResults;getTimes(Ljava/lang/String;)Ljava/util/List;"
		)
	)
	private List<ResultField> toolx$fallbackInvalidPieDirectory(ProfileResults results, String path) {
		List<ResultField> times = results.getTimes(path);
		if (times.size() > 1 || path == null || "root".equals(path)) {
			return times;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.isPaused() || results.getNanoDuration() < 100_000_000L) {
			return times;
		}
		String candidate = path;
		while (true) {
			int sep = candidate.lastIndexOf(ProfileResults.PATH_SEPARATOR);
			if (sep < 0) {
				candidate = "root";
				break;
			}
			candidate = candidate.substring(0, sep);
			if ("root".equals(candidate)) {
				break;
			}
			List<ResultField> parentTimes = results.getTimes(candidate);
			if (parentTimes.size() > 1) {
				((ProfilerPieChartAccessor) this).toolx$setProfilerTreePath(candidate);
				return parentTimes;
			}
		}
		((ProfilerPieChartAccessor) this).toolx$setProfilerTreePath(candidate);
		return results.getTimes(candidate);
	}

	@Redirect(
		method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V")
	)
	private void toolx$repositionAndScalePie(
		GuiGraphicsExtractor graphics,
		int x0,
		int y0,
		int x1,
		int y1,
		int color
	) {
		this.toolx$pushedThinPie = ThinModeHud.beginThinPieTransform(
			graphics,
			x0,
			y0,
			x1 - x0,
			y1 - y0,
			this.toolx$debugWidth,
			this.toolx$debugHeight
		);
		if (!ToolXConfig.get().cleanF3) {
			graphics.fill(x0, y0, x1, y1, color);
		}
	}

	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void toolx$finishThinPieRender(GuiGraphicsExtractor graphics, int width, int height, CallbackInfo info) {
		if (this.toolx$pushedThinPie) {
			this.toolx$pushedThinPie = false;
			ThinModeHud.endThinPieTransform(graphics);
		}
	}

	@Inject(method = "profilerPieChartKeyPress", at = @At("HEAD"), cancellable = true)
	private void toolx$lockPieChartNavigation(int key, CallbackInfo info) {
		if (PieChartController.isDispatchingBetterNavigation() || KeyBindsController.isDispatchingPieZero()) {
			return;
		}
		if (!KeyBindsController.allowVanillaPieChartKey(key) || PieChartController.isBoundToDigit(key)) {
			info.cancel();
		}
	}
}
