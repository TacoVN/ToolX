package com.toolx.mixin;

import com.toolx.gui.ThinModeHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugColumn;
import net.minecraft.client.gui.components.debug.DebugGroupContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugColumn.class)
public abstract class DebugColumnMixin {
	@Shadow
	@Final
	private DebugColumn.Side side;

	@Unique
	private boolean toolx$clippedThinGroup;

	@Inject(method = "add", at = @At("HEAD"))
	private void toolx$beginThinDebugColumn(
		DebugGroupContents contents,
		GuiGraphicsExtractor graphics,
		Font font,
		int screenWidth,
		CallbackInfo info
	) {
		this.toolx$clippedThinGroup = ThinModeHud.beginThinF3Transform(
			Minecraft.getInstance(),
			graphics,
			this.side == DebugColumn.Side.LEFT,
			screenWidth
		);
	}

	@Inject(method = "add", at = @At("RETURN"))
	private void toolx$endThinDebugColumn(
		DebugGroupContents contents,
		GuiGraphicsExtractor graphics,
		Font font,
		int screenWidth,
		CallbackInfo info
	) {
		if (this.toolx$clippedThinGroup) {
			this.toolx$clippedThinGroup = false;
			ThinModeHud.endThinF3Transform(graphics);
		}
	}
}
