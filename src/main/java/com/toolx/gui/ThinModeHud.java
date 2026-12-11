package com.toolx.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.toolx.PieChartController;
import com.toolx.ToolXConfig;
import com.toolx.mixin.ProfilerPieChartAccessor;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugCustomRenderer;
import net.minecraft.client.gui.components.debug.DebugFact;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.profiling.ProfileResults;
import net.minecraft.util.profiling.ResultField;
import org.jspecify.annotations.Nullable;

public final class ThinModeHud {
	public static final float THIN_ASPECT = 340.0F / 1080.0F;
	public static final double LEFT_STRIP_SNAP = -1.0;
	public static final double RIGHT_STRIP_SNAP = -2.0;

	private static final int TEXT_COLOR = 0xFFFFFFFF;
	private static final int IDLE_CHAT_BORDER_COLOR = 0x66FFFFFF;
	private static final int ACTIVE_BORDER_COLOR = 0xEEFFFFFF;

	private static final int MARGIN = 4;
	private static final int BORDER_PX = 1;
	private static final int INNER_PAD = 1;
	private static final float COUNTER_TEXT_SCALE = 2.0F;
	private static final int COUNTER_TEXT_OFFSET = BORDER_PX + INNER_PAD;
	private static final int DEFAULT_GLYPH_HEIGHT = 7;
	private static final int UNICODE_GLYPH_HEIGHT = 8;
	private static final int COUNTER_GAP = 8;
	private static final int STRIP_GAP = 12;
	private static final float STRIP_HOTBAR_WIDTH = 244.0F;
	private static final double SNAP_THRESHOLD = 6.0;
	private static final String PIE_LEVEL_PATH = "root\u001eframe\u001eextract\u001elevel";
	private static final int ENTITIES_FALLBACK_COLOR = new ResultField("entities", 0.0, 0.0, 0L).getColor();
	private static final int BLOCK_ENTITIES_FALLBACK_COLOR = new ResultField("blockEntities", 0.0, 0.0, 0L).getColor();
	private static final long PIE_SAMPLE_INTERVAL_NANOS = 50_000_000L;
	private static final DecimalFormat PERCENTAGE_FORMAT = new DecimalFormat(
		"##0.00",
		DecimalFormatSymbols.getInstance(Locale.ROOT)
	);

	private record DebugSpace(
		int guiScale,
		int debugScale,
		float scale,
		int debugWidth,
		int debugHeight,
		int physLeftBarW,
		int stripLeft,
		int stripRight
	) {
	}

	private enum DragTarget {
		NONE,
		C_COUNTER,
		E_COUNTER,
		PIE_ENTITIES,
		PIE_BLOCK_ENTITIES
	}

	private static boolean cVisible;
	private static int cX;
	private static int cY;
	private static int cW;
	private static int cH;

	private static boolean eVisible;
	private static int eX;
	private static int eY;
	private static int eW;
	private static int eH;

	private static boolean entVisible;
	private static int entX;
	private static int entY;
	private static int entW;
	private static int entH;

	private static boolean beVisible;
	private static int beX;
	private static int beY;
	private static int beW;
	private static int beH;

	private static @Nullable DebugSpace lastSpace;
	private static @Nullable String cachedEntText;
	private static int cachedEntColor = ENTITIES_FALLBACK_COLOR;
	private static @Nullable String cachedBeText;
	private static int cachedBeColor = BLOCK_ENTITIES_FALLBACK_COLOR;
	private static long lastPieSampleNanos;
	private static DragTarget dragTarget = DragTarget.NONE;
	private static double dragOffsetX;
	private static double dragOffsetY;

	private ThinModeHud() {
	}

	public static void invalidatePieSampleCache() {
		lastPieSampleNanos = 0L;
	}

	private static void clearPieSampleCache() {
		cachedEntText = null;
		cachedBeText = null;
		cachedEntColor = ENTITIES_FALLBACK_COLOR;
		cachedBeColor = BLOCK_ENTITIES_FALLBACK_COLOR;
		lastPieSampleNanos = 0L;
	}

	public static void resetState() {
		cVisible = false;
		eVisible = false;
		entVisible = false;
		beVisible = false;
		dragTarget = DragTarget.NONE;
		lastSpace = null;
		clearPieSampleCache();
	}

	public static boolean shouldRenderThinLayout(@Nullable Minecraft minecraft) {
		if (!PieChartController.isThinModeActive()
			|| minecraft == null
			|| minecraft.level == null
			|| minecraft.player == null
			|| minecraft.getWindow() == null
			|| minecraft.options == null
			|| minecraft.gui == null) {
			return false;
		}
		Screen screen = minecraft.gui.screen();
		if (screen != null
			&& !(screen instanceof ChatScreen)
			&& !(screen instanceof PauseScreen pause && !pause.showsPauseMenu())) {
			return false;
		}
		if (minecraft.gui.hud != null && minecraft.gui.hud.isHidden()) {
			return false;
		}
		Window window = minecraft.getWindow();
		int physW = window.getWidth();
		int physH = window.getHeight();
		return physW > 0 && physH > 0 && Math.round(physH * THIN_ASPECT) < physW;
	}

