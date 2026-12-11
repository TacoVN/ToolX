package com.toolx.mixin;

import java.util.function.Function;
import net.minecraft.client.OptionInstance;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OptionInstance.class)
public interface OptionInstanceAccessor<T> {
	@Accessor("caption")
	Component toolx$getCaption();

	@Accessor("toString")
	Function<T, Component> toolx$getToString();
}
