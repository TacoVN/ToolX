package com.toolx;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import com.toolx.gui.ThinModeHud;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ToolXConfig {
	public static final double DEFAULT_EYE_SENSITIVITY = 1.0;
	public static final double MIN_EYE_SENSITIVITY = 0.001;
	public static final double MAX_EYE_SENSITIVITY = 10.0;

	private static final Logger LOGGER = LoggerFactory.getLogger("ToolX");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ToolXConfig instance;

	public boolean f3F = true;
	public int flightSpeed = 1;
	public boolean f3DebugChart = false;
	public boolean pieChartAutoReset = true;
	public boolean pieChartBetterNavigation = true;
	public boolean timer = false;
	public double timerHudX = 1.0;
	public double timerHudY = 0.5;
	public String thinModeKey = InputConstants.UNKNOWN.getName();
	public double thinCCounterX = ThinModeHud.LEFT_STRIP_SNAP;
	public double thinCCounterY = -1.0;
	public double thinECounterX = ThinModeHud.LEFT_STRIP_SNAP;
	public double thinECounterY = -1.0;
	public double thinPieX = -1.0;
	public double thinPieY = -1.0;
	public String eyeMeasurementKey = InputConstants.UNKNOWN.getName();
	public double eyeMeasurementSensitivity = DEFAULT_EYE_SENSITIVITY;
	public double eyeMeasurementHudX = 0.0;
	public double eyeMeasurementHudY = 0.5;
	public double eyeZoomBoxX = -1.0;
	public double eyeZoomBoxY = -1.0;
	public String pieZeroKey = KeyBindsController.DEFAULT_PIE_ZERO_KEY.getName();
	public String backspaceKey = KeyBindsController.DEFAULT_BACKSPACE_KEY.getName();
	private transient InputConstants.Key cachedThinModeKey = InputConstants.UNKNOWN;
	private transient InputConstants.Key cachedEyeMeasurementKey = InputConstants.UNKNOWN;
	private transient InputConstants.Key cachedPieZeroKey = KeyBindsController.DEFAULT_PIE_ZERO_KEY;
	private transient InputConstants.Key cachedBackspaceKey = KeyBindsController.DEFAULT_BACKSPACE_KEY;

	public static ToolXConfig get() {
		if (instance == null) {
			load();
		}
		return instance;
	}

	public static void load() {
		Path path = path();
		ToolXConfig loaded = null;

		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path)) {
				loaded = GSON.fromJson(reader, ToolXConfig.class);
			} catch (IOException | RuntimeException exception) {
				LOGGER.warn("Could not read {}", path, exception);
			}
		}

		instance = loaded != null ? loaded : new ToolXConfig();
		instance.flightSpeed = sanitizeFlightSpeed(instance.flightSpeed);
		if (instance.thinModeKey == null || instance.thinModeKey.isBlank()) {
			instance.thinModeKey = InputConstants.UNKNOWN.getName();
		}
		if (instance.eyeMeasurementKey == null || instance.eyeMeasurementKey.isBlank()) {
			instance.eyeMeasurementKey = InputConstants.UNKNOWN.getName();
		}
		if (!Double.isFinite(instance.eyeMeasurementHudX)) {
			instance.eyeMeasurementHudX = 0.0;
		} else {
			instance.eyeMeasurementHudX = Math.clamp(instance.eyeMeasurementHudX, 0.0, 1.0);
		}
		if (!Double.isFinite(instance.eyeMeasurementHudY)) {
			instance.eyeMeasurementHudY = 0.5;
		} else {
			instance.eyeMeasurementHudY = Math.clamp(instance.eyeMeasurementHudY, 0.0, 1.0);
		}
		if (instance.pieZeroKey == null || instance.pieZeroKey.isBlank()) {
			instance.pieZeroKey = KeyBindsController.DEFAULT_PIE_ZERO_KEY.getName();
		}
		if (instance.backspaceKey == null || instance.backspaceKey.isBlank()) {
			instance.backspaceKey = KeyBindsController.DEFAULT_BACKSPACE_KEY.getName();
		}
		instance.thinCCounterX = sanitizeThinCounterX(instance.thinCCounterX);
		instance.thinCCounterY = sanitizeOptionalAxis(instance.thinCCounterY);
		instance.thinECounterX = sanitizeThinCounterX(instance.thinECounterX);
		instance.thinECounterY = sanitizeOptionalAxis(instance.thinECounterY);
		instance.thinPieX = sanitizeOptionalAxis(instance.thinPieX);
		instance.thinPieY = sanitizeOptionalAxis(instance.thinPieY);
		instance.eyeMeasurementSensitivity = sanitizeEyeSensitivity(instance.eyeMeasurementSensitivity);
		instance.eyeZoomBoxX = sanitizeOptionalAxis(instance.eyeZoomBoxX);
		instance.eyeZoomBoxY = sanitizeOptionalAxis(instance.eyeZoomBoxY);
		instance.timerHudX = Double.isFinite(instance.timerHudX) ? Math.clamp(instance.timerHudX, 0.0, 1.0) : 1.0;
		instance.timerHudY = Double.isFinite(instance.timerHudY) ? Math.clamp(instance.timerHudY, 0.0, 1.0) : 0.5;
		instance.refreshCachedKeys();
	}

	private static int sanitizeFlightSpeed(int value) {
		return Math.clamp(value, 1, 10);
	}

	private static double sanitizeEyeSensitivity(double value) {
		if (!Double.isFinite(value) || value <= 0.0) {
			return DEFAULT_EYE_SENSITIVITY;
		}
		return Math.clamp(value, MIN_EYE_SENSITIVITY, MAX_EYE_SENSITIVITY);
	}

	private static double sanitizeThinCounterX(double value) {
		if (!Double.isFinite(value)) {
			return ThinModeHud.LEFT_STRIP_SNAP;
		}
		if (Math.abs(value - ThinModeHud.RIGHT_STRIP_SNAP) < 0.001) {
			return ThinModeHud.RIGHT_STRIP_SNAP;
		}
		if (value < 0.0) {
			return ThinModeHud.LEFT_STRIP_SNAP;
		}
		return Math.clamp(value, 0.0, 1.0);
	}

	private static double sanitizeOptionalAxis(double value) {
		if (!Double.isFinite(value) || value < 0.0) {
			return -1.0;
		}
		return Math.clamp(value, 0.0, 1.0);
	}

	private void refreshCachedKeys() {
		this.cachedThinModeKey = parseKey(this.thinModeKey);
		this.cachedEyeMeasurementKey = parseKey(this.eyeMeasurementKey);
		this.cachedPieZeroKey = parseKey(this.pieZeroKey);
		this.cachedBackspaceKey = parseKey(this.backspaceKey);
	}

	public InputConstants.Key thinModeKey() {
		return this.cachedThinModeKey != null ? this.cachedThinModeKey : InputConstants.UNKNOWN;
	}

	public void setThinModeKey(InputConstants.Key key) {
		InputConstants.Key resolved = key != null ? key : InputConstants.UNKNOWN;
		this.thinModeKey = resolved.getName();
		this.cachedThinModeKey = resolved;
	}

	public InputConstants.Key eyeMeasurementKey() {
		return this.cachedEyeMeasurementKey != null ? this.cachedEyeMeasurementKey : InputConstants.UNKNOWN;
	}

	public void setEyeMeasurementKey(InputConstants.Key key) {
		InputConstants.Key resolved = key != null ? key : InputConstants.UNKNOWN;
		this.eyeMeasurementKey = resolved.getName();
		this.cachedEyeMeasurementKey = resolved;
	}

	public InputConstants.Key pieZeroKey() {
		return this.cachedPieZeroKey != null ? this.cachedPieZeroKey : KeyBindsController.DEFAULT_PIE_ZERO_KEY;
	}

	public void setPieZeroKey(InputConstants.Key key) {
		InputConstants.Key resolved = key != null ? key : InputConstants.UNKNOWN;
		this.pieZeroKey = resolved.getName();
		this.cachedPieZeroKey = resolved;
	}

	public InputConstants.Key backspaceKey() {
		return this.cachedBackspaceKey != null ? this.cachedBackspaceKey : KeyBindsController.DEFAULT_BACKSPACE_KEY;
	}

	public void setBackspaceKey(InputConstants.Key key) {
		InputConstants.Key resolved = key != null ? key : InputConstants.UNKNOWN;
		this.backspaceKey = resolved.getName();
		this.cachedBackspaceKey = resolved;
	}

	private static InputConstants.Key parseKey(String name) {
		if (name == null || name.isBlank()) {
			return InputConstants.UNKNOWN;
		}
		try {
			return InputConstants.getKey(name);
		} catch (IllegalArgumentException exception) {
			return InputConstants.UNKNOWN;
		}
	}

	public void save() {
		Path path = path();

		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException exception) {
			LOGGER.warn("Could not save {}", path, exception);
		}
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("toolx.json");
	}
}
