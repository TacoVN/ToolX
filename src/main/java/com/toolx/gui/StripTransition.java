package com.toolx.gui;

import com.mojang.blaze3d.platform.Window;
import com.toolx.PieChartController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

public final class StripTransition {
	private static final double DURATION_MS = 300.0;
	private static final int SIDEBAR_COLOR = 0xFF000000;

	private enum StripMode {
		NONE,
		THIN,
		EYE
	}

	private static float progress;
	private static long lastFrameNanos;
	private static StripMode lastMode = StripMode.NONE;

	private StripTransition() {
	}

	public static void snapOff() {
		progress = 0.0F;
		lastFrameNanos = 0L;
		lastMode = StripMode.NONE;
	}

	public static boolean isSettled() {
		return progress >= 0.999F;
	}

	public static boolean isStripModeActive(@Nullable Minecraft minecraft) {
		return ThinModeHud.shouldRenderThinLayout(minecraft)
			|| EyeMeasurementHud.shouldRenderMeasureLayout(minecraft);
	}

	public static boolean isThinVisualActive(@Nullable Minecraft minecraft) {
		return ThinModeHud.shouldRenderThinLayout(minecraft)
			|| (lastMode == StripMode.THIN
				&& easedProgress() > 0.0005F
				&& !EyeMeasurementHud.shouldRenderMeasureLayout(minecraft));
	}

	public static boolean isEyeVisualActive(@Nullable Minecraft minecraft) {
		return EyeMeasurementHud.shouldRenderMeasureLayout(minecraft)
			|| (lastMode == StripMode.EYE
				&& easedProgress() > 0.0005F
				&& !ThinModeHud.shouldRenderThinLayout(minecraft));
	}

	public static void update(@Nullable Minecraft minecraft) {
		if (minecraft == null
			|| minecraft.level == null
			|| minecraft.player == null
			|| minecraft.getWindow() == null
			|| minecraft.gui == null) {
			snapOff();
			PieChartController.syncThinCulling(minecraft);
			return;
		}

		Screen screen = minecraft.gui.screen();
		boolean blockedByScreen = screen != null
			&& !(screen instanceof ChatScreen)
			&& !(screen instanceof PauseScreen pause && !pause.showsPauseMenu());
		boolean hiddenHud = minecraft.gui.hud != null && minecraft.gui.hud.isHidden();
		if (blockedByScreen || hiddenHud) {
			snapOff();
			PieChartController.syncThinCulling(minecraft);
			return;
		}

		boolean thinActive = ThinModeHud.shouldRenderThinLayout(minecraft);
		boolean eyeActive = EyeMeasurementHud.shouldRenderMeasureLayout(minecraft);
		if (thinActive) {
			lastMode = StripMode.THIN;
		} else if (eyeActive) {
			lastMode = StripMode.EYE;
		}

		boolean targetActive = thinActive || eyeActive;
		long now = System.nanoTime();
		if (lastFrameNanos == 0L) {
			lastFrameNanos = now;
		}
		double dtMs = Math.clamp((now - lastFrameNanos) / 1_000_000.0, 0.0, 50.0);
		lastFrameNanos = now;

		float step = (float) (dtMs / DURATION_MS);
		if (targetActive) {
			progress = Math.min(1.0F, progress + step);
		} else {
			progress = Math.max(0.0F, progress - step);
			if (progress <= 0.0005F) {
				lastMode = StripMode.NONE;
			}
		}
		PieChartController.syncThinCulling(minecraft);
	}

