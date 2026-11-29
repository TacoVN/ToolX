package com.toolx.mixin;

import com.toolx.EyeMeasurementController;
import com.toolx.gui.StripTransition;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
	@Shadow
	@Final
	private boolean showPauseMenu;

	protected PauseScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void toolx$hideGamePausedLabelInStripModes(
		GuiGraphicsExtractor graphics,
		int mouseX,
		int mouseY,
		float a,
		CallbackInfo info
	) {
		if (!this.showPauseMenu
			&& (EyeMeasurementController.isMeasuring()
				|| StripTransition.isStripModeActive(this.minecraft)
				|| StripTransition.easedProgress() > 0.0005F)) {
			info.cancel();
		}
	}
}
