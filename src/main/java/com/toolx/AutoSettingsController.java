package com.toolx;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.toolx.mixin.KeyMappingAccessor;
import com.toolx.mixin.OptionInstanceAccessor;
import com.toolx.mixin.ProfilerPieChartAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import org.jspecify.annotations.Nullable;

public final class AutoSettingsController {
	public static final Component OFF_VALUE_TEXT = Component.literal("-");

	public interface OptionSpec {
		String id();

		String category();

		Component displayLabel();

		void ensureDefault(Minecraft minecraft, AutoSettingsConfig config);

		AbstractWidget createValueWidget(
			Minecraft minecraft,
			AutoSettingsConfig config,
			AutoSettingsConfig.OptionEntry entry,
			int width
		);

		void applyToMinecraft(Minecraft minecraft, JsonElement value);

		JsonElement captureFromMinecraft(Minecraft minecraft);

		default boolean isPostJoinState() {
			return false;
		}
	}

	private static @Nullable String activeWorldName;
	private static @Nullable String cachedPreviousWorldName;
	private static final Map<String, JsonElement> PREVIOUS_WORLD_CACHE = new LinkedHashMap<>();

	private static final Map<String, JsonElement> PENDING_POST_JOIN_VALUES = new LinkedHashMap<>();
	private static @Nullable String lastLevelPostJoinWorld;
	private static final Map<String, JsonElement> LAST_LEVEL_POST_JOIN_STATES = new LinkedHashMap<>();

	private AutoSettingsController() {
	}

	public static List<OptionSpec> buildOptionSpecs(Minecraft minecraft) {
		Options options = minecraft.options;
		List<OptionSpec> list = new ArrayList<>();

		// General
		list.add(vanillaOption("fov", "General", options.fov()));
		list.add(vanillaOption("showSubtitles", "General", options.showSubtitles()));
		list.add(perspectiveOption());
		list.add(toggleKeyOption("sprintToggled", "General", "Sprint Toggled", () -> minecraft.options.keySprint));

		// Video Settings (synced 1:1 with Simple Mode's 7 streamlined options)
		for (SimpleVideoOptions.Entry entry : SimpleVideoOptions.allEntries(options)) {
			list.add(vanillaOption(entry.id(), "Video Settings", entry.option()));
		}

		// F3
		list.add(debugEntryOption("hitboxes", "F3", "Hitboxes", DebugScreenEntries.ENTITY_HITBOXES));
		list.add(debugEntryOption("chunkBorders", "F3", "Chunk Borders", DebugScreenEntries.CHUNK_BORDERS));
		list.add(pieDirectoryOption());

		return list;
	}

	public static boolean canResetToDefault(AutoSettingsConfig config) {
		if (config.enabled) {
			return true;
		}
		for (AutoSettingsConfig.OptionEntry entry : config.options.values()) {
			if (entry != null && entry.enabled) {
				return true;
			}
		}
		return false;
	}

	public static void resetToDefault(Minecraft minecraft) {
		AutoSettingsConfig config = AutoSettingsConfig.get();
		config.enabled = false;
		config.options.clear();
		ensureAllOptionsInitialized(minecraft);
		config.save();
	}

	public static AutoSettingsConfig ensureAllOptionsInitialized(Minecraft minecraft) {
		AutoSettingsConfig.reloadIfModified();
		AutoSettingsConfig config = AutoSettingsConfig.get();
		boolean dirty = false;
		List<OptionSpec> specs = buildOptionSpecs(minecraft);
		Set<String> validIds = new HashSet<>(specs.size());
		for (OptionSpec spec : specs) {
			validIds.add(spec.id());
		}
		if (config.options.keySet().retainAll(validIds)) {
			dirty = true;
		}
		for (OptionSpec spec : specs) {
			if (!config.options.containsKey(spec.id()) || config.options.get(spec.id()).value == null) {
				spec.ensureDefault(minecraft, config);
				dirty = true;
			}
		}
		if (dirty) {
			config.save();
		}
		return config;
	}

