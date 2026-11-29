package com.toolx.mixin;

import com.toolx.EyeMeasurementController;
import com.toolx.ToolXConfig;
import com.toolx.gui.ThinModeHud;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Unique
	private boolean toolx$clippedThinLines;

	@Unique
	private boolean toolx$clippedThinLightmap;

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void toolx$hideDebugOverlayDuringEyeMeasurement(GuiGraphicsExtractor graphics, CallbackInfo info) {
		this.toolx$clippedThinLightmap = false;
		if (EyeMeasurementController.isMeasuring()) {
			info.cancel();
		}
	}

	@Inject(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"
		)
	)
	private void toolx$beginThinLightmap(GuiGraphicsExtractor graphics, CallbackInfo info) {
		this.toolx$clippedThinLightmap = ThinModeHud.beginThinLightmapTransform(this.minecraft, graphics);
	}

	@Inject(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lcom/mojang/renderpearl/api/textures/GpuSampler;IIIIFFFF)V",
			shift = At.Shift.AFTER
		)
	)
	private void toolx$endThinLightmap(GuiGraphicsExtractor graphics, CallbackInfo info) {
		if (this.toolx$clippedThinLightmap) {
			this.toolx$clippedThinLightmap = false;
			ThinModeHud.endThinF3Transform(graphics);
		}
	}

	@Redirect(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntryList;isOverlayVisible()Z"
		)
	)
	private boolean toolx$controlF3DebugChartHint(DebugScreenEntryList entries) {
		if (!ToolXConfig.get().f3DebugChart) {
			return false;
		}
		return entries.isOverlayVisible();
	}

	@Inject(method = "extractLines", at = @At("HEAD"))
	private void toolx$beginThinDebugLines(
		GuiGraphicsExtractor graphics,
		List<String> lines,
		boolean isLeft,
		int screenWidth,
		CallbackInfo info
	) {
		this.toolx$clippedThinLines = ThinModeHud.beginThinF3Transform(this.minecraft, graphics, isLeft, screenWidth);
	}

	@Inject(method = "extractLines", at = @At("RETURN"))
	private void toolx$endThinDebugLines(
		GuiGraphicsExtractor graphics,
		List<String> lines,
		boolean isLeft,
		int screenWidth,
		CallbackInfo info
	) {
		if (this.toolx$clippedThinLines) {
			this.toolx$clippedThinLines = false;
			ThinModeHud.endThinF3Transform(graphics);
		}
	}
}