	private static @Nullable DebugSpace computeDebugSpace(Minecraft minecraft, GuiGraphicsExtractor graphics) {
		Window window = minecraft.getWindow();
		if (window == null || minecraft.options == null) {
			return null;
		}
		int guiScale = Math.max(1, window.getGuiScale());
		int debugScale = resolveDebugScale(minecraft, window, guiScale);
		boolean scaled = debugScale < guiScale && debugScale > 0;
		int debugWidth = scaled ? Math.max(1, window.getWidth() / debugScale) : Math.max(1, graphics.guiWidth());
		int debugHeight = scaled ? Math.max(1, window.getHeight() / debugScale) : Math.max(1, graphics.guiHeight());
		return buildDebugSpace(window, guiScale, debugScale, debugWidth, debugHeight);
	}

	private static DebugSpace computeDebugSpace(Minecraft minecraft, int debugWidth, int debugHeight) {
		Window window = minecraft.getWindow();
		int guiScale = Math.max(1, window.getGuiScale());
		int debugScale = resolveDebugScale(minecraft, window, guiScale);
		return buildDebugSpace(window, guiScale, debugScale, Math.max(1, debugWidth), Math.max(1, debugHeight));
	}

	public static float computeStripHotbarScale(@Nullable Minecraft minecraft, float eased) {
		if (eased <= 0.0005F || minecraft == null || minecraft.getWindow() == null || minecraft.getWindow().getHeight() <= 0) {
			return 1.0F;
		}
		Window window = minecraft.getWindow();
		float stripGuiW = (float) Math.round(window.getHeight() * THIN_ASPECT) / (float) Math.max(1, window.getGuiScale());
		float targetScale = Math.clamp(stripGuiW / STRIP_HOTBAR_WIDTH, 0.25F, 1.0F);
		return 1.0F + (targetScale - 1.0F) * eased;
	}

	public static boolean beginThinF3Transform(
		@Nullable Minecraft minecraft,
		GuiGraphicsExtractor graphics,
		boolean isLeft,
		int screenWidth
	) {
		if (!StripTransition.isThinVisualActive(minecraft) || minecraft == null || minecraft.getWindow() == null) {
			return false;
		}
		float eased = StripTransition.easedProgress();
		if (eased <= 0.0005F) {
			return false;
		}
		DebugSpace space = computeDebugSpace(minecraft, graphics);
		if (space == null) {
			return false;
		}
		Window window = minecraft.getWindow();
		int effectiveDebugScale = effectiveDebugScale(space);
		int physThinW = Math.round(window.getHeight() * THIN_ASPECT);
		float stripLeftExact = (float) space.physLeftBarW() / (float) effectiveDebugScale;
		float stripRightExact = (float) (space.physLeftBarW() + physThinW) / (float) effectiveDebugScale;
		float curLeft = stripLeftExact * eased;
		float curRight = screenWidth - (screenWidth - stripRightExact) * eased;

		int targetF3Scale = Math.min(effectiveDebugScale, Math.max(1, physThinW / 320));
		float targetRatio = (float) targetF3Scale / (float) effectiveDebugScale;
		float curScale = 1.0F + (targetRatio - 1.0F) * eased;

		int scissorL = Math.round(curLeft);
		int scissorR = Math.max(scissorL, Math.round(curRight));
		graphics.enableScissor(scissorL, 0, scissorR, space.debugHeight());
		graphics.pose().pushMatrix();
		if (isLeft) {
			graphics.pose().translate(curLeft, 0.0F);
			if (curScale < 0.999F) {
				graphics.pose().scale(curScale, curScale);
			}
		} else {
			graphics.pose().translate(curRight, 0.0F);
			if (curScale < 0.999F) {
				graphics.pose().scale(curScale, curScale);
			}
			graphics.pose().translate((float) -screenWidth, 0.0F);
		}
		return true;
	}

