package com.toolx.mixin;

import com.toolx.ToolXConfig;
import java.util.function.Supplier;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = OptionsScreen.class, priority = 2000)
public abstract class OptionsScreenMixin extends Screen {
	@Shadow
	@Final
	private static Component VIDEO;

	@Shadow
	@Final
	private Options options;

	protected OptionsScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "openScreenButton", at = @At("HEAD"), cancellable = true)
	private void toolx$forceVanillaVideoSettings(
		Component message,
		Supplier<Screen> screenToScreen,
		CallbackInfoReturnable<Button> cir
	) {
		if (VIDEO.equals(message)) {
			cir.setReturnValue(Button.builder(message, button -> {
				Screen target = ToolXConfig.get().vanillaVideoSettings
					? new VideoSettingsScreen(this, this.minecraft, this.options)
					: screenToScreen.get();
				this.minecraft.gui.setScreen(target);
			}).build());
		}
	}
}
