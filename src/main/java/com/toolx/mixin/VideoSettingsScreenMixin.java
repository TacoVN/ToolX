package com.toolx.mixin;

import com.mojang.blaze3d.platform.Monitor;
import com.toolx.ToolXConfig;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VideoSettingsScreen.class)
public abstract class VideoSettingsScreenMixin extends OptionsSubScreen {
	@Shadow
	@Final
	private static Component DISPLAY_HEADER;

	@Shadow
	@Final
	private static Component QUALITY_HEADER;

	@Shadow
	private @Nullable Monitor fullscreenModeMonitor;

	protected VideoSettingsScreenMixin(Screen lastScreen, Options options, Component title) {
		super(lastScreen, options, title);
	}

	@Inject(method = "addOptions", at = @At("HEAD"), cancellable = true)
	private void toolx$applySimpleVideoSettings(CallbackInfo info) {
		ToolXConfig config = ToolXConfig.get();
		if (!config.vanillaVideoSettings || !config.simpleVideoSettings) {
			return;
		}
		this.fullscreenModeMonitor = this.minecraft.getWindow().findBestMonitor();
		this.list.addHeader(DISPLAY_HEADER);
		this.list.addSmall(
			this.options.framerateLimit(),
			this.options.gamma(),
			this.options.guiScale()
		);
		this.list.addHeader(QUALITY_HEADER);
		this.list.addSmall(
			this.options.renderDistance(),
			this.options.simulationDistance(),
			this.options.entityDistanceScaling(),
			this.options.particles()
		);
		info.cancel();
	}
}
