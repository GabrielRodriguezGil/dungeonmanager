package gabriel.dgm.client.village;

import gabriel.dgm.client.ui.UiTheme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Prices (34d), Economy (34e) and Guild (35a) panels of the NPC screen. Until they exist, a "coming soon" notice. */
final class NpcPanels {
	private NpcPanels() {
	}

	private record Placeholder(NpcManagementScreen screen, NpcManagementScreen.Tab tab, int x, int y, int w, int h) {
	}

	static Object create(NpcManagementScreen screen, NpcManagementScreen.Tab tab, int x, int y, int w, int h) {
		if (tab == NpcManagementScreen.Tab.PRICES) {
			return new PricesPanel(screen, x, y, w, h);
		}
		if (tab == NpcManagementScreen.Tab.ECONOMY) {
			return EconomyPanel.create(screen, x, y, w, h);
		}
		if (tab == NpcManagementScreen.Tab.GUILD) {
			return new GuildPanel(screen, x, y, w, h);
		}
		return new Placeholder(screen, tab, x, y, w, h);
	}

	static void tick(Object panel) {
		if (panel instanceof PricesPanel p) {
			p.tick();
		} else if (panel instanceof EconomyPanel e) {
			e.tick();
		} else if (panel instanceof GuildPanel g) {
			g.tick();
		}
	}

	static void render(Object panel, DrawContext ctx, int mouseX, int mouseY) {
		if (panel instanceof PricesPanel pp) {
			pp.render(ctx, mouseX, mouseY);
		} else if (panel instanceof EconomyPanel e) {
			e.render(ctx, mouseX, mouseY);
		} else if (panel instanceof GuildPanel g) {
			g.render(ctx, mouseX, mouseY);
		} else if (panel instanceof Placeholder p) {
			ctx.drawCenteredTextWithShadow(p.screen().font(), Text.translatable("screen.dungeonmanager.npcs.coming_soon"),
				p.x() + p.w() / 2, p.y() + p.h() / 2 - 4, UiTheme.TEXT_DIM);
		}
	}

	static boolean mouseClicked(Object panel, double x, double y, int button) {
		if (panel instanceof PricesPanel p) {
			return p.mouseClicked(x, y, button);
		}
		return false;
	}

	static boolean mouseScrolled(Object panel, double x, double y, double amount) {
		if (panel instanceof PricesPanel p) {
			return p.mouseScrolled(x, y, amount);
		}
		if (panel instanceof GuildPanel g) {
			return g.mouseScrolled(x, y, amount);
		}
		return false;
	}
}