	public static float easedProgress() {
		float t = Math.clamp(progress, 0.0F, 1.0F);
		if (t < 0.5F) {
			return 4.0F * t * t * t;
		}
		return 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0) * 0.5F;
	}

	public static float horizontalSlideOffset(int boxX, int boxW, int screenW) {
		float inv = 1.0F - easedProgress();
		if (inv <= 0.0005F) {
			return 0.0F;
		}
		if (boxX + boxW * 0.5F < screenW * 0.5F) {
			return -(boxX + boxW + 8.0F) * inv;
		}
		return (screenW - boxX + 8.0F) * inv;
	}

	public static void extractSidebars(@Nullable Minecraft minecraft, GuiGraphicsExtractor graphics) {
		update(minecraft);
		float eased = easedProgress();
		if (eased <= 0.0005F || minecraft == null || minecraft.getWindow() == null) {
			return;
		}

		Window window = minecraft.getWindow();
		int guiScale = Math.max(1, window.getGuiScale());
		float invScale = 1.0F / (float) guiScale;
		int physW = window.getWidth();
		int physH = window.getHeight();
		int physThinW = Math.round(physH * ThinModeHud.THIN_ASPECT);
		if (physW <= 0 || physH <= 0 || physThinW >= physW) {
			return;
		}

		int fullLeftW = Math.max(0, (physW - physThinW) / 2);
		int fullRightW = Math.max(0, physW - (fullLeftW + physThinW));
		int curLeftW = Math.round(fullLeftW * eased);
		int curRightX = physW - Math.round(fullRightW * eased);

		graphics.pose().pushMatrix();
		try {
			if (guiScale != 1) {
				graphics.pose().scale(invScale, invScale);
			}
			if (curLeftW > 0) {
				graphics.fill(0, 0, curLeftW, physH, SIDEBAR_COLOR);
			}
			if (curRightX < physW) {
				graphics.fill(curRightX, 0, physW, physH, SIDEBAR_COLOR);
			}
		} finally {
			graphics.pose().popMatrix();
		}
		graphics.nextStratum();
	}

	public static float stripWidthGui(@Nullable Minecraft minecraft) {
		if (minecraft == null || minecraft.getWindow() == null || minecraft.getWindow().getHeight() <= 0) {
			return 0.0F;
		}
		Window window = minecraft.getWindow();
		return Math.round(window.getHeight() * ThinModeHud.THIN_ASPECT) / (float) Math.max(1, window.getGuiScale());
	}

	public static float computeStripChatScale(@Nullable Minecraft minecraft) {
		if (minecraft == null || minecraft.options == null) {
			return 1.0F;
		}
		float stripW = stripWidthGui(minecraft);
		float chatW = Math.max(160.0F, (float) ChatComponent.getWidth(minecraft.options.chatWidth().get()));
		return stripW > 0.0F ? Math.clamp(stripW / chatW, 0.35F, 1.0F) : 1.0F;
	}

	public static float computeStripReserveLiftY(@Nullable Minecraft minecraft, float vanillaBottomGapGui) {
		float hotbarScale = ThinModeHud.computeStripHotbarScale(minecraft, 1.0F);
		float hotbarClearance = 46.0F * hotbarScale + 4.0F;
		return Math.min(0.0F, vanillaBottomGapGui - Math.max(hotbarClearance, vanillaBottomGapGui));
	}

	public static float computeStripHudTextScale(@Nullable Minecraft minecraft) {
		float stripW = stripWidthGui(minecraft);
		float hotbarScale = ThinModeHud.computeStripHotbarScale(minecraft, 1.0F);
		return stripW > 0.0F ? Math.min(hotbarScale, Math.clamp(stripW / 240.0F, 0.35F, 1.0F)) : hotbarScale;
	}

	public static double @Nullable [] unprojectStripChatPoint(
		@Nullable Minecraft minecraft,
		int guiHeight,
		double mouseX,
		double mouseY
	) {
		return unprojectStripChatPoint(minecraft, guiHeight, mouseX, mouseY, 0.0F);
	}

	public static double @Nullable [] unprojectStripChatPoint(
		@Nullable Minecraft minecraft,
		int guiHeight,
		double mouseX,
		double mouseY,
		float yOffsetGui
	) {
		float eased = easedProgress();
		if (eased <= 0.0005F || minecraft == null || minecraft.getWindow() == null) {
			return null;
		}
		Window window = minecraft.getWindow();
		int physW = window.getWidth();
		int physH = window.getHeight();
		int physThinW = Math.round(physH * ThinModeHud.THIN_ASPECT);
		if (physW <= 0 || physH <= 0 || physThinW >= physW) {
			return null;
		}
		int guiScale = Math.max(1, window.getGuiScale());
		float stripLeftGui = ((physW - physThinW) * 0.5F) / (float) guiScale;
		float curX = stripLeftGui * eased;
		float curY = guiHeight + yOffsetGui * eased;
		float chatScale = Math.clamp(computeStripChatScale(minecraft), 0.25F, 1.0F);
		float curScale = 1.0F + (chatScale - 1.0F) * eased;
		if (curScale <= 0.001F) {
			return null;
		}
		double logicalX = (mouseX - curX) / curScale;
		double logicalY = guiHeight + (mouseY - curY) / curScale;
		return new double[]{logicalX, logicalY};
	}

	public static boolean beginStripTransform(
		@Nullable Minecraft minecraft,
		GuiGraphicsExtractor graphics,
		float anchorX,
		float anchorY,
		float targetScale,
		float yOffsetGui
	) {
		float eased = easedProgress();
		if (eased <= 0.0005F || minecraft == null || minecraft.getWindow() == null) {
			return false;
		}
		Window window = minecraft.getWindow();
		int physW = window.getWidth();
		int physH = window.getHeight();
		int physThinW = Math.round(physH * ThinModeHud.THIN_ASPECT);
		if (physW <= 0 || physH <= 0 || physThinW >= physW) {
			return false;
		}

		int guiScale = Math.max(1, window.getGuiScale());
		float guiW = (float) graphics.guiWidth();
		float guiH = (float) graphics.guiHeight();
		float stripLeftGui = ((physW - physThinW) * 0.5F) / (float) guiScale;
		float stripWGui = (float) physThinW / (float) guiScale;
		float stripRightGui = stripLeftGui + stripWGui;

		int scissorL = Math.round(stripLeftGui * eased);
		int scissorR = Math.max(scissorL, Math.round(guiW - (guiW - stripRightGui) * eased));
		float origX = guiW * anchorX;
		float origY = guiH * anchorY;
		float targetX = stripLeftGui + stripWGui * anchorX;
		float curX = origX + (targetX - origX) * eased;
		float curY = origY + yOffsetGui * eased;
		float clampedTarget = Math.clamp(targetScale, 0.25F, 1.0F);
		float curScale = 1.0F + (clampedTarget - 1.0F) * eased;

		graphics.enableScissor(scissorL, 0, scissorR, graphics.guiHeight());
		graphics.pose().pushMatrix();
		graphics.pose().translate(curX, curY);
		if (curScale < 0.999F) {
			graphics.pose().scale(curScale, curScale);
		}
		graphics.pose().translate(-origX, -origY);
		return true;
	}

	public static void endStripTransform(GuiGraphicsExtractor graphics) {
		graphics.pose().popMatrix();
		graphics.disableScissor();
	}
}
