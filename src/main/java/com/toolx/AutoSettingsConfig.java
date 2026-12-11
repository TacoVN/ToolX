package com.toolx;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AutoSettingsConfig {
	private static final Logger LOGGER = LoggerFactory.getLogger("ToolX");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static AutoSettingsConfig instance;
	private static long lastLoadedModifiedMs = -1L;

	public static final class OptionEntry {
		public boolean enabled;
		public @Nullable JsonElement value;

		public OptionEntry() {
		}

		public OptionEntry(boolean enabled, @Nullable JsonElement value) {
			this.enabled = enabled;
			this.value = value;
		}
	}

	public boolean enabled = false;
	public Map<String, OptionEntry> options = new LinkedHashMap<>();

	public static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve("toolx_auto_settings.json");
	}

	public static AutoSettingsConfig get() {
		if (instance == null) {
			load();
		}
		return instance;
	}

	public static void reloadIfModified() {
		Path path = configPath();
		if (instance == null) {
			load();
			return;
		}
		if (!Files.exists(path)) {
			return;
		}
		try {
			long modified = Files.getLastModifiedTime(path).toMillis();
			if (modified != lastLoadedModifiedMs) {
				load();
			}
		} catch (IOException ignored) {
		}
	}

	public static void load() {
		Path path = configPath();
		AutoSettingsConfig loaded = null;
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path)) {
				loaded = GSON.fromJson(reader, AutoSettingsConfig.class);
			} catch (Exception e) {
				LOGGER.warn("Failed to read ToolX Auto Settings config, using defaults.", e);
			}
		}

		instance = loaded != null ? loaded : new AutoSettingsConfig();
		if (instance.options == null) {
			instance.options = new LinkedHashMap<>();
		} else {
			instance.options.values().removeIf(entry -> entry == null);
		}
		updateLastModified(path);
	}

	public void save() {
		Path path = configPath();
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(this, writer);
			}
			updateLastModified(path);
		} catch (IOException e) {
			LOGGER.warn("Failed to save ToolX Auto Settings config.", e);
		}
	}

	private static void updateLastModified(Path path) {
		try {
			lastLoadedModifiedMs = Files.exists(path) ? Files.getLastModifiedTime(path).toMillis() : -1L;
		} catch (IOException e) {
			lastLoadedModifiedMs = -1L;
		}
	}
}
