package gabriel.dgm.client.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Simple scrollable, selectable list drawn by hand (rows of fixed height). */
public class ScrollList<T> {
	public static final int ROW_HEIGHT = 14;
	private static final int SCROLLBAR_WIDTH = 3;

	@FunctionalInterface
	public interface RowRenderer<T> {
		void render(DrawContext context, T item, int x, int y, int width, boolean selected, boolean hovered);
	}

	private final RowRenderer<T> rowRenderer;
	private final Predicate<T> isSelected;
	private final Consumer<T> onSelect;
	private final Text emptyText;
	private List<T> items = List.of();
	private int x;
	private int y;
	private int width;
	private int height;
	private int scroll;

	public ScrollList(RowRenderer<T> rowRenderer, Predicate<T> isSelected, Consumer<T> onSelect, Text emptyText) {
		this.rowRenderer = rowRenderer;
		this.isSelected = isSelected;
		this.onSelect = onSelect;
		this.emptyText = emptyText;
	}

	public void setBounds(int x, int y, int width, int height) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = Math.max(ROW_HEIGHT, height);
		clampScroll();
	}

	public void setItems(List<T> items) {
		this.items = items;
		clampScroll();
	}

	public void resetScroll() {
		scroll = 0;
	}

	private int visibleRows() {
		return Math.max(1, height / ROW_HEIGHT);
	}

	private void clampScroll() {
		scroll = Math.max(0, Math.min(scroll, items.size() - visibleRows()));
	}

	private boolean contains(double mouseX, double mouseY) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	public void render(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
		if (items.isEmpty()) {
			UiTheme.drawTrimmed(context, textRenderer, emptyText, x + 4, y + 4, width - 8, UiTheme.TEXT_DISABLED);
			return;
		}
		boolean overflow = items.size() > visibleRows();
		int rowWidth = overflow ? width - SCROLLBAR_WIDTH - 1 : width;
		context.enableScissor(x, y, x + width, y + height);
		int rowY = y;
		for (int index = scroll; index < items.size() && rowY < y + height; index++) {
			T item = items.get(index);
			boolean selected = isSelected.test(item);
			boolean hovered = mouseX >= x && mouseX < x + rowWidth && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
			if (selected) {
				context.fill(x, rowY, x + rowWidth, rowY + ROW_HEIGHT, UiTheme.ROW_SELECTED);
				context.fill(x, rowY, x + 2, rowY + ROW_HEIGHT, UiTheme.ACCENT);
			} else if (hovered) {
				context.fill(x, rowY, x + rowWidth, rowY + ROW_HEIGHT, UiTheme.ROW_HOVER);
			}
			rowRenderer.render(context, item, x, rowY, rowWidth, selected, hovered);
			rowY += ROW_HEIGHT;
		}
		context.disableScissor();

		if (overflow) {
			int trackX = x + width - SCROLLBAR_WIDTH;
			context.fill(trackX, y, trackX + SCROLLBAR_WIDTH, y + height, 0x33FFFFFF);
			int thumbHeight = Math.max(8, height * visibleRows() / items.size());
			int maxScroll = items.size() - visibleRows();
			int thumbY = y + (height - thumbHeight) * scroll / Math.max(1, maxScroll);
			context.fill(trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + thumbHeight, UiTheme.BORDER_LIGHT);
		}
	}

	public boolean mouseClicked(double mouseX, double mouseY) {
		if (!contains(mouseX, mouseY)) {
			return false;
		}
		int index = scroll + (int) ((mouseY - y) / ROW_HEIGHT);
		if (index >= 0 && index < items.size()) {
			onSelect.accept(items.get(index));
		}
		return true;
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (!contains(mouseX, mouseY)) {
			return false;
		}
		scroll -= (int) Math.signum(amount);
		clampScroll();
		return true;
	}
}
