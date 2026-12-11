package com.toolx.mixin;

import com.toolx.PieChartController;
import com.toolx.gui.ThinModeHud;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Redirect(
		method = "createCullFrustum",
		at = @At(
			value = "INVOKE",
			target = "Lorg/joml/Matrix4f;perspective(FFFFZ)Lorg/joml/Matrix4f;",
			remap = false
		)
	)
	private Matrix4f toolx$narrowCullingForThinMode(
		Matrix4f instance,
		float fovy,
		float aspect,
		float zNear,
		float zFar,
		boolean zZeroToOne
	) {
		if (PieChartController.isThinCullingActive(this.minecraft)) {
			aspect = Math.min(aspect, ThinModeHud.THIN_ASPECT);
		}
		return instance.perspective(fovy, aspect, zNear, zFar, zZeroToOne);
	}
}
