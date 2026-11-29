package com.toolx;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import com.toolx.gui.TimerHud;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.world.level.GameType;
import org.jspecify.annotations.Nullable;

public final class TimerController {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private enum TimerStatus {
		NONE,
		IDLE,
		RUNNING,
		COMPLETED
	}

	private static final class PersistedTimer {
		@Nullable String worldKey;
		@Nullable TimerStatus status;
		long elapsedNanos;
	}

	private static TimerStatus status = TimerStatus.NONE;
	private static @Nullable String activeWorldKey;
	private static long savedElapsedNanos;
	private static long sessionStartNanos;

	private TimerController() {
	}

	public static void loadPersistedState() {
		Path path = timerStatePath();
		if (!Files.exists(path)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(path)) {
			PersistedTimer saved = GSON.fromJson(reader, PersistedTimer.class);
			if (saved == null
				|| saved.worldKey == null
				|| saved.worldKey.isBlank()
				|| saved.status == null
				|| saved.status == TimerStatus.NONE) {
				clearStateFields();
				return;
			}
			activeWorldKey = saved.worldKey;
			status = saved.status;
			savedElapsedNanos = Math.max(0L, saved.elapsedNanos);
			sessionStartNanos = 0L;
		} catch (IOException | RuntimeException ignored) {
			clearStateFields();
		}
	}

	public static void onSingleplayerWorldLoad(@Nullable String levelId, boolean newWorld) {
		String key = levelId != null && !levelId.isBlank() ? "sp:" + levelId : null;
		if (newWorld && key != null) {
			resetAndArm(key);
		} else if (key != null && key.equals(activeWorldKey)) {
			if (status == TimerStatus.RUNNING && sessionStartNanos == 0L) {
				sessionStartNanos = System.nanoTime();
			}
		} else {
			clear();
		}
	}

	public static void onClientLevelJoined(@Nullable Minecraft minecraft) {
		if (minecraft == null || minecraft.getSingleplayerServer() == null) {
			clear();
		}
	}

	public static void onDisconnect() {
		TimerHud.cancelDrag();
		pauseAndSave();
	}

	public static void onClientClose() {
		pauseAndSave();
	}

	private static void pauseAndSave() {
		if (status == TimerStatus.RUNNING && sessionStartNanos > 0L) {
			savedElapsedNanos = currentElapsedNanos();
			sessionStartNanos = 0L;
			savePersistedState();
		}
	}

	public static void onToggleChanged(boolean enabled) {
		if (!enabled) {
			TimerHud.cancelDrag();
		}
	}

	public static boolean isRunning() {
		return status == TimerStatus.RUNNING;
	}

	public static boolean isCompleted() {
		return status == TimerStatus.COMPLETED;
	}

	private static boolean isSurvivalMode(@Nullable Minecraft minecraft) {
		return minecraft != null
			&& minecraft.gameMode != null
			&& minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL;
	}

