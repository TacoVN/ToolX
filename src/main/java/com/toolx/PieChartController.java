package com.toolx;

import com.mojang.blaze3d.platform.InputConstants;
import com.toolx.gui.StripTransition;
import com.toolx.gui.ThinModeHud;
import com.toolx.mixin.ProfilerPieChartAccessor;
import com.toolx.mixin.SectionOcclusionGraphAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debugchart.ProfilerPieChart;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.util.profiling.ProfileResults;
import net.minecraft.util.profiling.ResultField;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public final class PieChartController {
	private static final long RESET_COOLDOWN_MS = 150L;

	private static int lastChunkX;
	private static int lastChunkZ;
	private static boolean hasLastChunk;
	private static @Nullable ResourceKey<Level> lastDimension;
	private static boolean pendingReset;
	private static boolean deferredChunkReset;
	private static long lastResetTimeMs;

	private static boolean thinModeActive;
	private static boolean lastThinCullingActive;
	private static boolean openedDebugOverlayForThin;
	private static int betterNavBuffer;
	private static boolean dispatchingBetterNav;

	private PieChartController() {
	}

	public static boolean isDispatchingBetterNavigation() {
		return dispatchingBetterNav;
	}

	public static void clearBetterNavigation() {
		betterNavBuffer = 0;
	}

	public static void onKeyReleased(@Nullable Minecraft minecraft, KeyEvent event) {
		if (betterNavBuffer <= 0
			|| (event.key() != InputConstants.KEY_LCONTROL && event.key() != InputConstants.KEY_RCONTROL)) {
			return;
		}
		boolean otherCtrlDown = (event.key() != InputConstants.KEY_LCONTROL && InputConstants.isKeyDown(InputConstants.KEY_LCONTROL))
			|| (event.key() != InputConstants.KEY_RCONTROL && InputConstants.isKeyDown(InputConstants.KEY_RCONTROL));
		if (otherCtrlDown) {
			return;
		}
		int target = betterNavBuffer;
		betterNavBuffer = 0;
		if (canUseBetterNavigation(minecraft)) {
			dispatchPieKey(minecraft, target);
		}
	}

	public static boolean handleBetterNavigationKey(@Nullable Minecraft minecraft, int action, KeyEvent event) {
		if (!canUseBetterNavigation(minecraft)) {
			return false;
		}
		if (event.isEscape() || minecraft.options.keyDebugModifier.matches(event)) {
			clearBetterNavigation();
			return false;
		}
		if (!event.hasControlDown()) {
			clearBetterNavigation();
			return false;
		}
		InputConstants.Key pressed = InputConstants.getKey(event);
		if (isModeKey(pressed)) {
			return false;
		}
		int digit = resolveBetterNavDigit(pressed);
		if (digit < 0) {
			return false;
		}
		if (action != 1) {
			return true;
		}
		processBetterNavDigit(minecraft, digit);
		return true;
	}

	public static boolean handleBetterNavigationMouse(@Nullable Minecraft minecraft, InputConstants.Key pressed) {
		if (!canUseBetterNavigation(minecraft) || !isCtrlHeld()) {
			return false;
		}
		InputConstants.Key pieZero = ToolXConfig.get().pieZeroKey();
		if (!pieZero.equals(InputConstants.UNKNOWN) && pieZero.equals(pressed)) {
			processBetterNavDigit(minecraft, 0);
			return true;
		}
		return false;
	}

	private static boolean canUseBetterNavigation(@Nullable Minecraft minecraft) {
		return ToolXConfig.get().pieChartBetterNavigation
			&& minecraft != null
			&& minecraft.level != null
			&& minecraft.player != null
			&& minecraft.gui != null
			&& minecraft.gui.overlay() == null
			&& isAllowedModeScreen(minecraft.gui.screen())
			&& minecraft.options != null
			&& !minecraft.options.keyDebugModifier.isDown()
			&& minecraft.getDebugOverlay() != null
			&& minecraft.getDebugOverlay().showProfilerChart();
	}

	private static boolean isCtrlHeld() {
		return InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
			|| InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
	}

	private static boolean isModeKey(InputConstants.Key key) {
		InputConstants.Key thinKey = ToolXConfig.get().thinModeKey();
		return !thinKey.equals(InputConstants.UNKNOWN) && thinKey.equals(key);
	}

	private static int resolveBetterNavDigit(InputConstants.Key pressed) {
		if (pressed.getNumericKeyValue().isPresent()) {
			int d = pressed.getNumericKeyValue().getAsInt();
			if (d == 0 && betterNavBuffer == 0 && !KeyBindsController.allowVanillaPieChartKey(0)) {
				return -1;
			}
			return d;
		}
		InputConstants.Key pieZero = ToolXConfig.get().pieZeroKey();
		if (!pieZero.equals(InputConstants.UNKNOWN) && pieZero.equals(pressed)) {
			return 0;
		}
		return -1;
	}

	private static void processBetterNavDigit(Minecraft minecraft, int digit) {
		if (digit == 0 && betterNavBuffer == 0) {
			dispatchPieKey(minecraft, 0);
			return;
		}
		int maxEntries = currentPieEntryCount(minecraft);
		int candidate = betterNavBuffer * 10 + digit;
		if (maxEntries <= 0 || candidate > maxEntries) {
			betterNavBuffer = 0;
			return;
		}
		if (candidate * 10 > maxEntries) {
			betterNavBuffer = 0;
			dispatchPieKey(minecraft, candidate);
		} else {
			betterNavBuffer = candidate;
		}
	}

	private static int currentPieEntryCount(Minecraft minecraft) {
		if (minecraft.getDebugOverlay() == null) {
			return 0;
		}
		ProfilerPieChart pieChart = minecraft.getDebugOverlay().getProfilerPieChart();
		ProfilerPieChartAccessor accessor = (ProfilerPieChartAccessor) pieChart;
		ProfileResults results = accessor.toolx$getProfilerPieChartResults();
		if (results == null) {
			return 0;
		}
		String path = accessor.toolx$getProfilerTreePath();
		List<ResultField> entries = results.getTimes(path != null ? path : "root");
		return Math.max(0, entries.size() - 1);
	}

	private static void dispatchPieKey(Minecraft minecraft, int target) {
		if (minecraft.getDebugOverlay() == null) {
			return;
		}
		dispatchingBetterNav = true;
		try {
			minecraft.getDebugOverlay().getProfilerPieChart().profilerPieChartKeyPress(target);
		} finally {
			dispatchingBetterNav = false;
		}
	}

	public static boolean isBoundToDigit(int digit) {
		if (digit < 0 || digit > 9) {
			return false;
		}
		ToolXConfig config = ToolXConfig.get();
		InputConstants.Key pieZero = config.pieZeroKey();
		return matchesDigit(config.thinModeKey(), digit)
			|| (!pieZero.equals(KeyBindsController.DEFAULT_PIE_ZERO_KEY) && matchesDigit(pieZero, digit));
	}

	private static boolean matchesDigit(InputConstants.Key key, int digit) {
		if (key == null || key.equals(InputConstants.UNKNOWN)) {
			return false;
		}
		return key.getNumericKeyValue().isPresent() && key.getNumericKeyValue().getAsInt() == digit;
	}

	public static boolean isThinModeActive() {
		return thinModeActive;
	}

	public static boolean areThinCountersVisible(@Nullable Minecraft minecraft) {
		return StripTransition.isThinVisualActive(minecraft)
			&& minecraft != null
			&& minecraft.debugEntries != null
			&& minecraft.debugEntries.isOverlayVisible();
	}

	public static boolean isThinCullingActive(@Nullable Minecraft minecraft) {
		return ThinModeHud.shouldRenderThinLayout(minecraft) && StripTransition.isSettled();
	}

	public static void syncThinCulling(@Nullable Minecraft minecraft) {
		boolean thinCullingNow = isThinCullingActive(minecraft);
		if (thinCullingNow != lastThinCullingActive) {
			lastThinCullingActive = thinCullingNow;
			refreshFrustum(minecraft);
			if (thinCullingNow
				&& minecraft != null
				&& minecraft.debugEntries != null
				&& minecraft.debugEntries.isOverlayVisible()) {
				pendingReset = true;
			}
		}
	}

	private static void refreshFrustum(@Nullable Minecraft minecraft) {
		if (minecraft != null && minecraft.levelRenderer != null) {
			SectionOcclusionGraph graph = minecraft.levelRenderer.sectionOcclusionGraph();
			if (graph != null) {
				((SectionOcclusionGraphAccessor) graph).toolx$getNeedsFrustumUpdate().set(true);
			}
		}
	}

	public static boolean handleThinModeKey(@Nullable Minecraft minecraft, InputConstants.Key pressedKey) {
		if (minecraft == null
			|| minecraft.level == null
			|| minecraft.player == null
			|| minecraft.gui == null
			|| (minecraft.gui.hud != null && minecraft.gui.hud.isHidden())
			|| !isAllowedModeScreen(minecraft.gui.screen())
			|| minecraft.gui.overlay() != null) {
			return false;
		}

		InputConstants.Key thinKey = ToolXConfig.get().thinModeKey();
		if (thinKey.equals(InputConstants.UNKNOWN) || !thinKey.equals(pressedKey)) {
			return false;
		}

		if (thinModeActive) {
			deactivateThinMode(minecraft);
		} else {
			thinModeActive = true;
			openedDebugOverlayForThin = false;
			if (minecraft.debugEntries != null && !minecraft.debugEntries.isOverlayVisible()) {
				minecraft.debugEntries.setOverlayVisible(true);
				openedDebugOverlayForThin = true;
			}
			syncThinCulling(minecraft);
		}
		return true;
	}

	private static boolean isAllowedModeScreen(@Nullable Screen screen) {
		return screen == null || (screen instanceof PauseScreen pause && !pause.showsPauseMenu());
	}

	public static void onScreenChanged(@Nullable Minecraft minecraft, @Nullable Screen screen) {
		if (!isAllowedModeScreen(screen)) {
			clearBetterNavigation();
		}
		if (thinModeActive && !isAllowedWhileThinActive(screen)) {
			deactivateThinMode(minecraft);
			StripTransition.snapOff();
		}
	}

	private static boolean isAllowedWhileThinActive(@Nullable Screen screen) {
		return screen == null
			|| screen instanceof ChatScreen
			|| (screen instanceof PauseScreen pause && !pause.showsPauseMenu());
	}

	public static void deactivateThinMode(@Nullable Minecraft minecraft) {
		thinModeActive = false;
		if (openedDebugOverlayForThin) {
			openedDebugOverlayForThin = false;
			if (minecraft != null && minecraft.debugEntries != null) {
				minecraft.debugEntries.setOverlayVisible(false);
			}
		}
		clearBetterNavigation();
		ThinModeHud.resetState();
		syncThinCulling(minecraft);
	}

	public static void onClientTick(Minecraft minecraft) {
		if (thinModeActive
			&& minecraft != null
			&& minecraft.gui != null
			&& ((minecraft.gui.hud != null && minecraft.gui.hud.isHidden()) || !isAllowedWhileThinActive(minecraft.gui.screen()))) {
			deactivateThinMode(minecraft);
			StripTransition.snapOff();
		}

		if (betterNavBuffer > 0 && (!canUseBetterNavigation(minecraft) || !isCtrlHeld())) {
			clearBetterNavigation();
		}

		syncThinCulling(minecraft);

		if (!ToolXConfig.get().pieChartAutoReset) {
			hasLastChunk = false;
			lastDimension = null;
			deferredChunkReset = false;
			return;
		}

		if (minecraft == null || minecraft.player == null || minecraft.level == null) {
			return;
		}

		ChunkPos currentChunk = minecraft.player.chunkPosition();
		int cx = currentChunk.x();
		int cz = currentChunk.z();
		ResourceKey<Level> dim = minecraft.level.dimension();

		boolean profilerActive = (minecraft.getDebugOverlay() != null && minecraft.getDebugOverlay().showProfilerChart())
			|| (ThinModeHud.shouldRenderThinLayout(minecraft) && areThinCountersVisible(minecraft));
		if (!profilerActive) {
			deferredChunkReset = false;
			lastChunkX = cx;
			lastChunkZ = cz;
			lastDimension = dim;
			hasLastChunk = true;
			return;
		}

		if (hasLastChunk && (cx != lastChunkX || cz != lastChunkZ || dim != lastDimension)) {
			deferredChunkReset = true;
		}

		if (deferredChunkReset) {
			long now = Util.getMillis();
			if (now - lastResetTimeMs >= RESET_COOLDOWN_MS) {
				pendingReset = true;
				deferredChunkReset = false;
				lastResetTimeMs = now;
			}
		}

		lastChunkX = cx;
		lastChunkZ = cz;
		lastDimension = dim;
		hasLastChunk = true;
	}

	public static boolean consumeReset() {
		if (pendingReset) {
			pendingReset = false;
			ThinModeHud.invalidatePieSampleCache();
			return true;
		}
		return false;
	}

	public static void resetTracking(@Nullable Minecraft minecraft) {
		if (thinModeActive) {
			deactivateThinMode(minecraft);
		} else {
			ThinModeHud.resetState();
			clearBetterNavigation();
		}
		hasLastChunk = false;
		lastDimension = null;
		openedDebugOverlayForThin = false;
		pendingReset = false;
		deferredChunkReset = false;
		lastResetTimeMs = 0L;
	}
}
