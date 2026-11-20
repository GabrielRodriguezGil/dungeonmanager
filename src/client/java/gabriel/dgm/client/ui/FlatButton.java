package gabriel.dgm.client.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Flat, theme-colored button that replaces the vanilla stone texture. */
public class FlatButton extends ButtonWidget {
	public enum Style {
		NORMAL,
		PRIMARY,
		DANGER,
		/** Borderless icon button (title bar). */
		GHOST
	}

	private Style style;
	private boolean highlighted;

	public FlatButton(int x, int y, int width, int height, Text message, PressAction onPress, Style style) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION_SUPPLIER);
		this.style = style;
	}

	public void setStyle(Style style) {
		this.style = style;
	}

	/** Toggle-style emphasis (e.g. an active switch). */
	public void setHighlighted(boolean highlighted) {
		this.highlighted = highlighted;
	}

	@Override
	public void renderButton(DrawContext context, int mouseX, int mouseY, float delta) {
		boolean hover = active && isHovered();
		int fill;
		int border;
		int text;
		if (!active) {
			fill = UiTheme.PANEL_DARK;
			border = UiTheme.BORDER;
			text = UiTheme.TEXT_DISABLED;
		} else {
			switch (style) {
				case PRIMARY -> {
					fill = hover ? 0xFFEBB65C : UiTheme.ACCENT;
					border = UiTheme.ACCENT_DARK;
					text = 0xFF1E1F24;
				}
				case DANGER -> {
					fill = hover ? 0xFF9A3A3A : UiTheme.ERROR_DARK;
					border = UiTheme.ERROR;
					text = 0xFFFFFFFF;
				}
				case GHOST -> {
					fill = hover ? 0x33FFFFFF : 0x00000000;
					border = 0x00000000;
					text = hover ? 0xFFFFFFFF : UiTheme.TEXT_DIM;
				}
				default -> {
					fill = hover ? 0xFF32343B : UiTheme.PANEL_RAISED;
					border = highlighted ? UiTheme.ACCENT : (hover ? UiTheme.BORDER_LIGHT : UiTheme.BORDER);
					text = highlighted ? UiTheme.ACCENT : UiTheme.TEXT;
				}
			}
		}

		int x = getX();
		int y = getY();
		context.fill(x, y, x + width, y + height, fill);
		if ((border >>> 24) != 0) {
			context.drawBorder(x, y, width, height, border);
		}
		TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
		int textWidth = Math.min(textRenderer.getWidth(getMessage()), width - 4);
		context.drawText(textRenderer, UiTheme.trim(textRenderer, getMessage(), width - 4),
			x + (width - textWidth) / 2, y + (height - 8) / 2, text, false);
	}
}
