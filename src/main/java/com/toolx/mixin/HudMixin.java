package com.toolx.mixin;

import com.toolx.EyeMeasurementController;
import com.toolx.PieChartController;
import com.toolx.gui.EyeMeasurementHud;
import com.toolx.gui.StripTransition;
import com.toolx.gui.ThinModeHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.SubtitleOverlay;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	@Final
	private SubtitleOverlay subtitleOverlay;

	@Shadow
	private @Nullable Runnable deferredSubtitles;

	@Unique
	private boolean toolx$scaledHotbar;

	@Unique
	private boolean toolx$stripTransformed;

	@Inject(method = "extractSubtitleOverlay", at = @At("HEAD"), cancellable = true)
	private void toolx$confineSubtitlesToStrip(
		GuiGraphicsExtractor graphics,
		boolean deferRendering,
		CallbackInfo info
	) {
		if (!StripTransition.isStripModeActive(this.minecraft) && StripTransition.easedProgress() <= 0.0005F) {
			return;
		}
		if (EyeMeasurementController.isMeasuring()) {
			this.deferredSubtitles = null;
			info.cancel();
			return;
		}
		if (deferRendering) {
			this.deferredSubtitles = () -> this.toolx$extractSubtitlesInStrip(graphics);
		} else {
			this.deferredSubtitles = null;
			this.toolx$extractSubtitlesInStrip(graphics);
		}
		info.cancel();
	}

	@Unique
	private void toolx$extractSubtitlesInStrip(GuiGraphicsExtractor graphics) {
		float scale = StripTransition.computeStripHudTextScale(this.minecraft);
		float liftY = StripTransition.computeStripReserveLiftY(this.minecraft, 35.0F * scale);
		boolean pushed = StripTransition.beginStripTransform(this.minecraft, graphics, 1.0F, 1.0F, scale, liftY);
		try {
			this.subtitleOverlay.extractRenderState(graphics);
		} finally {
			if (pushed) {
				StripTransition.endStripTransform(graphics);
			}
		}
	}

	@Inject(method = "extractChat", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripChat(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		float chatScale = StripTransition.computeStripChatScale(this.minecraft);
		float liftY = StripTransition.computeStripReserveLiftY(this.minecraft, 40.0F * chatScale);
		this.toolx$stripTransformed = StripTransition.beginStripTransform(this.minecraft, graphics, 0.0F, 1.0F, chatScale, liftY);
	}

	@Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripEffects(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		this.toolx$stripTransformed = StripTransition.beginStripTransform(
			this.minecraft,
			graphics,
			1.0F,
			0.0F,
			StripTransition.computeStripHudTextScale(this.minecraft),
			0.0F
		);
	}

	@Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripScoreboard(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		this.toolx$stripTransformed = StripTransition.beginStripTransform(
			this.minecraft,
			graphics,
			1.0F,
			0.5F,
			StripTransition.computeStripHudTextScale(this.minecraft),
			0.0F
		);
	}

	@Inject(method = "extractOverlayMessage", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripOverlayMessage(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		float scale = StripTransition.computeStripHudTextScale(this.minecraft);
		float liftY = StripTransition.computeStripReserveLiftY(this.minecraft, 68.0F * scale);
		this.toolx$stripTransformed = StripTransition.beginStripTransform(
			this.minecraft,
			graphics,
			0.5F,
			1.0F,
			scale,
			liftY
		);
	}

	@Inject(method = "extractTitle", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripTitle(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		this.toolx$stripTransformed = StripTransition.beginStripTransform(
			this.minecraft,
			graphics,
			0.5F,
			0.5F,
			StripTransition.computeStripHudTextScale(this.minecraft),
			0.0F
		);
	}

	@Inject(method = "extractBossOverlay", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripBossOverlay(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		float stripW = StripTransition.stripWidthGui(this.minecraft);
		float textScale = StripTransition.computeStripHudTextScale(this.minecraft);
		float scale = stripW > 0.0F ? Math.min(textScale, Math.clamp(stripW / 190.0F, 0.35F, 1.0F)) : textScale;
		this.toolx$stripTransformed = StripTransition.beginStripTransform(
			this.minecraft,
			graphics,
			0.5F,
			0.0F,
			scale,
			0.0F
		);
	}

	@Inject(method = "extractTabList", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripTabList(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		this.toolx$stripTransformed = StripTransition.beginStripTransform(
			this.minecraft,
			graphics,
			0.5F,
			0.0F,
			StripTransition.computeStripHudTextScale(this.minecraft),
			0.0F
		);
	}

	@Inject(method = "extractDemoOverlay", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripDemoOverlay(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		this.toolx$stripTransformed = StripTransition.beginStripTransform(
			this.minecraft,
			graphics,
			1.0F,
			0.0F,
			StripTransition.computeStripHudTextScale(this.minecraft),
			0.0F
		);
	}

	@Inject(method = "extractSavingIndicator", at = @At("HEAD"), cancellable = true)
	private void toolx$beginStripSavingIndicator(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (EyeMeasurementController.isMeasuring()) {
			this.toolx$stripTransformed = false;
			info.cancel();
			return;
		}
		float scale = StripTransition.computeStripHudTextScale(this.minecraft);
		float liftY = StripTransition.computeStripReserveLiftY(this.minecraft, 16.0F * scale);
		this.toolx$stripTransformed = StripTransition.beginStripTransform(this.minecraft, graphics, 1.0F, 1.0F, scale, liftY);
	}

	@Inject(
		method = {
			"extractChat",
			"extractEffects",
			"extractScoreboardSidebar",
			"extractOverlayMessage",
			"extractTitle",
			"extractBossOverlay",
			"extractTabList",
			"extractDemoOverlay",
			"extractSavingIndicator"
		},
		at = @At("RETURN")
	)
	private void toolx$endStripElement(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (this.toolx$stripTransformed) {
			this.toolx$stripTransformed = false;
			StripTransition.endStripTransform(graphics);
		}
	}

	@Inject(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/Hud;extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"
		)
	)
	private void toolx$renderModeOverlays(
		GuiGraphicsExtractor graphics,
		DeltaTracker deltaTracker,
		CallbackInfo info
	) {
		StripTransition.extractSidebars(this.minecraft, graphics);
	}

	@Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
	private void toolx$hideVanillaCrosshairDuringMeasure(
		GuiGraphicsExtractor graphics,
		DeltaTracker deltaTracker,
		CallbackInfo info
	) {
		if (EyeMeasurementController.isMeasuring()) {
			info.cancel();
		}
	}

	@Inject(method = "extractHotbarAndDecorations", at = @At("HEAD"), cancellable = true)
	private void toolx$fitHotbarInCenterStrip(
		GuiGraphicsExtractor graphics,
		DeltaTracker deltaTracker,
		CallbackInfo info
	) {
		this.toolx$scaledHotbar = false;
		if (EyeMeasurementController.isMeasuring()) {
			info.cancel();
			return;
		}
		float scale = this.toolx$computeStripHotbarScale();
		if (scale < 0.999F) {
			float cx = graphics.guiWidth() * 0.5F;
			float bottom = (float) graphics.guiHeight();
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, bottom);
			graphics.pose().scale(scale, scale);
			graphics.pose().translate(-cx, -bottom);
			this.toolx$scaledHotbar = true;
		}
	}

	@Inject(method = "extractHotbarAndDecorations", at = @At("RETURN"))
	private void toolx$restoreHotbarTransform(
		GuiGraphicsExtractor graphics,
		DeltaTracker deltaTracker,
		CallbackInfo info
	) {
		if (this.toolx$scaledHotbar) {
			this.toolx$scaledHotbar = false;
			graphics.pose().popMatrix();
		}
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void toolx$renderToolxHud(
		GuiGraphicsExtractor graphics,
		DeltaTracker deltaTracker,
		CallbackInfo info
	) {
		if (this.minecraft.gui != null
			&& this.minecraft.gui.hud != null
			&& this.minecraft.gui.hud.isHidden()) {
			StripTransition.snapOff();
			PieChartController.syncThinCulling(this.minecraft);
		}
		ThinModeHud.extractCounters(this.minecraft, graphics);
		EyeMeasurementHud.extractRenderState(this.minecraft, graphics);
	}

	@Unique
	private float toolx$computeStripHotbarScale() {
		return ThinModeHud.computeStripHotbarScale(this.minecraft, StripTransition.easedProgress());
	}
}
