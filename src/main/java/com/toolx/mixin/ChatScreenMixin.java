package com.toolx.mixin;

import com.toolx.gui.StripTransition;
import com.toolx.gui.ThinModeHud;
import net.minecraft.client.gui.ActiveTextCollector;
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

	@Unique
	private boolean toolx$hasRawClick;

	@Unique
	private double toolx$rawClickX;

	@Unique
	private double toolx$rawClickY;

	protected ChatScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void toolx$onChatMouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		if (this.toolx$remappingClick) {
			return;
		}
		if (ThinModeHud.onChatMouseClicked(event.x(), event.y(), event.button())) {
			cir.setReturnValue(true);
			return;
		}
		double[] unprojected = StripTransition.unprojectStripChatPoint(this.minecraft, this.height, event.x(), event.y());
		if (unprojected != null) {
			this.toolx$remappingClick = true;
			this.toolx$hasRawClick = true;
			this.toolx$rawClickX = event.x();
			this.toolx$rawClickY = event.y();
			try {
				cir.setReturnValue(
					this.mouseClicked(new MouseButtonEvent(unprojected[0], unprojected[1], event.buttonInfo()), doubleClick)
				);
			} finally {
				this.toolx$hasRawClick = false;
				this.toolx$remappingClick = false;
			}
		}
	}

	@Redirect(
		method = "mouseClicked",
		at = @At(
			value = "NEW",
			target = "(Lnet/minecraft/client/gui/Font;II)Lnet/minecraft/client/gui/ActiveTextCollector$ClickableStyleFinder;"
		)
	)
	private ActiveTextCollector.ClickableStyleFinder toolx$unprojectLiftedChatClick(Font font, int mouseX, int mouseY) {
		if (this.toolx$hasRawClick && StripTransition.easedProgress() > 0.0005F) {
			double[] lifted = StripTransition.unprojectStripChatPoint(
				this.minecraft,
				this.height,
				this.toolx$rawClickX,
				this.toolx$rawClickY,
				this.toolx$computeChatLiftY()
			);
			if (lifted != null) {
				return new ActiveTextCollector.ClickableStyleFinder(
					font,
					(int) Math.round(lifted[0]),
					(int) Math.round(lifted[1])
				);
			}
		}
		return new ActiveTextCollector.ClickableStyleFinder(font, mouseX, mouseY);
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void toolx$fitChatInputToStrip(GuiGraphicsExtractor graphics, CallbackInfo info) {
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
			target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"
		)
	)
	private void toolx$confineFocusedChatToStrip(
		ChatComponent chat,
		GuiGraphicsExtractor graphics,
		Font font,
		int ticks,
		ChatComponent.DisplayMode displayMode,
		boolean changeCursorOnInsertions
	) {
		if (StripTransition.easedProgress() > 0.0005F) {
			float chatScale = StripTransition.computeStripChatScale(this.minecraft);
			float liftY = this.toolx$computeChatLiftY();
			boolean pushed = StripTransition.beginStripTransform(this.minecraft, graphics, 0.0F, 1.0F, chatScale, liftY);
			try {
				chat.extractRenderState(graphics, font, ticks, displayMode, changeCursorOnInsertions);
			} finally {
				if (pushed) {
					StripTransition.endStripTransform(graphics);
				}
			}
			return;
		}
		chat.extractRenderState(graphics, font, ticks, displayMode, changeCursorOnInsertions);
	}

	@Unique
	private float toolx$computeChatLiftY() {
		float chatScale = StripTransition.computeStripChatScale(this.minecraft);
		return StripTransition.computeStripReserveLiftY(this.minecraft, 40.0F * chatScale);
	}

	@Inject(
		method = "extractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
		)
	)
	private void toolx$beginScaledChatInput(GuiGraphicsExtractor graphics, CallbackInfo info) {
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
			target = "Lnet/minecraft/client/gui/components/CommandSuggestions;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
			shift = At.Shift.AFTER
		)
	)
	private void toolx$endScaledChatInput(GuiGraphicsExtractor graphics, CallbackInfo info) {
		if (this.toolx$scaledInputAndSuggestions) {
			this.toolx$scaledInputAndSuggestions = false;
			StripTransition.endStripTransform(graphics);
		}
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void toolx$onChatRender(GuiGraphicsExtractor graphics, CallbackInfo info) {
		ThinModeHud.onChatRender(graphics, graphics.mouseX(), graphics.mouseY());
	}

	@Inject(method = "removed", at = @At("HEAD"))
	private void toolx$onChatClosed(CallbackInfo info) {
		ThinModeHud.endDrag();
	}
}
