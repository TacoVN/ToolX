package com.toolx.mixin;

import com.toolx.EyeMeasurementController;
import com.toolx.gui.EyeMeasurementHud;
import com.toolx.gui.StripTransition;
import com.toolx.gui.ThinModeHud;
import com.toolx.gui.TimerHud;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
	@Shadow
	protected EditBox input;

	@Unique
	private boolean toolx$scaledInputAndSuggestions;

	@Unique
	private boolean toolx$remappingClick;

	protected ChatScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void toolx$onChatMouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		if (this.toolx$remappingClick) {
			return;
		}
		if (ThinModeHud.onChatMouseClicked(event.x(), event.y(), event.button())
			|| EyeMeasurementHud.onChatMouseClicked(event.x(), event.y(), event.button())
			|| TimerHud.onChatMouseClicked(event.x(), event.y(), event.button())) {
			cir.setReturnValue(true);
			return;
		}
		double[] unprojected = StripTransition.unprojectStripChatPoint(this.minecraft, this.height, event.x(), event.y());
		if (unprojected != null) {
			this.toolx$remappingClick = true;
			try {
				cir.setReturnValue(
					this.mouseClicked(new MouseButtonEvent(unprojected[0], unprojected[1], event.buttonInfo()), doubleClick)
				);
			} finally {
				this.toolx$remappingClick = false;
			}
		}
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void toolx$fitChatInputToStrip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo info) {
		if (this.input == null) {
			return;
		}
		if (StripTransition.easedProgress() > 0.0005F) {
			float stripW = StripTransition.stripWidthGui(this.minecraft);
			float chatScale = StripTransition.computeStripChatScale(this.minecraft);
			int logicalBarW = stripW > 0.0F ? Math.max(20, Math.round(stripW / chatScale)) : this.width;
			this.input.setX(4);
			this.input.setWidth(Math.max(20, logicalBarW - 8));
		} else {
			this.input.setX(4);
			this.input.setWidth(Math.max(20, this.width - 4));
		}
	}

	@Redirect(
		method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V")
	)
	private void toolx$fitChatBarBackgroundToStrip(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int color) {
		if (StripTransition.easedProgress() > 0.0005F) {
			float stripW = StripTransition.stripWidthGui(this.minecraft);
			float chatScale = StripTransition.computeStripChatScale(this.minecraft);
			int logicalBarW = stripW > 0.0F ? Math.max(20, Math.round(stripW / chatScale)) : this.width;
			boolean pushed = StripTransition.beginStripTransform(this.minecraft, graphics, 0.0F, 1.0F, chatScale, 0.0F);
			try {
				graphics.fill(2, y0, logicalBarW - 2, y1, color);
			} finally {
				if (pushed) {
					StripTransition.endStripTransform(graphics);
				}
			}
			return;
		}
		graphics.fill(x0, y0, x1, y1, color);
	}

	@Redirect(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"
		)
	)
	private void toolx$confineFocusedChatToStrip(
		ChatComponent chat,
		GuiGraphicsExtractor graphics,
		Font font,
		int ticks,
		int mouseX,
		int mouseY,
		ChatComponent.DisplayMode displayMode,
		boolean changeCursorOnInsertions
	) {
		if (StripTransition.easedProgress() > 0.0005F) {
			float chatScale = StripTransition.computeStripChatScale(this.minecraft);
			float liftY = EyeMeasurementController.isMeasuring()
				? Math.min(0.0F, 40.0F * chatScale - 18.0F)
				: StripTransition.computeStripReserveLiftY(this.minecraft, 40.0F * chatScale);
			double[] unprojected = StripTransition.unprojectStripChatPoint(this.minecraft, this.height, mouseX, mouseY, liftY);
			int chatMouseX = unprojected != null ? (int) Math.round(unprojected[0]) : mouseX;
			int chatMouseY = unprojected != null ? (int) Math.round(unprojected[1]) : mouseY;
			boolean pushed = StripTransition.beginStripTransform(this.minecraft, graphics, 0.0F, 1.0F, chatScale, liftY);
			try {
				chat.extractRenderState(graphics, font, ticks, chatMouseX, chatMouseY, displayMode, changeCursorOnInsertions);
			} finally {
				if (pushed) {
					StripTransition.endStripTransform(graphics);
				}
			}
			return;
		}
		chat.extractRenderState(graphics, font, ticks, mouseX, mouseY, displayMode, changeCursorOnInsertions);
	}

	@Inject(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"
		)
	)
	private void toolx$beginScaledChatInput(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo info) {
		if (StripTransition.easedProgress() > 0.0005F) {
			float chatScale = StripTransition.computeStripChatScale(this.minecraft);
			this.toolx$scaledInputAndSuggestions = StripTransition.beginStripTransform(
				this.minecraft,
				graphics,
				0.0F,
				1.0F,
				chatScale,
				0.0F
			);
		} else {
			this.toolx$scaledInputAndSuggestions = false;
		}
	}

	@Inject(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/CommandSuggestions;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V",
			shift = At.Shift.AFTER
		)
	)
	private void toolx$endScaledChatInput(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo info) {
		if (this.toolx$scaledInputAndSuggestions) {
			this.toolx$scaledInputAndSuggestions = false;
			StripTransition.endStripTransform(graphics);
		}
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void toolx$onChatRender(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo info) {
		ThinModeHud.onChatRender(graphics, mouseX, mouseY);
		EyeMeasurementHud.onChatRender(graphics, mouseX, mouseY);
		TimerHud.onChatRender(mouseX, mouseY);
	}

	@Inject(method = "removed", at = @At("HEAD"))
	private void toolx$onChatClosed(CallbackInfo info) {
		ThinModeHud.endDrag();
		EyeMeasurementHud.endDrag();
		TimerHud.endDrag();
	}
}