	public static boolean beginThinDebugChartTransform(
		GuiGraphicsExtractor graphics,
		int left,
		int width,
		int bottom
	) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!StripTransition.isThinVisualActive(minecraft) || minecraft == null || minecraft.getWindow() == null) {
			return false;
		}
		float eased = StripTransition.easedProgress();
		if (eased <= 0.0005F) {
			return false;
		}
		DebugSpace space = computeDebugSpace(minecraft, graphics);
		if (space == null) {
			return false;
		}
		int effectiveDebugScale = effectiveDebugScale(space);
		int physThinW = Math.round(minecraft.getWindow().getHeight() * THIN_ASPECT);
		float stripLeftExact = (float) space.physLeftBarW() / (float) effectiveDebugScale;
		float stripRightExact = (float) (space.physLeftBarW() + physThinW) / (float) effectiveDebugScale;
		float stripW = Math.max(1.0F, stripRightExact - stripLeftExact);

		boolean isLeft = left == 0;
		int screenWidth = isLeft ? space.debugWidth() : Math.max(space.debugWidth(), left + width);
		float curLeft = stripLeftExact * eased;
		float curRight = screenWidth - (screenWidth - stripRightExact) * eased;
		float targetScale = Math.clamp((stripW * 0.5F) / Math.max(1.0F, (float) width), 0.15F, 1.0F);
		float curScale = 1.0F + (targetScale - 1.0F) * eased;

		int scissorL = Math.round(curLeft);
		int scissorR = Math.max(scissorL, Math.round(curRight));
		graphics.enableScissor(scissorL, 0, scissorR, Math.max(bottom, space.debugHeight()));
		graphics.pose().pushMatrix();
		if (isLeft) {
			graphics.pose().translate(curLeft, (float) bottom);
			if (curScale < 0.999F) {
				graphics.pose().scale(curScale, curScale);
			}
			graphics.pose().translate(0.0F, (float) -bottom);
		} else {
			float origX = (float) (left + width);
			float curX = origX + (stripRightExact - origX) * eased;
			graphics.pose().translate(curX, (float) bottom);
			if (curScale < 0.999F) {
				graphics.pose().scale(curScale, curScale);
			}
			graphics.pose().translate(-origX, (float) -bottom);
		}
		return true;
	}

	public static void endThinF3Transform(GuiGraphicsExtractor graphics) {
		graphics.pose().popMatrix();
		graphics.disableScissor();
	}

	private static int effectiveDebugScale(DebugSpace space) {
		return (space.debugScale() < space.guiScale() && space.debugScale() > 0)
			? space.debugScale()
			: space.guiScale();
	}

	private static int resolveDebugScale(Minecraft minecraft, Window window, int guiScale) {
		int rawDebugScale = minecraft.options.debugGuiScale().get();
		if (rawDebugScale == Options.DEBUG_GUI_SCALE_UNCHANGED) {
			return guiScale;
		}
		if (rawDebugScale == Options.AUTO_GUI_SCALE) {
			return Math.max(1, window.calculateScale(0, minecraft.isEnforceUnicode()) / 2);
		}
		return window.calculateScale(rawDebugScale, minecraft.isEnforceUnicode());
	}

	private static DebugSpace buildDebugSpace(Window window, int guiScale, int debugScale, int debugWidth, int debugHeight) {
		boolean scaled = debugScale < guiScale && debugScale > 0;
		float scale = scaled ? (float) debugScale / (float) guiScale : 1.0F;
		int physW = Math.max(1, window.getWidth());
		int physH = Math.max(1, window.getHeight());
		int physThinW = Math.round(physH * THIN_ASPECT);
		int physLeftBarW = Math.max(0, (physW - physThinW) / 2);
		int physRightBarX = Math.min(physW, physLeftBarW + physThinW);
		int stripLeft = Math.round((float) physLeftBarW * debugWidth / (float) physW);
		int stripRight = Math.round((float) physRightBarX * debugWidth / (float) physW);
		return new DebugSpace(
			guiScale,
			debugScale,
			scale,
			debugWidth,
			debugHeight,
			physLeftBarW,
			stripLeft,
			stripRight
		);
	}

	public static void extractCounters(@Nullable Minecraft minecraft, GuiGraphicsExtractor graphics) {
		if (!PieChartController.areThinCountersVisible(minecraft) || minecraft.levelExtractor == null) {
			cVisible = false;
			eVisible = false;
			entVisible = false;
			beVisible = false;
			dragTarget = DragTarget.NONE;
			clearPieSampleCache();
			return;
		}

		String cText = resolveSectionCounterText(minecraft);
		String eText = "E: " + minecraft.levelExtractor.getRenderedEntityCount() + "/" + minecraft.levelExtractor.getTotalEntityCount();

		String entText = null;
		int entColor = ENTITIES_FALLBACK_COLOR;
		String beText = null;
		int beColor = BLOCK_ENTITIES_FALLBACK_COLOR;
		if (minecraft.getDebugOverlay() != null) {
			ProfileResults results = ((ProfilerPieChartAccessor) minecraft.getDebugOverlay().getProfilerPieChart()).toolx$getProfilerPieChartResults();
			if (results != null) {
				boolean pieChartOpen = minecraft.getDebugOverlay().showProfilerChart();
				long now = System.nanoTime();
				if (pieChartOpen || cachedEntText == null || now - lastPieSampleNanos >= PIE_SAMPLE_INTERVAL_NANOS) {
					double entPct = 0.0;
					double bePct = 0.0;
					int nextEntColor = ENTITIES_FALLBACK_COLOR;
					int nextBeColor = BLOCK_ENTITIES_FALLBACK_COLOR;
					List<ResultField> times = results.getTimes(PIE_LEVEL_PATH);
					for (int i = 1; i < times.size(); i++) {
						ResultField field = times.get(i);
						if ("entities".equals(field.name)) {
							entPct = field.percentage;
							nextEntColor = field.getColor();
						} else if ("blockEntities".equals(field.name)) {
							bePct = field.percentage;
							nextBeColor = field.getColor();
						}
					}
					cachedEntText = PERCENTAGE_FORMAT.format(entPct) + "%";
					cachedEntColor = nextEntColor;
					cachedBeText = PERCENTAGE_FORMAT.format(bePct) + "%";
					cachedBeColor = nextBeColor;
					lastPieSampleNanos = now;
				}
				entText = cachedEntText;
				entColor = cachedEntColor;
				beText = cachedBeText;
				beColor = cachedBeColor;
			} else {
				clearPieSampleCache();
			}
		} else {
			clearPieSampleCache();
		}

		DebugSpace space = computeDebugSpace(minecraft, graphics);
		if (space == null) {
			cVisible = false;
			eVisible = false;
			entVisible = false;
			beVisible = false;
			return;
		}
		lastSpace = space;

		int glyphHeight = minecraft.isEnforceUnicode() ? UNICODE_GLYPH_HEIGHT : DEFAULT_GLYPH_HEIGHT;
		int boxH = Math.round((glyphHeight + 1) * COUNTER_TEXT_SCALE) + COUNTER_TEXT_OFFSET * 2;
		int minX = MARGIN;
		int minY = MARGIN;
		int maxY = Math.max(minY, space.debugHeight() - boxH - MARGIN);

		int pairH = boxH * 2 + COUNTER_GAP;
		int pairTopY = (space.debugHeight() - pairH) / 2;
		int defaultCY = Math.clamp(pairTopY, minY, maxY);
		int defaultEY = Math.clamp(defaultCY + boxH + COUNTER_GAP, minY, maxY);

		ToolXConfig config = ToolXConfig.get();

		if (cText != null) {
			int calcCW = counterBoxWidth(minecraft, cText);
			int maxCX = Math.max(minX, space.debugWidth() - calcCW - MARGIN);
			int boxX = resolveCounterX(config.thinCCounterX, calcCW, minX, maxCX, space, LEFT_STRIP_SNAP);
			int boxY = resolveCounterY(config.thinCCounterY, defaultCY, minY, maxY);
			cVisible = true;
			cX = boxX;
			cY = boxY;
			cW = calcCW;
			cH = boxH;
			renderCounterBox(minecraft, graphics, space, cText, boxX, boxY, calcCW, TEXT_COLOR);
		} else {
			cVisible = false;
			if (dragTarget == DragTarget.C_COUNTER) {
				dragTarget = DragTarget.NONE;
			}
		}

		int calcEW = counterBoxWidth(minecraft, eText);
		int maxEX = Math.max(minX, space.debugWidth() - calcEW - MARGIN);
		int eBoxX = resolveCounterX(config.thinECounterX, calcEW, minX, maxEX, space, LEFT_STRIP_SNAP);
		int eBoxY = resolveCounterY(config.thinECounterY, defaultEY, minY, maxY);
		eVisible = true;
		eX = eBoxX;
		eY = eBoxY;
		eW = calcEW;
		eH = boxH;
		renderCounterBox(minecraft, graphics, space, eText, eBoxX, eBoxY, calcEW, TEXT_COLOR);

		if (entText != null) {
			int calcEntW = counterBoxWidth(minecraft, entText);
			int maxEntX = Math.max(minX, space.debugWidth() - calcEntW - MARGIN);
			int entBoxX = resolveCounterX(config.thinEntitiesX, calcEntW, minX, maxEntX, space, RIGHT_STRIP_SNAP);
			int entBoxY = resolveCounterY(config.thinEntitiesY, defaultCY, minY, maxY);
			entVisible = true;
			entX = entBoxX;
			entY = entBoxY;
			entW = calcEntW;
			entH = boxH;
			renderCounterBox(minecraft, graphics, space, entText, entBoxX, entBoxY, calcEntW, entColor);
		} else {
			entVisible = false;
			if (dragTarget == DragTarget.PIE_ENTITIES) {
				dragTarget = DragTarget.NONE;
			}
		}

		if (beText != null) {
			int calcBeW = counterBoxWidth(minecraft, beText);
			int maxBeX = Math.max(minX, space.debugWidth() - calcBeW - MARGIN);
			int beBoxX = resolveCounterX(config.thinBlockEntitiesX, calcBeW, minX, maxBeX, space, RIGHT_STRIP_SNAP);
			int beBoxY = resolveCounterY(config.thinBlockEntitiesY, defaultEY, minY, maxY);
			beVisible = true;
			beX = beBoxX;
			beY = beBoxY;
			beW = calcBeW;
			beH = boxH;
			renderCounterBox(minecraft, graphics, space, beText, beBoxX, beBoxY, calcBeW, beColor);
		} else {
			beVisible = false;
			if (dragTarget == DragTarget.PIE_BLOCK_ENTITIES) {
				dragTarget = DragTarget.NONE;
			}
		}
	}

	private static int resolveCounterX(double savedX, int boxW, int minX, int maxX, DebugSpace space, double defaultSnap) {
		double effective = Double.isFinite(savedX) ? savedX : defaultSnap;
		if (Math.abs(effective - RIGHT_STRIP_SNAP) < 0.001) {
			return Math.clamp(space.stripRight() + STRIP_GAP, minX, maxX);
		}
		if (effective < 0.0) {
			return Math.clamp(space.stripLeft() - boxW - STRIP_GAP, minX, maxX);
		}
		return (int) Math.round(minX + Math.clamp(effective, 0.0, 1.0) * (maxX - minX));
	}

	private static int resolveCounterY(double savedY, int defaultY, int minY, int maxY) {
		return savedY < 0.0
			? defaultY
			: (int) Math.round(minY + Math.clamp(savedY, 0.0, 1.0) * (maxY - minY));
	}

	private static int counterBoxWidth(Minecraft minecraft, String text) {
		int textWidth = Math.max(1, minecraft.font.width(text) - 1);
		return Math.round((textWidth + 1) * COUNTER_TEXT_SCALE) + COUNTER_TEXT_OFFSET * 2;
	}

	private static void renderCounterBox(
		Minecraft minecraft,
		GuiGraphicsExtractor graphics,
		DebugSpace space,
		String text,
		int boxX,
		int boxY,
		int boxW,
		int textColor
	) {
		float slideX = StripTransition.horizontalSlideOffset(boxX, boxW, space.debugWidth());
		graphics.pose().pushMatrix();
		try {
			if (space.scale() != 1.0F) {
				graphics.pose().scale(space.scale(), space.scale());
			}
			graphics.pose().translate((float) (boxX + COUNTER_TEXT_OFFSET) + slideX, (float) (boxY + COUNTER_TEXT_OFFSET));
			graphics.pose().scale(COUNTER_TEXT_SCALE, COUNTER_TEXT_SCALE);
			graphics.text(minecraft.font, text, 0, 0, textColor);
		} finally {
			graphics.pose().popMatrix();
		}
	}

	public static boolean beginThinPieTransform(
		GuiGraphicsExtractor graphics,
		int origX0,
		int origY0,
		int boxW,
		int boxH,
		int debugWidth,
		int debugHeight
	) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.getWindow() == null || minecraft.options == null) {
			return false;
		}
		if (!StripTransition.isThinVisualActive(minecraft)) {
			return false;
		}
		float eased = StripTransition.easedProgress();
		if (eased <= 0.0005F) {
			return false;
		}

		DebugSpace space = computeDebugSpace(minecraft, debugWidth, debugHeight);
		int effectiveDebugScale = effectiveDebugScale(space);
		int physThinW = Math.round(minecraft.getWindow().getHeight() * THIN_ASPECT);
		float stripLeftExact = (float) space.physLeftBarW() / (float) effectiveDebugScale;
		float stripRightExact = (float) (space.physLeftBarW() + physThinW) / (float) effectiveDebugScale;
		float stripW = Math.max(1.0F, stripRightExact - stripLeftExact);
		if (stripW < 16.0F) {
			return false;
		}

		float availW = Math.max(24.0F, stripW - 4.0F);
		float availH = Math.max(40.0F, space.debugHeight() * 0.55F);
		float targetScale = Math.clamp(
			Math.min(availW / (float) Math.max(1, boxW), availH / (float) Math.max(1, boxH)),
			0.15F,
			1.0F
		);
		float hotbarScale = computeStripHotbarScale(minecraft, 1.0F);
		float safeSpaceScale = space.scale() > 0.0F ? space.scale() : 1.0F;
		float hotbarClearanceDebug = (46.0F * hotbarScale + 4.0F) / safeSpaceScale;

		float targetW = boxW * targetScale;
		float targetH = boxH * targetScale;
		float targetX = stripLeftExact + (stripW - targetW) * 0.5F;
		float targetY = Math.max((float) MARGIN, space.debugHeight() - targetH - hotbarClearanceDebug);

		float curScale = 1.0F + (targetScale - 1.0F) * eased;
		float curX = origX0 + (targetX - origX0) * eased;
		float curY = origY0 + (targetY - origY0) * eased;

		int scissorL = Math.round(stripLeftExact * eased);
		int scissorR = Math.max(scissorL, Math.round(space.debugWidth() - (space.debugWidth() - stripRightExact) * eased));
		graphics.enableScissor(scissorL, 0, scissorR, space.debugHeight());
		graphics.pose().pushMatrix();
		graphics.pose().translate(curX, curY);
		if (curScale != 1.0F) {
			graphics.pose().scale(curScale, curScale);
		}
		graphics.pose().translate((float) -origX0, (float) -origY0);
		return true;
	}

	public static void endThinPieTransform(GuiGraphicsExtractor graphics) {
		graphics.pose().popMatrix();
		graphics.disableScissor();
	}

	public static boolean onChatMouseClicked(double mouseX, double mouseY, int button) {
		if (lastSpace == null || !shouldRenderThinLayout(Minecraft.getInstance())) {
			return false;
		}
		double safeScale = lastSpace.scale() > 0.0F ? lastSpace.scale() : 1.0F;
		double scaledX = mouseX / safeScale;
		double scaledY = mouseY / safeScale;

		DragTarget hit = DragTarget.NONE;
		if (cVisible && isInside(scaledX, scaledY, cX, cY, cW, cH)) {
			hit = DragTarget.C_COUNTER;
		} else if (eVisible && isInside(scaledX, scaledY, eX, eY, eW, eH)) {
			hit = DragTarget.E_COUNTER;
		} else if (entVisible && isInside(scaledX, scaledY, entX, entY, entW, entH)) {
			hit = DragTarget.PIE_ENTITIES;
		} else if (beVisible && isInside(scaledX, scaledY, beX, beY, beW, beH)) {
			hit = DragTarget.PIE_BLOCK_ENTITIES;
		}

		if (hit == DragTarget.NONE) {
			return false;
		}

		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			dragTarget = hit;
			int hitX = switch (hit) {
				case C_COUNTER -> cX;
				case E_COUNTER -> eX;
				case PIE_ENTITIES -> entX;
				case PIE_BLOCK_ENTITIES -> beX;
				default -> 0;
			};
			int hitY = switch (hit) {
				case C_COUNTER -> cY;
				case E_COUNTER -> eY;
				case PIE_ENTITIES -> entY;
				case PIE_BLOCK_ENTITIES -> beY;
				default -> 0;
			};
			dragOffsetX = scaledX - hitX;
			dragOffsetY = scaledY - hitY;
			return true;
		}

		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			dragTarget = DragTarget.NONE;
			ToolXConfig config = ToolXConfig.get();
			switch (hit) {
				case C_COUNTER -> {
					config.thinCCounterX = LEFT_STRIP_SNAP;
					config.thinCCounterY = -1.0;
				}
				case E_COUNTER -> {
					config.thinECounterX = LEFT_STRIP_SNAP;
					config.thinECounterY = -1.0;
				}
				case PIE_ENTITIES -> {
					config.thinEntitiesX = RIGHT_STRIP_SNAP;
					config.thinEntitiesY = -1.0;
				}
				case PIE_BLOCK_ENTITIES -> {
					config.thinBlockEntitiesX = RIGHT_STRIP_SNAP;
					config.thinBlockEntitiesY = -1.0;
				}
				default -> {
				}
			}
			config.save();
			return true;
		}

		return false;
	}

	public static void onChatRender(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (!shouldRenderThinLayout(Minecraft.getInstance()) || lastSpace == null) {
			dragTarget = DragTarget.NONE;
			return;
		}

		float scale = lastSpace.scale() > 0.0F ? lastSpace.scale() : 1.0F;
		double scaledMouseX = mouseX / (double) scale;
		double scaledMouseY = mouseY / (double) scale;

		if (dragTarget == DragTarget.C_COUNTER && cVisible) {
			applyDrag(scaledMouseX, scaledMouseY, cW, cH, DragTarget.C_COUNTER);
		} else if (dragTarget == DragTarget.E_COUNTER && eVisible) {
			applyDrag(scaledMouseX, scaledMouseY, eW, eH, DragTarget.E_COUNTER);
		} else if (dragTarget == DragTarget.PIE_ENTITIES && entVisible) {
			applyDrag(scaledMouseX, scaledMouseY, entW, entH, DragTarget.PIE_ENTITIES);
		} else if (dragTarget == DragTarget.PIE_BLOCK_ENTITIES && beVisible) {
			applyDrag(scaledMouseX, scaledMouseY, beW, beH, DragTarget.PIE_BLOCK_ENTITIES);
		}

		boolean canHover = dragTarget == DragTarget.NONE;
		boolean cHovered = canHover && cVisible && isInside(scaledMouseX, scaledMouseY, cX, cY, cW, cH);
		boolean eHovered = canHover && !cHovered && eVisible && isInside(scaledMouseX, scaledMouseY, eX, eY, eW, eH);
		boolean entHovered = canHover && !cHovered && !eHovered && entVisible && isInside(scaledMouseX, scaledMouseY, entX, entY, entW, entH);
		boolean beHovered = canHover && !cHovered && !eHovered && !entHovered && beVisible && isInside(scaledMouseX, scaledMouseY, beX, beY, beW, beH);

		if (cVisible) {
			drawChatOutline(graphics, scale, cX, cY, cW, cH, dragTarget == DragTarget.C_COUNTER || cHovered);
		}
		if (eVisible) {
			drawChatOutline(graphics, scale, eX, eY, eW, eH, dragTarget == DragTarget.E_COUNTER || eHovered);
		}
		if (entVisible) {
			drawChatOutline(graphics, scale, entX, entY, entW, entH, dragTarget == DragTarget.PIE_ENTITIES || entHovered);
		}
		if (beVisible) {
			drawChatOutline(graphics, scale, beX, beY, beW, beH, dragTarget == DragTarget.PIE_BLOCK_ENTITIES || beHovered);
		}
	}

	private static void drawChatOutline(GuiGraphicsExtractor graphics, float scale, int x, int y, int w, int h, boolean active) {
		graphics.pose().pushMatrix();
		try {
			if (scale != 1.0F) {
				graphics.pose().scale(scale, scale);
			}
			graphics.outline(x, y, w, h, active ? ACTIVE_BORDER_COLOR : IDLE_CHAT_BORDER_COLOR);
		} finally {
			graphics.pose().popMatrix();
		}
	}

	private static void applyDrag(double scaledMouseX, double scaledMouseY, int boxW, int boxH, DragTarget target) {
		DebugSpace space = lastSpace;
		if (space == null) {
			return;
		}
		int minX = MARGIN;
		int minY = MARGIN;
		int maxX = Math.max(minX, space.debugWidth() - boxW - MARGIN);
		int maxY = Math.max(minY, space.debugHeight() - boxH - MARGIN);

		double clampedX = snapX(Math.clamp(scaledMouseX - dragOffsetX, minX, maxX), minX, maxX, boxW, space);
		double clampedY = snapCounterY(Math.clamp(scaledMouseY - dragOffsetY, minY, maxY), minY, maxY, boxH, space);

		double normX = maxX > minX ? (clampedX - minX) / (maxX - minX) : 0.0;
		double normY = maxY > minY ? (clampedY - minY) / (maxY - minY) : 0.5;
		ToolXConfig config = ToolXConfig.get();

		double leftStripAnchor = Math.clamp(space.stripLeft() - boxW - STRIP_GAP, minX, maxX);
		double rightStripAnchor = Math.clamp(space.stripRight() + STRIP_GAP, minX, maxX);
		double storedX;
		if (Math.abs(clampedX - leftStripAnchor) < 0.5) {
			storedX = LEFT_STRIP_SNAP;
		} else if (Math.abs(clampedX - rightStripAnchor) < 0.5) {
			storedX = RIGHT_STRIP_SNAP;
		} else {
			storedX = normX;
		}

		switch (target) {
			case C_COUNTER -> {
				config.thinCCounterX = storedX;
				config.thinCCounterY = normY;
				cX = (int) Math.round(clampedX);
				cY = (int) Math.round(clampedY);
			}
			case E_COUNTER -> {
				config.thinECounterX = storedX;
				config.thinECounterY = normY;
				eX = (int) Math.round(clampedX);
				eY = (int) Math.round(clampedY);
			}
			case PIE_ENTITIES -> {
				config.thinEntitiesX = storedX;
				config.thinEntitiesY = normY;
				entX = (int) Math.round(clampedX);
				entY = (int) Math.round(clampedY);
			}
			case PIE_BLOCK_ENTITIES -> {
				config.thinBlockEntitiesX = storedX;
				config.thinBlockEntitiesY = normY;
				beX = (int) Math.round(clampedX);
				beY = (int) Math.round(clampedY);
			}
			default -> {
			}
		}
	}

	private static double snapX(double value, int min, int max, int boxW, DebugSpace space) {
		if (max <= min) {
			return min;
		}
		double[] anchors = {
			min,
			(min + max) * 0.5,
			max,
			(space.stripLeft() - boxW) * 0.5,
			space.stripLeft() - boxW - STRIP_GAP,
			space.stripRight() + STRIP_GAP,
			(space.stripRight() + space.debugWidth() - boxW) * 0.5
		};
		for (double anchor : anchors) {
			double clampedAnchor = Math.clamp(anchor, min, max);
			if (Math.abs(value - clampedAnchor) <= SNAP_THRESHOLD) {
				return clampedAnchor;
			}
		}
		return value;
	}

	private static double snapCounterY(double value, int min, int max, int boxH, DebugSpace space) {
		if (max <= min) {
			return min;
		}
		int pairH = boxH * 2 + COUNTER_GAP;
		int pairTopY = (space.debugHeight() - pairH) / 2;
		int defaultCY = Math.clamp(pairTopY, min, max);
		int defaultEY = Math.clamp(defaultCY + boxH + COUNTER_GAP, min, max);
		double center = (min + max) * 0.5;
		for (double anchor : new double[]{min, defaultCY, center, defaultEY, max}) {
			if (Math.abs(value - anchor) <= SNAP_THRESHOLD) {
				return anchor;
			}
		}
		return value;
	}

	public static void endDrag() {
		if (dragTarget != DragTarget.NONE) {
			dragTarget = DragTarget.NONE;
			ToolXConfig.get().save();
		}
	}

	private static @Nullable String resolveSectionCounterText(Minecraft minecraft) {
		DebugScreenEntry chunkEntry = BuiltInClientRegistries.DEBUG_SCREEN_ENTRY.getValue(DebugScreenEntries.CHUNK_RENDER_STATS);
		if (chunkEntry != null && minecraft.level != null) {
			ChunkSectionCollector collector = new ChunkSectionCollector();
			chunkEntry.display(collector, minecraft.level, null, null);
			if (collector.counts != null) {
				return "C: " + collector.counts;
			}
		}
		if (minecraft.levelRenderer != null && minecraft.levelRenderer.viewArea() != null) {
			return "C: " + minecraft.levelExtractor.countRenderedSections() + "/" + minecraft.levelRenderer.viewArea().size();
		}
		return null;
	}

	private static @Nullable String compactSlashCounter(String raw) {
		int slash = raw.indexOf('/');
		if (slash <= 0) {
			return null;
		}
		int leftStart = slash - 1;
		while (leftStart >= 0 && raw.charAt(leftStart) == ' ') {
			leftStart--;
		}
		int leftEnd = leftStart + 1;
		while (leftStart >= 0 && Character.isDigit(raw.charAt(leftStart))) {
			leftStart--;
		}
		leftStart++;
		if (leftStart >= leftEnd) {
			return null;
		}

		int rightStart = slash + 1;
		while (rightStart < raw.length() && raw.charAt(rightStart) == ' ') {
			rightStart++;
		}
		int rightEnd = rightStart;
		while (rightEnd < raw.length() && Character.isDigit(raw.charAt(rightEnd))) {
			rightEnd++;
		}
		if (rightStart >= rightEnd) {
			return null;
		}
		return raw.substring(leftStart, leftEnd) + "/" + raw.substring(rightStart, rightEnd);
	}

	private static final class ChunkSectionCollector implements DebugScreenDisplayer {
		private @Nullable String counts;

		@Override
		public void addPriorityLine(String line) {
			this.tryCaptureLine(line);
		}

		@Override
		public void addToGroup(DebugGroup group, Collection<String> lines) {
			if (this.counts != null) {
				return;
			}
			for (String line : lines) {
				if (this.tryCaptureLine(line)) {
					return;
				}
			}
		}

		@Override
		public void addToGroup(DebugGroup group, String line) {
			this.tryCaptureLine(line);
		}

		@Override
		public void addFactToGroup(DebugGroup group, String key, Consumer<DebugFact> consumer) {
			if (this.counts != null || key == null) {
				return;
			}
			if ("Chunk Sections".equalsIgnoreCase(key) || key.contains("Section")) {
				DebugFact fact = new DebugFact();
				consumer.accept(fact);
				String parsed = compactSlashCounter(fact.result().getString());
				if (parsed != null) {
					this.counts = parsed;
				}
			}
		}

		@Override
		public void addToGroup(DebugGroup group, DebugCustomRenderer renderer) {
		}

		private boolean tryCaptureLine(@Nullable String line) {
			if (this.counts != null || line == null) {
				return this.counts != null;
			}
			if (line.startsWith("C:") || line.contains("Chunk Sections") || line.contains("Sections:")) {
				String parsed = compactSlashCounter(line);
				if (parsed != null) {
					this.counts = parsed;
					return true;
				}
			}
			return false;
		}
	}

	private static boolean isInside(double mouseX, double mouseY, int x, int y, int w, int h) {
		return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
	}
}
