package com.toolx.mixin;

import com.toolx.KeyBindsController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "close", at = @At("HEAD"))
	private void toolx$releaseWindowsKeySuppressionOnClose(CallbackInfo info) {
		KeyBindsController.releaseWindowsKeySuppression(this.minecraft);
	}
}
