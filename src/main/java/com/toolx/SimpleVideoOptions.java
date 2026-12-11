package com.toolx;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;

public final class SimpleVideoOptions {
	public record Entry(String id, OptionInstance<?> option) {
	}

	private SimpleVideoOptions() {
	}

	public static List<Entry> displayEntries(Options options) {
		return List.of(
			new Entry("framerateLimit", options.framerateLimit()),
			new Entry("gamma", options.gamma()),
			new Entry("guiScale", options.guiScale())
		);
	}

	public static List<Entry> qualityEntries(Options options) {
		return List.of(
			new Entry("renderDistance", options.renderDistance()),
			new Entry("simulationDistance", options.simulationDistance()),
			new Entry("entityDistanceScaling", options.entityDistanceScaling()),
			new Entry("particles", options.particles())
		);
	}

	public static OptionInstance<?>[] toOptionArray(List<Entry> entries) {
		OptionInstance<?>[] array = new OptionInstance<?>[entries.size()];
		for (int i = 0; i < entries.size(); i++) {
			array[i] = entries.get(i).option();
		}
		return array;
	}

	public static List<Entry> allEntries(Options options) {
		List<Entry> display = displayEntries(options);
		List<Entry> quality = qualityEntries(options);
		List<Entry> all = new ArrayList<>(display.size() + quality.size());
		all.addAll(display);
		all.addAll(quality);
		return all;
	}
}
