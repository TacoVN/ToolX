package com.toolx.gui;

import com.toolx.AutoSettingsConfig;
import com.toolx.AutoSettingsController;
import com.toolx.AutoSettingsController.OptionSpec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class AutoSettingsScreen extends OptionsSubScreen {
	private static final Component TITLE = Component.literal("Auto Settings");
	private static final int ROW_WIDTH = 310;
	private static final int VALUE_WIDTH = 75;
	private static final int VALUE_GAP = 5;
	private static final int TOGGLE_WIDTH = 50;
	private static final int SINGLE_CONTROL_WIDTH = VALUE_WIDTH + VALUE_GAP + TOGGLE_WIDTH;
	private static final int LABEL_MAX_WIDTH = ROW_WIDTH - SINGLE_CONTROL_WIDTH - 8;

	private AutoOptionsList autoList;
	private @Nullable Button resetDefaultButton;

	public AutoSettingsScreen(Screen lastScreen, Options options) {
		super(lastScreen, options, TITLE);
	}

	@Override
	protected void addContents() {
		this.autoList = this.layout.addToContents(new AutoOptionsList(this.minecraft, this.width, this));
		this.list = this.autoList;
		this.addOptions();
	}

	@Override
	protected void addOptions() {
		AutoSettingsController.ensureAllOptionsInitialized(this.minecraft);
		this.rebuildEntries();
	}

	private void rebuildEntries() {
		if (this.autoList == null) {
			return;
		}
		this.autoList.clearAllEntries();

		AutoSettingsConfig config = AutoSettingsConfig.get();
		String currentCategory = "General";
		this.autoList.addCompactHeader(
			Component.literal(currentCategory).withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD)
		);
		this.addTopMasterRows(config);

		List<OptionSpec> specs = AutoSettingsController.buildOptionSpecs(this.minecraft);
		for (OptionSpec spec : specs) {
			String cat = spec.category();
			if (!cat.isEmpty() && !cat.equals(currentCategory)) {
				currentCategory = cat;
				this.autoList.addCompactHeader(
					Component.literal(currentCategory).withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD)
				);
			}

			AutoSettingsConfig.OptionEntry entry = config.options.computeIfAbsent(
				spec.id(),
				ignored -> new AutoSettingsConfig.OptionEntry(false, spec.captureFromMinecraft(this.minecraft))
			);
			this.autoList.addDualRow(spec, entry, config);
		}
	}

	private void addTopMasterRows(AutoSettingsConfig config) {
		CycleButton<Boolean> masterToggle = CycleButton.onOffBuilder(config.enabled)
			.displayOnlyValue()
			.create(0, 0, SINGLE_CONTROL_WIDTH, 20, Component.empty(), (btn, val) -> {
				config.enabled = val;
				config.save();
				this.updateResetButtonState();
			});
		this.autoList.addLabeledRow(Component.literal("Use Auto Settings"), masterToggle);

		this.resetDefaultButton = Button.builder(Component.translatable("controls.reset"), btn -> {
			AutoSettingsController.resetToDefault(this.minecraft);
			this.rebuildEntries();
		}).bounds(0, 0, SINGLE_CONTROL_WIDTH, 20).build();
		this.autoList.addLabeledRow(Component.literal("Reset to Default"), this.resetDefaultButton);
		this.updateResetButtonState();
	}

	private void updateResetButtonState() {
		if (this.resetDefaultButton != null) {
			this.resetDefaultButton.active = AutoSettingsController.canResetToDefault(AutoSettingsConfig.get());
		}
	}

	@Override
	public void removed() {
		AutoSettingsConfig.get().save();
		super.removed();
	}

	private static String fitLabel(Font font, Component label, int maxWidth) {
		String raw = label.getString();
		if (font.width(raw) <= maxWidth) {
			return raw;
		}
		String ellipsis = "...";
		int ellipsisW = font.width(ellipsis);
		if (maxWidth <= ellipsisW) {
			return ellipsis;
		}
		return font.plainSubstrByWidth(raw, maxWidth - ellipsisW) + ellipsis;
	}

	private final class AutoOptionsList extends OptionsList {
		private static final int HEADER_HEIGHT_PX = 14;
		private static final int HEADER_TEXT_OFFSET = -4;
		private static final int FIRST_HEADER_TEXT_OFFSET = -3;
		private final OptionsSubScreen screen;
		private boolean firstHeader = true;

		private AutoOptionsList(Minecraft minecraft, int width, OptionsSubScreen screen) {
			super(minecraft, width, screen);
			this.screen = screen;
		}

		private void clearAllEntries() {
			this.clearEntries();
			this.firstHeader = true;
		}

		private void addCompactHeader(Component text) {
			boolean first = this.firstHeader;
			this.addEntry(new HeaderEntry(text, first), HEADER_HEIGHT_PX);
			this.firstHeader = false;
		}

		private void addLabeledRow(Component label, AbstractWidget control) {
			this.addEntry(new SingleLabeledEntry(label, control));
		}

		private void addDualRow(OptionSpec spec, AutoSettingsConfig.OptionEntry entry, AutoSettingsConfig config) {
			this.addEntry(new DualRowEntry(spec, entry, config));
		}

		private final class HeaderEntry extends OptionsList.AbstractEntry {
			private final FocusableTextWidget widget;
			private final boolean first;

			private HeaderEntry(Component text, boolean first) {
				this.first = first;
				this.widget = FocusableTextWidget.builder(text, AutoOptionsList.this.screen.getFont())
					.alwaysShowBorder(false)
					.backgroundFill(FocusableTextWidget.BackgroundFill.ON_FOCUS)
					.build();
			}

			@Override
			public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
				int offset = this.first ? FIRST_HEADER_TEXT_OFFSET : HEADER_TEXT_OFFSET;
				this.widget.setPosition(
					AutoOptionsList.this.screen.width / 2 - this.widget.getWidth() / 2,
					this.getContentY() + offset
				);
				this.widget.extractRenderState(graphics);
			}

			@Override
			public List<? extends GuiEventListener> children() {
				return List.of(this.widget);
			}

			@Override
			public List<? extends NarratableEntry> narratables() {
				return List.of(this.widget);
			}
		}

		private final class SingleLabeledEntry extends OptionsList.AbstractEntry {
			private final Component label;
			private final AbstractWidget control;

			private SingleLabeledEntry(Component label, AbstractWidget control) {
				this.label = label;
				this.control = control;
			}

			@Override
			public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
				int rowLeft = AutoOptionsList.this.screen.width / 2 - ROW_WIDTH / 2;
				int y = this.getContentY();
				Font font = AutoOptionsList.this.minecraft.font;
				String text = fitLabel(font, this.label, LABEL_MAX_WIDTH);
				graphics.text(font, text, rowLeft, y + (20 - 9) / 2, -1);

				this.control.setPosition(rowLeft + ROW_WIDTH - SINGLE_CONTROL_WIDTH, y);
				this.control.extractRenderState(graphics);
			}

			@Override
			public List<? extends GuiEventListener> children() {
				return List.of(this.control);
			}

			@Override
			public List<? extends NarratableEntry> narratables() {
				return List.of(this.control);
			}
		}

		private final class DualRowEntry extends OptionsList.AbstractEntry {
			private final OptionSpec spec;
			private final AutoSettingsConfig.OptionEntry entry;
			private final AutoSettingsConfig config;
			private AbstractWidget valueWidget;
			private final CycleButton<Boolean> enabledToggle;

			private DualRowEntry(OptionSpec spec, AutoSettingsConfig.OptionEntry entry, AutoSettingsConfig config) {
				this.spec = spec;
				this.entry = entry;
				this.config = config;
				this.valueWidget = this.buildValueWidget();
				this.enabledToggle = CycleButton.onOffBuilder(entry.enabled)
					.displayOnlyValue()
					.create(0, 0, TOGGLE_WIDTH, 20, Component.empty(), (button, val) -> {
						this.entry.enabled = val;
						this.config.save();
						this.valueWidget = this.buildValueWidget();
						AutoSettingsScreen.this.updateResetButtonState();
					});
			}

			private AbstractWidget buildValueWidget() {
				return this.spec.createValueWidget(
					AutoOptionsList.this.minecraft,
					this.config,
					this.entry,
					VALUE_WIDTH
				);
			}

			@Override
			public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
				int rowLeft = AutoOptionsList.this.screen.width / 2 - ROW_WIDTH / 2;
				int y = this.getContentY();
				Font font = AutoOptionsList.this.minecraft.font;
				String label = fitLabel(font, this.spec.displayLabel(), LABEL_MAX_WIDTH);
				graphics.text(font, label, rowLeft, y + (20 - 9) / 2, -1);

				int valueX = rowLeft + ROW_WIDTH - SINGLE_CONTROL_WIDTH;
				this.valueWidget.setPosition(valueX, y);
				this.valueWidget.extractRenderState(graphics);

				this.enabledToggle.setPosition(rowLeft + ROW_WIDTH - TOGGLE_WIDTH, y);
				this.enabledToggle.extractRenderState(graphics);
			}

			@Override
			public List<? extends GuiEventListener> children() {
				return List.of(this.valueWidget, this.enabledToggle);
			}

			@Override
			public List<? extends NarratableEntry> narratables() {
				return List.of(this.valueWidget, this.enabledToggle);
			}
		}
	}
}