	public static void onSingleplayerWorldLoad(@Nullable Minecraft minecraft, @Nullable String levelId, boolean newWorld) {
		if (minecraft == null || minecraft.options == null || levelId == null) {
			return;
		}
		AutoSettingsConfig config = ensureAllOptionsInitialized(minecraft);
		PENDING_POST_JOIN_VALUES.clear();

		if (!config.enabled) {
			lastLevelPostJoinWorld = null;
			LAST_LEVEL_POST_JOIN_STATES.clear();
			activeWorldName = levelId;
			return;
		}

		List<OptionSpec> specs = buildOptionSpecs(minecraft);
		if (!newWorld) {
			if (levelId.equals(cachedPreviousWorldName) && !PREVIOUS_WORLD_CACHE.isEmpty()) {
				restoreCachedWorldSettings(minecraft, specs);
				cachedPreviousWorldName = null;
				PREVIOUS_WORLD_CACHE.clear();
			}
			lastLevelPostJoinWorld = null;
			LAST_LEVEL_POST_JOIN_STATES.clear();
			activeWorldName = levelId;
			return;
		}

		if (activeWorldName != null) {
			cachedPreviousWorldName = activeWorldName;
			PREVIOUS_WORLD_CACHE.clear();
			boolean usePostJoinSnapshot = activeWorldName.equals(lastLevelPostJoinWorld);
			for (OptionSpec spec : specs) {
				JsonElement captured = (usePostJoinSnapshot && spec.isPostJoinState() && LAST_LEVEL_POST_JOIN_STATES.containsKey(spec.id()))
					? LAST_LEVEL_POST_JOIN_STATES.get(spec.id())
					: spec.captureFromMinecraft(minecraft);
				PREVIOUS_WORLD_CACHE.put(spec.id(), captured);
			}
		} else {
			cachedPreviousWorldName = null;
			PREVIOUS_WORLD_CACHE.clear();
		}
		lastLevelPostJoinWorld = null;
		LAST_LEVEL_POST_JOIN_STATES.clear();
		activeWorldName = levelId;

		for (OptionSpec spec : specs) {
			AutoSettingsConfig.OptionEntry entry = config.options.get(spec.id());
			if (entry == null || !entry.enabled || entry.value == null) {
				continue;
			}
			if (spec.isPostJoinState()) {
				PENDING_POST_JOIN_VALUES.put(spec.id(), entry.value);
				continue;
			}
			spec.applyToMinecraft(minecraft, entry.value);
		}
		minecraft.options.save();
		minecraft.debugEntries.save();
	}

	public static void onClientLevelJoined(@Nullable Minecraft minecraft) {
		if (minecraft == null || minecraft.options == null) {
			return;
		}
		AutoSettingsConfig config = AutoSettingsConfig.get();
		if (!config.enabled) {
			PENDING_POST_JOIN_VALUES.clear();
			return;
		}

		if (!PENDING_POST_JOIN_VALUES.isEmpty()) {
			Map<String, JsonElement> toApply = new LinkedHashMap<>(PENDING_POST_JOIN_VALUES);
			PENDING_POST_JOIN_VALUES.clear();
			Map<String, OptionSpec> byId = new HashMap<>();
			for (OptionSpec spec : buildOptionSpecs(minecraft)) {
				byId.put(spec.id(), spec);
			}
			for (Map.Entry<String, JsonElement> pending : toApply.entrySet()) {
				OptionSpec spec = byId.get(pending.getKey());
				if (spec != null && pending.getValue() != null) {
					spec.applyToMinecraft(minecraft, pending.getValue());
				}
			}
		}
	}

	public static void onDisconnect(@Nullable Minecraft minecraft) {
		PENDING_POST_JOIN_VALUES.clear();
		if (minecraft != null && minecraft.level != null && minecraft.options != null && activeWorldName != null) {
			lastLevelPostJoinWorld = activeWorldName;
			LAST_LEVEL_POST_JOIN_STATES.clear();
			for (OptionSpec spec : buildOptionSpecs(minecraft)) {
				if (spec.isPostJoinState()) {
					LAST_LEVEL_POST_JOIN_STATES.put(spec.id(), spec.captureFromMinecraft(minecraft));
				}
			}
		}
	}

	private static void restoreCachedWorldSettings(Minecraft minecraft, List<OptionSpec> specs) {
		Map<String, OptionSpec> byId = new HashMap<>();
		for (OptionSpec spec : specs) {
			byId.put(spec.id(), spec);
		}
		for (Map.Entry<String, JsonElement> cached : PREVIOUS_WORLD_CACHE.entrySet()) {
			OptionSpec spec = byId.get(cached.getKey());
			if (spec == null || cached.getValue() == null) {
				continue;
			}
			if (spec.isPostJoinState()) {
				PENDING_POST_JOIN_VALUES.put(spec.id(), cached.getValue());
				continue;
			}
			spec.applyToMinecraft(minecraft, cached.getValue());
		}
		minecraft.options.save();
		minecraft.debugEntries.save();
	}

