package com.toolx.mixin;

import com.toolx.KeyBindsController;
import com.toolx.PieChartController;
import com.toolx.ToolXConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Gui.class, priority = 2000)
public abstract class GuiMixin {
	@Unique
	private static final Component VIDEO_SETTINGS_TITLE = Component.translatable("options.videoTitle");

	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	private @Nullable Screen screen;

	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private @Nullable Screen toolx$enforceVanillaVideoSettings(@Nullable Screen requested) {
		if (ToolXConfig.get().vanillaVideoSettings
			&& this.screen instanceof OptionsScreen
			&& requested != null
			&& !(requested instanceof VideoSettingsScreen)
			&& VIDEO_SETTINGS_TITLE.equals(requested.getTitle())) {
			return new VideoSettingsScreen(this.screen, this.minecraft, this.minecraft.options);
		}
		return requested;
	}

	@Inject(method = "setScreen", at = @At("TAIL"))
	private void toolx$onScreenChanged(Screen requested, CallbackInfo info) {
		PieChartController.onScreenChanged(this.minecraft, this.screen);
		KeyBindsController.syncWindowsKeySuppression(this.minecraft);
	}
}
