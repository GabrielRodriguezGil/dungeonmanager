package gabriel.dgm.client.ui;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntSupplier;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/**
 * Autocomplete list under a text field (entity of a spawn, loot table of a camp...). It opens while the field is
 * focused, filters as the text changes and is picked with the mouse, the arrow keys and Enter/Tab; Escape closes it
 * without closing the screen. Each row shows a readable name on the left and a dim detail (the id) on the right.
 * <p>
 * The screen calls {@link #update()} every frame, {@link #render} after its widgets and forwards mouse and key
 * events first (the list is drawn over other widgets).
 */
public class SuggestionDropdown<T> {
	public static final int ROW_HEIGHT = 12;
	private static final int MAX_ROWS = 6;

	private final TextFieldWidget field;
	private final int frameHeight;
	private final IntSupplier bottom;
	private final BooleanSupplier active;
	private final Function<String, List<T>> compute;
	private final Function<T, Text> name;
	private final Function<T, String> detail;
	private final BiPredicate<T, String> matchesText;
	private final Consumer<T> accept;
	private Function<T, String> completion;
	private BooleanSupplier completionAllowed = () -> false;

	private List<T> items = List.of();
	private int index;
	private int scroll;
	private boolean dismissed;
	private String lastText;

	/**
	 * @param field       the text field it belongs to
	 * @param frameHeight height of the field's frame (the list starts right under it)
	 * @param bottom      lowest y the list may reach
	 * @param active      extra conditions for the list to show (besides the field being visible and focused)
	 * @param compute     suggestions for the current text
	 * @param name        readable name of a suggestion (left)
	 * @param detail      dim detail of a suggestion, usually its id (right, hidden when it does not fit)
	 * @param matchesText whether a suggestion is what the field already holds (it starts highlighted)
	 * @param accept      called when a suggestion is picked (usually sets the field's text)
	 */
	public SuggestionDropdown(TextFieldWidget field, int frameHeight, IntSupplier bottom, BooleanSupplier active,
			Function<String, List<T>> compute, Function<T, Text> name, Function<T, String> detail,
			BiPredicate<T, String> matchesText, Consumer<T> accept) {
		this.field = field;
		this.frameHeight = frameHeight;
		this.bottom = bottom;
		this.active = active;
		this.compute = compute;
		this.name = name;
		this.detail = detail;
		this.matchesText = matchesText;
		this.accept = accept;
	}

	/**
	 * Grey completion inside the field while typing the beginning of the highlighted suggestion's {@code text}, only
	 * when {@code allowed} says so.
	 */
	public SuggestionDropdown<T> withCompletion(Function<T, String> text, BooleanSupplier allowed) {
		this.completion = text;
		this.completionAllowed = allowed;
		return this;
	}

	public boolean isVisible() {
		return field.isVisible() && field.isFocused() && active.getAsBoolean() && !dismissed && !items.isEmpty();
	}

	/** Recomputes the suggestions when the text changes (typing reopens a closed list). Call every frame. */
	public void update() {
		String text = field.getText();
		if (!text.equals(lastText)) {
			lastText = text;
			dismissed = false;
			items = compute.apply(text);
			index = 0;
			for (int i = 0; i < items.size(); i++) {
				if (matchesText.test(items.get(i), text.trim())) {
					index = i;
					break;
				}
			}
			scroll = 0;
		}
		if (!field.isFocused()) {
			// Leaving the field closes the list; it opens again the next time the field is focused.
			dismissed = false;
		}
		ensureVisible();
		if (completion != null) {
			String typed = text.trim();
			String suggestion = null;
			if (isVisible() && !typed.isEmpty() && completionAllowed.getAsBoolean()) {
				String full = completion.apply(items.get(index));
				if (full != null && full.startsWith(typed) && field.getCursor() == text.length()) {
					suggestion = full.substring(typed.length());
				}
			}
			field.setSuggestion(suggestion);
		}
	}

	/** Forces the suggestions to be recomputed (e.g. when the list they come from changes). */
	public void refresh() {
		lastText = null;
	}

	private int listX() {
		return field.getX() - 4;
	}

	private int listY() {
		return field.getY() - 4 + frameHeight;
	}

	private int listWidth() {
		return field.getWidth() + 8;
	}