	private static <T> OptionSpec vanillaOption(String id, String category, OptionInstance<T> live) {
		@SuppressWarnings("unchecked")
		OptionInstanceAccessor<T> accessor = (OptionInstanceAccessor<T>) (Object) live;
		Component caption = accessor.toolx$getCaption();
		return new OptionSpec() {
			@Override
			public String id() {
				return id;
			}

			@Override
			public String category() {
				return category;
			}

			@Override
			public Component displayLabel() {
				return caption;
			}

			@Override
			public void ensureDefault(Minecraft minecraft, AutoSettingsConfig config) {
				AutoSettingsConfig.OptionEntry entry = config.options.get(id);
				JsonElement encoded = this.captureFromMinecraft(minecraft);
				if (entry == null) {
					config.options.put(id, new AutoSettingsConfig.OptionEntry(false, encoded));
				} else if (entry.value == null) {
					entry.value = encoded;
				}
			}

			@Override
			public AbstractWidget createValueWidget(
				Minecraft minecraft,
				AutoSettingsConfig config,
				AutoSettingsConfig.OptionEntry entry,
				int width
			) {
				String rawCaptionStr = caption.getString();
				Function<T, Component> liveToString = accessor.toolx$getToString();
				T currentValue = decodeValue(live.codec(), entry.value, live.get());

				if (live.values() instanceof OptionInstance.CycleableValueSet<T> cycleSet) {
					CycleButton.Builder<T> builder = CycleButton.builder(
						val -> entry.enabled ? extractValueText(liveToString.apply(val), rawCaptionStr) : OFF_VALUE_TEXT,
						currentValue
					);
					builder.displayOnlyValue();
					builder.withValues(cycleSet.valueListSupplier());
					CycleButton<T> button = builder.create(
						0,
						0,
						width,
						20,
						Component.empty(),
						(btn, newVal) -> {
							entry.value = encodeValue(live.codec(), newVal);
							config.save();
						}
					);
					button.active = entry.enabled;
					return button;
				}

				OptionInstance<T> shadow = new OptionInstance<>(
					rawCaptionStr,
					OptionInstance.noTooltip(),
					(ignored, val) -> entry.enabled ? extractValueText(liveToString.apply(val), rawCaptionStr) : OFF_VALUE_TEXT,
					live.values(),
					live.codec(),
					currentValue,
					newVal -> {
						entry.value = encodeValue(live.codec(), newVal);
						config.save();
					}
				);
				AbstractWidget slider = shadow.createButton(minecraft.options, 0, 0, width);
				slider.active = entry.enabled;
				return slider;
			}

			@Override
			public void applyToMinecraft(Minecraft minecraft, JsonElement value) {
				T decoded = decodeValue(live.codec(), value, null);
				if (decoded != null) {
					live.set(decoded);
				}
			}

			@Override
			public JsonElement captureFromMinecraft(Minecraft minecraft) {
				return encodeValue(live.codec(), live.get());
			}
		};
	}

	private static Component extractValueText(Component formatted, String rawCaptionStr) {
		String raw = formatted.getString();
		String prefix = rawCaptionStr + ": ";
		if (raw.startsWith(prefix)) {
			return Component.literal(raw.substring(prefix.length()));
		}
		int sep = raw.indexOf(": ");
		if (sep >= 0 && sep + 2 < raw.length()) {
			return Component.literal(raw.substring(sep + 2));
		}
		return formatted;
	}

	private static OptionSpec booleanOption(
		String id,
		String category,
		String label,
		Supplier<Boolean> getter,
		Consumer<Boolean> setter,
		boolean postJoin
	) {
		Component labelComponent = Component.literal(label);
		return new OptionSpec() {
			@Override
			public String id() {
				return id;
			}

			@Override
			public String category() {
				return category;
			}

			@Override
			public Component displayLabel() {
				return labelComponent;
			}

			@Override
			public boolean isPostJoinState() {
				return postJoin;
			}

			@Override
			public void ensureDefault(Minecraft minecraft, AutoSettingsConfig config) {
				AutoSettingsConfig.OptionEntry entry = config.options.get(id);
				JsonElement encoded = this.captureFromMinecraft(minecraft);
				if (entry == null) {
					config.options.put(id, new AutoSettingsConfig.OptionEntry(false, encoded));
				} else if (entry.value == null) {
					entry.value = encoded;
				}
			}

			@Override
			public AbstractWidget createValueWidget(
				Minecraft minecraft,
				AutoSettingsConfig config,
				AutoSettingsConfig.OptionEntry entry,
				int width
			) {
				if (!entry.enabled) {
					Button disabled = Button.builder(OFF_VALUE_TEXT, b -> {}).bounds(0, 0, width, 20).build();
					disabled.active = false;
					return disabled;
				}
				boolean current = entry.value != null && entry.value.isJsonPrimitive()
					? entry.value.getAsBoolean()
					: Boolean.TRUE.equals(getter.get());
				return CycleButton.onOffBuilder(current)
					.displayOnlyValue()
					.create(0, 0, width, 20, Component.empty(), (button, val) -> {
						entry.value = new JsonPrimitive(val);
						config.save();
					});
			}

			@Override
			public void applyToMinecraft(Minecraft minecraft, JsonElement value) {
				if (value.isJsonPrimitive()) {
					setter.accept(value.getAsBoolean());
				}
			}

			@Override
			public JsonElement captureFromMinecraft(Minecraft minecraft) {
				return new JsonPrimitive(Boolean.TRUE.equals(getter.get()));
			}
		};
	}

