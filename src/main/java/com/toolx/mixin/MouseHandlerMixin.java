package com.toolx.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.toolx.KeyBindsController;
import com.toolx.PieChartController;
import com.toolx.gui.ThinModeHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void toolx$handleBoundBackspaceMouse(long handle, MouseButtonInfo rawButtonInfo, int action, CallbackInfo info) {
		if (handle != 0L
			&& handle == this.minecraft.getWindow().handle()
			&& action == 1
			&& KeyBindsController.handleScreenBackspaceMouse(this.minecraft, rawButtonInfo)) {
			info.cancel();
		}
	}

	@Inject(method = "onButton", at = @At("TAIL"))
	private void toolx$handleModeMouse(long handle, MouseButtonInfo rawButtonInfo, int action, CallbackInfo info) {
		if (handle == 0L || handle != this.minecraft.getWindow().handle()) {
			return;
		}
		if (action == 0 && rawButtonInfo.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			ThinModeHud.endDrag();
			return;
		}
		if (action != 1) {
			return;
		}
		KeyBindsController.syncWindowsKeySuppression(this.minecraft);
		InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(rawButtonInfo.button());
		if (this.minecraft.options.keyDebugModifier.isDown()) {
			return;
		}
		if (!PieChartController.handleThinModeKey(this.minecraft, key)
			&& !PieChartController.handleBetterNavigationMouse(this.minecraft, key)) {
			KeyBindsController.handlePieZeroKey(this.minecraft, key);
		}
	}
}
