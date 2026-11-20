package gabriel.dgm.client.ui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Language;

/** Colors and small drawing helpers shared by the Dungeon Manager screens. */
public final class UiTheme {
	public static final int BACKDROP = 0xAA000000;
	public static final int PANEL = 0xF01E1F24;
	public static final int PANEL_DARK = 0xF017181C;
	public static final int PANEL_RAISED = 0xFF26272D;
	public static final int BORDER = 0xFF34363E;
	public static final int BORDER_LIGHT = 0xFF4A4D57;

	public static final int TEXT = 0xFFE6E6E6;
	public static final int TEXT_DIM = 0xFF8A8F98;
	public static final int TEXT_DISABLED = 0xFF5C6068;

	public static final int ACCENT = 0xFFE0A84A;
	public static final int ACCENT_DARK = 0xFF8C6528;
	public static final int SUCCESS = 0xFF5BC07A;
	public static final int ERROR = 0xFFE05A5A;
	public static final int ERROR_DARK = 0xFF7A2E2E;

	public static final int ROW_HOVER = 0x22FFFFFF;
	public static final int ROW_SELECTED = 0x33E0A84A;

	private UiTheme() {
	}

	/** Filled rectangle with a 1px border. */
	public static void panel(DrawContext context, int x, int y, int width, int height, int fill, int border) {
		context.fill(x, y, x + width, y + height, fill);
		context.drawBorder(x, y, width, height, border);
	}

	/** Small uppercase section caption. */
	public static void caption(DrawContext context, TextRenderer textRenderer, Text text, int x, int y) {
		context.drawText(textRenderer, text, x, y, TEXT_DIM, false);
	}

	/** Draws text cut to {@code maxWidth}, adding an ellipsis when it does not fit. */
	public static void drawTrimmed(DrawContext context, TextRenderer textRenderer, Text text, int x, int y, int maxWidth, int color) {
		context.drawText(textRenderer, trim(textRenderer, text, maxWidth), x, y, color, false);
	}

	public static OrderedText trim(TextRenderer textRenderer, Text text, int maxWidth) {
		if (maxWidth <= 0) {
			return OrderedText.EMPTY;
		}
		if (textRenderer.getWidth(text) <= maxWidth) {
			return text.asOrderedText();
		}
		int ellipsis = textRenderer.getWidth("…");
		StringVisitable cut = textRenderer.trimToWidth(text, Math.max(0, maxWidth - ellipsis));
		return Language.getInstance().reorder(StringVisitable.concat(cut, Text.literal("…")));
	}
}