	private static OptionSpec debugEntryOption(
		String id,
		String category,
		String label,
		ResourceKey<DebugScreenEntry> key
	) {
		return booleanOption(
			id,
			category,
			label,
			() -> {
				DebugScreenEntryList entries = Minecraft.getInstance().debugEntries;
				return entries != null && entries.isCurrentlyEnabled(key);
			},
			val -> {
				DebugScreenEntryList entries = Minecraft.getInstance().debugEntries;
				if (entries != null) {
					entries.setStatus(key, val ? DebugScreenEntryStatus.ALWAYS_ON : DebugScreenEntryStatus.NEVER);
				}
			},
			false
		);
	}

	private static OptionSpec pieDirectoryOption() {
		Component label = Component.literal("Pie Directory");
		return new OptionSpec() {
			@Override
			public String id() {
				return "pieDirectory";
			}

			@Override
			public String category() {
				return "F3";
			}

			@Override
			public Component displayLabel() {
				return label;
			}

			@Override
			public void ensureDefault(Minecraft minecraft, AutoSettingsConfig config) {
				AutoSettingsConfig.OptionEntry entry = config.options.get(this.id());
				JsonElement encoded = this.captureFromMinecraft(minecraft);
				if (entry == null) {
					config.options.put(this.id(), new AutoSettingsConfig.OptionEntry(false, encoded));
				} else if (entry.value == null) {
					entry.value = encoded;
				}
			}

			@Override
			public AbstractWidget createValueWidget(
				Minecraft minecraft,
				AutoSettingsConfig config,
				AutoSettingsConfig.OptionEntry entry,
				int width
			) {
				EditBox box = new EditBox(minecraft.font, 0, 0, width, 20, label);
				box.setMaxLength(160);
				if (!entry.enabled) {
					box.setValue("-");
					box.setEditable(false);
					box.active = false;
					return box;
				}
				String current = entry.value != null && entry.value.isJsonPrimitive()
					? normalizePiePathForConfig(entry.value.getAsString())
					: "root";
				box.setValue(current);
				box.setResponder(raw -> {
					String normalized = normalizePiePathForConfig(raw);
					String prev = entry.value != null && entry.value.isJsonPrimitive()
						? entry.value.getAsString()
						: null;
					if (!normalized.equals(prev)) {
						entry.value = new JsonPrimitive(normalized);
						config.save();
					}
				});
				return box;
			}

			@Override
			public void applyToMinecraft(Minecraft minecraft, JsonElement value) {
				if (minecraft.getDebugOverlay() == null || minecraft.getDebugOverlay().getProfilerPieChart() == null) {
					return;
				}
				String raw = value.isJsonPrimitive() ? value.getAsString() : "root";
				String normalized = normalizePiePathForConfig(raw).replace('.', '\u001e');
				((ProfilerPieChartAccessor) minecraft.getDebugOverlay().getProfilerPieChart()).toolx$setProfilerTreePath(normalized);
			}

			@Override
			public JsonElement captureFromMinecraft(Minecraft minecraft) {
				if (minecraft.getDebugOverlay() != null && minecraft.getDebugOverlay().getProfilerPieChart() != null) {
					String path = ((ProfilerPieChartAccessor) minecraft.getDebugOverlay().getProfilerPieChart()).toolx$getProfilerTreePath();
					if (path != null && !path.isBlank()) {
						return new JsonPrimitive(normalizePiePathForConfig(path.replace('\u001e', '.')));
					}
				}
				return new JsonPrimitive("root");
			}
		};
	}

