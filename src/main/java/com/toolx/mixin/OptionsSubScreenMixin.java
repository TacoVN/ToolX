package com.toolx.mixin;

import com.toolx.ToolXConfig;
import com.toolx.gui.ToolXOptionsList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(OptionsSubScreen.class)
public abstract class OptionsSubScreenMixin {
	@Redirect(
		method = "addContents",
		at = @At(
			value = "NEW",
			target = "(Lnet/minecraft/client/Minecraft;ILnet/minecraft/client/gui/screens/options/OptionsSubScreen;)Lnet/minecraft/client/gui/components/OptionsList;"
		)
	)
	private OptionsList toolx$useCompactListForSimpleVideoSettings(
		Minecraft minecraft,
		int width,
		OptionsSubScreen screen
	) {
		ToolXConfig config = ToolXConfig.get();
		if (screen instanceof VideoSettingsScreen && config.vanillaVideoSettings && config.simpleVideoSettings) {
			return new ToolXOptionsList(minecraft, width, screen);
		}
		return new OptionsList(minecraft, width, screen);
	}
}