	private int rows() {
		int fit = (bottom.getAsInt() - 2 - listY()) / ROW_HEIGHT;
		return Math.max(1, Math.min(Math.min(MAX_ROWS, fit), items.size()));
	}

	private void ensureVisible() {
		int rows = rows();
		if (index < scroll) {
			scroll = index;
		} else if (index >= scroll + rows) {
			scroll = index - rows + 1;
		}
		scroll = Math.max(0, Math.min(scroll, items.size() - rows));
	}

	private void pick(int i) {
		if (i < 0 || i >= items.size()) {
			return;
		}
		accept.accept(items.get(i));
		field.setCursorToEnd();
		lastText = field.getText();
		dismissed = true;
	}

	/** Index of the row under the mouse, or -1. */
	private int rowAt(double mouseX, double mouseY) {
		if (!isVisible()) {
			return -1;
		}
		int x = listX();
		int y = listY();
		if (mouseX < x || mouseX >= x + listWidth() || mouseY < y || mouseY >= y + rows() * ROW_HEIGHT) {
			return -1;
		}
		return scroll + (int) ((mouseY - y) / ROW_HEIGHT);
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		int row = rowAt(mouseX, mouseY);
		if (row < 0) {
			return false;
		}
		if (button == 0) {
			pick(row);
		}
		return true;
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (rowAt(mouseX, mouseY) < 0) {
			return false;
		}
		int rows = rows();
		scroll = Math.max(0, Math.min(Math.max(0, items.size() - rows), scroll - (int) Math.signum(amount)));
		index = Math.max(scroll, Math.min(index, scroll + rows - 1));
		return true;
	}

	public boolean keyPressed(int keyCode) {
		if (!isVisible()) {
			return false;
		}
		switch (keyCode) {
			case GLFW.GLFW_KEY_DOWN -> {
				index = (index + 1) % items.size();
				ensureVisible();
				return true;
			}
			case GLFW.GLFW_KEY_UP -> {
				index = (index - 1 + items.size()) % items.size();
				ensureVisible();
				return true;
			}
			case GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
				pick(index);
				return true;
			}
			case GLFW.GLFW_KEY_ESCAPE -> {
				// Closes the list, not the screen.
				dismissed = true;
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	public void render(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
		if (!isVisible()) {
			return;
		}
		int x = listX();
		int y = listY();
		int width = listWidth();
		int rows = rows();
		context.getMatrices().push();
		context.getMatrices().translate(0.0F, 0.0F, 300.0F);
		UiTheme.panel(context, x, y - 1, width, rows * ROW_HEIGHT + 2, 0xFF17181C, UiTheme.ACCENT_DARK);
		int hovered = rowAt(mouseX, mouseY);
		for (int row = 0; row < rows; row++) {
			int i = scroll + row;
			T item = items.get(i);
			int rowY = y + row * ROW_HEIGHT;
			if (i == index) {
				context.fill(x + 1, rowY, x + width - 1, rowY + ROW_HEIGHT, UiTheme.ROW_SELECTED);
			} else if (i == hovered) {
				context.fill(x + 1, rowY, x + width - 1, rowY + ROW_HEIGHT, UiTheme.ROW_HOVER);
			}
			String path = detail.apply(item);
			int pathWidth = path == null ? 0 : textRenderer.getWidth(path);
			boolean showPath = path != null && !path.isEmpty() && pathWidth + 40 < width;
			UiTheme.drawTrimmed(context, textRenderer, name.apply(item), x + 4, rowY + 2,
				width - 8 - (showPath ? pathWidth + 6 : 0), UiTheme.TEXT);
			if (showPath) {
				context.drawText(textRenderer, path, x + width - 4 - pathWidth, rowY + 2, UiTheme.TEXT_DIM, false);
			}
		}
		if (items.size() > rows) {
			// Scroll indicator
			int trackHeight = rows * ROW_HEIGHT;
			int thumbHeight = Math.max(4, trackHeight * rows / items.size());
			int thumbY = y + (trackHeight - thumbHeight) * scroll / (items.size() - rows);
			context.fill(x + width - 3, thumbY, x + width - 1, thumbY + thumbHeight, UiTheme.BORDER_LIGHT);
		}
		context.getMatrices().pop();
	}
}