	private static OptionSpec perspectiveOption() {
		Component label = Component.literal("Perspective");
		return new OptionSpec() {
			@Override
			public String id() {
				return "perspective";
			}

			@Override
			public String category() {
				return "General";
			}

			@Override
			public Component displayLabel() {
				return label;
			}

			@Override
			public boolean isPostJoinState() {
				return true;
			}

			@Override
			public void ensureDefault(Minecraft minecraft, AutoSettingsConfig config) {
				AutoSettingsConfig.OptionEntry entry = config.options.get(this.id());
				JsonElement encoded = this.captureFromMinecraft(minecraft);
				if (entry == null) {
					config.options.put(this.id(), new AutoSettingsConfig.OptionEntry(false, encoded));
				} else if (entry.value == null) {
					entry.value = encoded;
				}
			}

			@Override
			public AbstractWidget createValueWidget(
				Minecraft minecraft,
				AutoSettingsConfig config,
				AutoSettingsConfig.OptionEntry entry,
				int width
			) {
				if (!entry.enabled) {
					Button disabled = Button.builder(OFF_VALUE_TEXT, b -> {}).bounds(0, 0, width, 20).build();
					disabled.active = false;
					return disabled;
				}
				CameraType current = parseCameraType(entry.value, minecraft.options.getCameraType());
				return CycleButton.<CameraType>builder(AutoSettingsController::cameraTypeLabel, current)
					.displayOnlyValue()
					.withValues(CameraType.values())
					.create(0, 0, width, 20, Component.empty(), (button, val) -> {
						entry.value = new JsonPrimitive(val.name());
						config.save();
					});
			}

			@Override
			public void applyToMinecraft(Minecraft minecraft, JsonElement value) {
				minecraft.options.setCameraType(parseCameraType(value, minecraft.options.getCameraType()));
			}

			@Override
			public JsonElement captureFromMinecraft(Minecraft minecraft) {
				return new JsonPrimitive(minecraft.options.getCameraType().name());
			}
		};
	}

	private static OptionSpec toggleKeyOption(
		String id,
		String category,
		String label,
		Supplier<KeyMapping> mappingSupplier
	) {
		return booleanOption(
			id,
			category,
			label,
			() -> mappingSupplier.get().isDown(),
			val -> ((KeyMappingAccessor) mappingSupplier.get()).toolx$setIsDown(val),
			true
		);
	}

	private static String normalizePiePathForConfig(@Nullable String raw) {
		if (raw == null || raw.isBlank()) {
			return "root";
		}
		String cleaned = raw.trim().replace('\u001e', '.');
		if (cleaned.startsWith("[0]")) {
			cleaned = cleaned.substring(3).trim();
		}
		String[] parts = cleaned.split("\\.");
		StringBuilder out = new StringBuilder();
		for (String part : parts) {
			String seg = part.trim();
			if (seg.isEmpty()) {
				continue;
			}
			if (out.isEmpty()) {
				if (!"root".equals(seg)) {
					out.append("root.");
				}
				out.append(seg);
			} else {
				out.append('.').append(seg);
			}
		}
		return out.isEmpty() ? "root" : out.toString();
	}

	private static CameraType parseCameraType(@Nullable JsonElement el, CameraType fallback) {
		if (el == null || !el.isJsonPrimitive()) {
			return fallback;
		}
		if (el.getAsJsonPrimitive().isNumber()) {
			int idx = el.getAsInt();
			CameraType[] values = CameraType.values();
			return idx >= 0 && idx < values.length ? values[idx] : fallback;
		}
		String raw = el.getAsString().toUpperCase(Locale.ROOT);
		for (CameraType type : CameraType.values()) {
			if (type.name().equals(raw)) {
				return type;
			}
		}
		return fallback;
	}

	private static Component cameraTypeLabel(CameraType type) {
		return switch (type) {
			case FIRST_PERSON -> Component.literal("1st Person");
			case THIRD_PERSON_BACK -> Component.literal("3rd Person (Back)");
			case THIRD_PERSON_FRONT -> Component.literal("3rd Person (Front)");
		};
	}

	private static <T> JsonElement encodeValue(Codec<T> codec, T value) {
		return codec.encodeStart(JsonOps.INSTANCE, value).result().orElseGet(() -> new JsonPrimitive(String.valueOf(value)));
	}

	private static <T> T decodeValue(Codec<T> codec, @Nullable JsonElement el, T fallback) {
		if (el == null || el.isJsonNull()) {
			return fallback;
		}
		return codec.parse(JsonOps.INSTANCE, el).result().orElse(fallback);
	}
}
