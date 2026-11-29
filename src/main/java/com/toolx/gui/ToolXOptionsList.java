package com.toolx.gui;

import com.mojang.blaze3d.platform.InputConstants;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public class ToolXOptionsList extends OptionsList {
	private static final int HEADER_HEIGHT = 14;
	private static final int HEADER_TEXT_OFFSET = -4;
	private static final int FIRST_HEADER_TEXT_OFFSET = -3;
	private final OptionsSubScreen screen;
	private boolean firstHeader = true;

	public ToolXOptionsList(Minecraft minecraft, int width, OptionsSubScreen screen) {
		super(minecraft, width, screen);
		this.screen = screen;
	}

	@Override
	public void addHeader(Component text) {
		boolean first = this.firstHeader;
		this.addEntry(new CompactHeaderEntry(text, first), HEADER_HEIGHT);
		this.firstHeader = false;
	}

	public void addKeyBind(
		Component label,
		InputConstants.Key defaultKey,
		Supplier<InputConstants.Key> getter,
		BooleanSupplier isSelected,
		Runnable onSelect,
		Runnable onReset
	) {
		KeyBindEntry entry = new KeyBindEntry(label, defaultKey, getter, isSelected, onSelect, onReset);
		this.addEntry(entry);
	}

	public void addDoubleInput(
		Component label,
		double defaultValue,
		double minValue,
		double maxValue,
		DoubleSupplier getter,
		DoubleConsumer setter
	) {
		this.addEntry(new DoubleInputEntry(label, defaultValue, minValue, maxValue, getter, setter));
	}

	public void clearInputFocus() {
		for (OptionsList.AbstractEntry child : this.children()) {
			if (child instanceof DoubleInputEntry entry) {
				entry.clearFocus();
			}
		}
	}

	public void refreshKeyBinds() {
		for (OptionsList.AbstractEntry child : this.children()) {
			if (child instanceof KeyBindEntry entry) {
				entry.refreshEntry();
			}
		}
	}

	private static String formatDouble(double value) {
		String text = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
		return text.indexOf('.') < 0 ? text + ".0" : text;
	}

	public final class DoubleInputEntry extends OptionsList.AbstractEntry {
		private static final Component RESET_BUTTON_TITLE = Component.translatable("controls.reset");
		private static final int INVALID_TEXT_COLOR = 0xFFFF5555;
		private final Component label;
		private final double defaultValue;
		private final double minValue;
		private final double maxValue;
		private final DoubleSupplier getter;
		private final DoubleConsumer setter;
		private final EditBox editBox;
		private final Button resetButton;
		private boolean updatingText;
		private boolean wasFocused;

		private DoubleInputEntry(
			Component label,
			double defaultValue,
			double minValue,
			double maxValue,
			DoubleSupplier getter,
			DoubleConsumer setter
		) {
			this.label = label;
			this.defaultValue = defaultValue;
			this.minValue = minValue;
			this.maxValue = maxValue;
			this.getter = getter;
			this.setter = setter;
			this.editBox = new EditBox(ToolXOptionsList.this.minecraft.font, 0, 0, 75, 20, label) {
				@Override
				public boolean keyPressed(KeyEvent event) {
					if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
						DoubleInputEntry.this.normalizeText();
						this.setFocused(false);
						return true;
					}
					return super.keyPressed(event);
				}
			};
			this.editBox.setMaxLength(6);
			this.editBox.setValue(formatDouble(getter.getAsDouble()));
			this.resetButton = Button.builder(RESET_BUTTON_TITLE, button -> this.applyReset())
				.bounds(0, 0, 50, 20)
				.createNarration(defaultNarrationSupplier -> Component.translatable("narrator.controls.reset", label))
				.build();
			this.editBox.setResponder(this::onTextChanged);
			this.updateResetState();
		}

		private void onTextChanged(String raw) {
			if (this.updatingText) {
				return;
			}
			String sanitized = sanitizeDecimalInput(raw);
			if (!sanitized.equals(raw)) {
				this.updatingText = true;
				try {
					this.editBox.setValue(sanitized);
				} finally {
					this.updatingText = false;
				}
			}
			if (sanitized.isEmpty() || ".".equals(sanitized)) {
				this.editBox.setTextColor(INVALID_TEXT_COLOR);
				return;
			}
			try {
				double parsed = Double.parseDouble(sanitized);
				if (Double.isFinite(parsed) && parsed >= this.minValue && parsed <= this.maxValue) {
					this.editBox.setTextColor(EditBox.DEFAULT_TEXT_COLOR);
					if (Math.abs(this.getter.getAsDouble() - parsed) > 1e-5) {
						this.setter.accept(parsed);
					}
					this.updateResetState();
				} else {
					this.editBox.setTextColor(INVALID_TEXT_COLOR);
				}
			} catch (NumberFormatException ignored) {
				this.editBox.setTextColor(INVALID_TEXT_COLOR);
			}
		}

		private static String sanitizeDecimalInput(String raw) {
			StringBuilder sb = new StringBuilder(raw.length());
			boolean hasDot = false;
			for (int i = 0; i < raw.length(); i++) {
				char ch = raw.charAt(i);
				if (ch >= '0' && ch <= '9') {
					sb.append(ch);
				} else if (ch == '.' && !hasDot) {
					hasDot = true;
					sb.append(ch);
				}
			}
			return sb.toString();
		}

		private void normalizeText() {
			String raw = this.editBox.getValue();
			if (!raw.isEmpty() && !".".equals(raw)) {
				try {
					double parsed = Double.parseDouble(raw);
					if (Double.isFinite(parsed)) {
						double clamped = Math.clamp(parsed, this.minValue, this.maxValue);
						if (Math.abs(this.getter.getAsDouble() - clamped) > 1e-5) {
							this.setter.accept(clamped);
						}
					}
				} catch (NumberFormatException ignored) {
				}
			}
			this.editBox.setTextColor(EditBox.DEFAULT_TEXT_COLOR);
			String normalized = formatDouble(this.getter.getAsDouble());
			if (!normalized.equals(this.editBox.getValue())) {
				this.updatingText = true;
				try {
					this.editBox.setValue(normalized);
				} finally {
					this.updatingText = false;
				}
			}
			this.updateResetState();
		}

		private void applyReset() {
			this.setter.accept(this.defaultValue);
			this.editBox.setFocused(false);
			this.editBox.setTextColor(EditBox.DEFAULT_TEXT_COLOR);
			String normalized = formatDouble(this.defaultValue);
			if (!normalized.equals(this.editBox.getValue())) {
				this.updatingText = true;
				try {
					this.editBox.setValue(normalized);
				} finally {
					this.updatingText = false;
				}
			}
			this.updateResetState();
		}

		private void clearFocus() {
			if (this.editBox.isFocused()) {
				this.editBox.setFocused(false);
				this.normalizeText();
			}
		}

		private void updateResetState() {
			this.resetButton.active = Math.abs(this.getter.getAsDouble() - this.defaultValue) > 1e-5;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
			boolean focusedNow = this.editBox.isFocused();
			if (this.wasFocused && !focusedNow) {
				this.normalizeText();
			}
			this.wasFocused = focusedNow;

			int rowLeft = ToolXOptionsList.this.screen.width / 2 - 155;
			int rowRight = rowLeft + 310;
			int widgetY = this.getContentY();

			int resetButtonX = rowRight - this.resetButton.getWidth();
			this.resetButton.setPosition(resetButtonX, widgetY);
			this.resetButton.extractRenderState(graphics, mouseX, mouseY, a);

			int boxX = resetButtonX - 5 - this.editBox.getWidth();
			this.editBox.setX(boxX);
			this.editBox.setY(widgetY);
			this.editBox.extractWidgetRenderState(graphics, mouseX, mouseY, a);

			graphics.text(ToolXOptionsList.this.minecraft.font, this.label, rowLeft, widgetY + (20 - 9) / 2, -1);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of(this.editBox, this.resetButton);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(this.editBox, this.resetButton);
		}
	}

	private final class CompactHeaderEntry extends OptionsList.AbstractEntry {
		private final FocusableTextWidget widget;
		private final boolean first;

		private CompactHeaderEntry(Component text, boolean first) {
			this.first = first;
			this.widget = FocusableTextWidget.builder(text, ToolXOptionsList.this.screen.getFont())
				.alwaysShowBorder(false)
				.backgroundFill(FocusableTextWidget.BackgroundFill.ON_FOCUS)
				.build();
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
			int offset = this.first ? FIRST_HEADER_TEXT_OFFSET : HEADER_TEXT_OFFSET;
			this.widget.setPosition(ToolXOptionsList.this.screen.width / 2 - this.widget.getWidth() / 2, this.getContentY() + offset);
			this.widget.extractRenderState(graphics, mouseX, mouseY, a);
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

	public final class KeyBindEntry extends OptionsList.AbstractEntry {
		private static final Component RESET_BUTTON_TITLE = Component.translatable("controls.reset");
		private final Component label;
		private final InputConstants.Key defaultKey;
		private final Supplier<InputConstants.Key> getter;
		private final BooleanSupplier isSelected;
		private final Button changeButton;
		private final Button resetButton;
		private boolean hasCollision;

		private KeyBindEntry(
			Component label,
			InputConstants.Key defaultKey,
			Supplier<InputConstants.Key> getter,
			BooleanSupplier isSelected,
			Runnable onSelect,
			Runnable onReset
		) {
			this.label = label;
			this.defaultKey = defaultKey;
			this.getter = getter;
			this.isSelected = isSelected;
			this.changeButton = Button.builder(label, button -> onSelect.run())
				.bounds(0, 0, 75, 20)
				.createNarration(defaultNarrationSupplier -> {
					InputConstants.Key current = getter.get();
					return current.equals(InputConstants.UNKNOWN)
						? Component.translatable("narrator.controls.unbound", label)
						: Component.translatable("narrator.controls.bound", label, defaultNarrationSupplier.get());
				})
				.build();
			this.resetButton = Button.builder(RESET_BUTTON_TITLE, button -> onReset.run())
				.bounds(0, 0, 50, 20)
				.createNarration(defaultNarrationSupplier -> Component.translatable("narrator.controls.reset", label))
				.build();
			this.refreshEntry();
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
			int rowLeft = ToolXOptionsList.this.screen.width / 2 - 155;
			int rowRight = rowLeft + 310;
			int buttonY = this.getContentY();

			int resetButtonX = rowRight - this.resetButton.getWidth();
			this.resetButton.setPosition(resetButtonX, buttonY);
			this.resetButton.extractRenderState(graphics, mouseX, mouseY, a);

			int changeButtonX = resetButtonX - 5 - this.changeButton.getWidth();
			this.changeButton.setPosition(changeButtonX, buttonY);
			this.changeButton.extractRenderState(graphics, mouseX, mouseY, a);

			graphics.text(ToolXOptionsList.this.minecraft.font, this.label, rowLeft, buttonY + (20 - 9) / 2, -1);

			if (this.hasCollision) {
				int stripeLeft = this.changeButton.getX() - 6;
				graphics.fill(stripeLeft, buttonY, stripeLeft + 3, buttonY + 20, -256);
			}
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of(this.changeButton, this.resetButton);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(this.changeButton, this.resetButton);
		}

		public void refreshEntry() {
			InputConstants.Key current = this.getter.get();
			this.resetButton.active = !current.equals(this.defaultKey);
			this.hasCollision = false;

			if (!current.equals(InputConstants.UNKNOWN)) {
				for (KeyMapping otherKey : ToolXOptionsList.this.minecraft.options.keyMappings) {
					if (otherKey.saveString().equals(current.getName())) {
						this.hasCollision = true;
						break;
					}
				}

				if (!this.hasCollision) {
					for (OptionsList.AbstractEntry child : ToolXOptionsList.this.children()) {
						if (child != this && child instanceof KeyBindEntry otherEntry && otherEntry.getter.get().equals(current)) {
							this.hasCollision = true;
							break;
						}
					}
				}
			}

			this.updateChangeButtonMessage();
		}

		private void updateChangeButtonMessage() {
			Component message = this.getter.get().getDisplayName();
			if (this.hasCollision) {
				message = Component.literal("[ ").append(message.copy().withStyle(ChatFormatting.WHITE)).append(" ]").withStyle(ChatFormatting.YELLOW);
			}

			if (this.isSelected.getAsBoolean()) {
				message = Component.literal("> ")
					.append(message.copy().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
					.append(" <")
					.withStyle(ChatFormatting.YELLOW);
			}

			this.changeButton.setMessage(message);
		}
	}
}
