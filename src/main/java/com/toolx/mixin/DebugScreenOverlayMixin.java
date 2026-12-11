package com.toolx.mixin;

import com.toolx.ToolXConfig;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayMixin {
	@Redirect(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntryList;isOverlayVisible()Z"
		)
	)
	private boolean toolx$hideF3DebugChartHintInCleanF3(DebugScreenEntryList entries) {
		if (ToolXConfig.get().cleanF3) {
			return false;
		}
		return entries.isOverlayVisible();
	}
}