	public static boolean isGameplayKey(@Nullable Options options, InputConstants.@Nullable Key key) {
		if (options == null || key == null || key.equals(InputConstants.UNKNOWN)) {
			return false;
		}
		String keyName = key.getName();
		for (KeyMapping mapping : gameplayMappings(options)) {
			if (mapping != null && mapping.saveString().equals(keyName)) {
				return true;
			}
		}
		if (options.keyHotbarSlots != null) {
			for (KeyMapping hotbarKey : options.keyHotbarSlots) {
				if (hotbarKey != null && hotbarKey.saveString().equals(keyName)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean anyGameplayKeyDown(Options options) {
		for (KeyMapping mapping : gameplayMappings(options)) {
			if (mapping != null && mapping.isDown()) {
				return true;
			}
		}
		if (options.keyHotbarSlots != null) {
			for (KeyMapping hotbarKey : options.keyHotbarSlots) {
				if (hotbarKey != null && hotbarKey.isDown()) {
					return true;
				}
			}
		}
		return false;
	}

	private static KeyMapping[] gameplayMappings(Options options) {
		return new KeyMapping[]{
			options.keyUp,
			options.keyDown,
			options.keyLeft,
			options.keyRight,
			options.keyJump,
			options.keyShift,
			options.keySprint,
			options.keyAttack,
			options.keyUse,
			options.keyPickItem,
			options.keyInventory,
			options.keyDrop,
			options.keySwapOffhand,
			options.keyTogglePerspective,
			options.keyAdvancements
		};
	}

	public static void onFirstInput(@Nullable Minecraft minecraft) {
		if (status != TimerStatus.IDLE) {
			return;
		}
		if (minecraft == null
			|| minecraft.level == null
			|| minecraft.player == null
			|| minecraft.gui == null
			|| minecraft.gui.screen() != null
			|| minecraft.gui.overlay() != null) {
			return;
		}
		if (!isSurvivalMode(minecraft)) {
			clear();
			return;
		}
		savedElapsedNanos = 0L;
		sessionStartNanos = System.nanoTime();
		status = TimerStatus.RUNNING;
		savePersistedState();
	}

	public static void onClientTick(@Nullable Minecraft minecraft) {
		if (minecraft != null
			&& minecraft.level != null
			&& minecraft.player != null
			&& minecraft.gameMode != null
			&& minecraft.gameMode.getPlayerMode() != GameType.SURVIVAL) {
			if (status == TimerStatus.IDLE || status == TimerStatus.RUNNING) {
				clear();
			}
			return;
		}
		if (status != TimerStatus.IDLE || minecraft == null || minecraft.options == null) {
			return;
		}
		if (!minecraft.options.keyDebugModifier.isDown() && anyGameplayKeyDown(minecraft.options)) {
			onFirstInput(minecraft);
		}
	}

	public static void onAnyPercentComplete() {
		if (status == TimerStatus.RUNNING) {
			savedElapsedNanos = currentElapsedNanos();
			sessionStartNanos = 0L;
			status = TimerStatus.COMPLETED;
			savePersistedState();
		}
	}

	private static long currentElapsedNanos() {
		return switch (status) {
			case RUNNING -> savedElapsedNanos + (sessionStartNanos > 0L ? Math.max(0L, System.nanoTime() - sessionStartNanos) : 0L);
			case COMPLETED -> savedElapsedNanos;
			default -> 0L;
		};
	}

	public static String formattedRta() {
		long totalNanos = currentElapsedNanos();
		long ms = Math.max(0L, totalNanos / 1_000_000L);
		long hours = ms / 3_600_000L;
		long minutes = (ms / 60_000L) % 60L;
		long seconds = (ms / 1_000L) % 60L;
		long millis = ms % 1_000L;
		if (hours > 0L) {
			return String.format(Locale.ROOT, "%02d:%02d:%02d.%03d", hours, minutes, seconds, millis);
		}
		return String.format(Locale.ROOT, "%02d:%02d.%03d", minutes, seconds, millis);
	}

	private static void resetAndArm(String worldKey) {
		activeWorldKey = worldKey;
		savedElapsedNanos = 0L;
		sessionStartNanos = 0L;
		status = TimerStatus.IDLE;
		savePersistedState();
	}

	private static void clearStateFields() {
		activeWorldKey = null;
		savedElapsedNanos = 0L;
		sessionStartNanos = 0L;
		status = TimerStatus.NONE;
	}

	private static void clear() {
		clearStateFields();
		try {
			Files.deleteIfExists(timerStatePath());
		} catch (IOException ignored) {
		}
	}

	private static void savePersistedState() {
		if (activeWorldKey == null || status == TimerStatus.NONE) {
			return;
		}
		PersistedTimer state = new PersistedTimer();
		state.worldKey = activeWorldKey;
		state.status = status;
		state.elapsedNanos = savedElapsedNanos;
		Path path = timerStatePath();
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(state, writer);
			}
		} catch (IOException ignored) {
		}
	}

	private static Path timerStatePath() {
		return FabricLoader.getInstance().getConfigDir().resolve("toolx-timer.json");
	}
}
