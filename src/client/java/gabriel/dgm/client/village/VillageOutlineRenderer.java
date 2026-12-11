package gabriel.dgm.client.village;

import gabriel.dgm.village.ModVillage;
import gabriel.dgm.village.model.House;
import gabriel.dgm.village.model.Pos;
import gabriel.dgm.village.model.Resident;
import gabriel.dgm.village.model.Spot;
import gabriel.dgm.village.model.TavernTable;
import gabriel.dgm.village.model.Village;
import gabriel.dgm.village.model.Zone;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Draws the villages while an op holds the village wand (or with "Highlight" in the NPC screen): coloured outlines and
 * labels like name tags (visible through walls, up to {@link #LABEL_RANGE} blocks). Lines instead of particles: clearer
 * and they cost no particles.
 */
public final class VillageOutlineRenderer {
	private static final double LABEL_RANGE = 48.0D;
	private static final float LABEL_SCALE = 0.025F;
	public static boolean highlight;

	private VillageOutlineRenderer() {
	}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(VillageOutlineRenderer::render);
	}

	private static boolean holdingWand(MinecraftClient client) {
		return client.player != null && (client.player.getMainHandStack().isOf(ModVillage.VILLAGE_WAND)
			|| client.player.getOffHandStack().isOf(ModVillage.VILLAGE_WAND));
	}

	private static void render(WorldRenderContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (context.world() == null || context.consumers() == null || client.player == null) {
			return;
		}
		boolean wand = holdingWand(client);
		if (!wand && !highlight) {
			return;
		}
		String dim = context.world().getRegistryKey().getValue().toString();
		Vec3d cam = context.camera().getPos();
		MatrixStack m = context.matrixStack();
		// The provider, not a cached buffer: the labels switch layers and would leave a cached line buffer finished.
		VertexConsumerProvider lines = context.consumers();
		float pulse = 0.72F + (float) Math.sin((context.world().getTime() + context.tickDelta()) * 0.15D) * 0.2F;
		var w = VillageClientState.wand;
		Pos aim = null;
		if (wand && client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			aim = Pos.of(hit.getBlockPos());
			// Preview of the block the next click will designate.
			box(m, lines, cam, aim, aim, 1.0F, 1.0F, 0.6F, pulse, 0.08D);
			label(context, cam, new Vec3d(aim.x + 0.5, aim.y + 1.9, aim.z + 0.5),
				Text.translatable("village.dungeonmanager.wand.mode." + w.mode.name().toLowerCase()), 0xFFFFFF99);
		}
		if (w.cornerA != null && w.cornerB == null && aim != null && dim.equals(w.dimension)) {
			// Corner 1 set: the box grows with the aimed block until the second click.
			box(m, lines, cam, min(w.cornerA, aim), max(w.cornerA, aim), 1.0F, 1.0F, 1.0F, pulse, 0.01D);
			int dx = Math.abs(aim.x - w.cornerA.x) + 1, dy = Math.abs(aim.y - w.cornerA.y) + 1, dz = Math.abs(aim.z - w.cornerA.z) + 1;
			label(context, cam, new Vec3d(aim.x + 0.5, aim.y + 2.3, aim.z + 0.5), Text.literal(dx + " × " + dy + " × " + dz), 0xFFFFFFFF);
		}
		if (w.cornerA != null && dim.equals(w.dimension)) {
			box(m, lines, cam, w.cornerA, w.cornerA, 0.35F, 0.9F, 0.45F, pulse, 0.03D);
			if (w.cornerB != null) {
				box(m, lines, cam, w.cornerB, w.cornerB, 0.95F, 0.35F, 0.35F, pulse, 0.03D);
				box(m, lines, cam, min(w.cornerA, w.cornerB), max(w.cornerA, w.cornerB), 1.0F, 1.0F, 1.0F, 0.8F, 0.01D);
			}
		}
		for (Village v : VillageClientState.villages) {
			if (!v.dimension.equals(dim) || v.min == null) {
				continue;
			}
			box(m, lines, cam, v.min, v.max, 0.95F, 0.95F, 0.95F, 0.5F, 0.0D);
			label(context, cam, center(v.min, v.max, v.max.y + 1), Text.literal("⌂ " + v.name), 0xFFFFFFFF);
			for (House h : v.houses()) {
				float[] c = switch (h.tier) {
					case "MIDDLE" -> new float[] {0.95F, 0.85F, 0.3F};
					case "HIGH" -> new float[] {0.75F, 0.45F, 0.95F};
					default -> new float[] {0.45F, 0.9F, 0.45F};
				};
				box(m, lines, cam, h.door, new Pos(h.door.x, h.door.y + 1, h.door.z), c[0], c[1], c[2], pulse, 0.04D);
				label(context, cam, new Vec3d(h.door.x + 0.5, h.door.y + 2.4, h.door.z + 0.5),
					Text.translatable("village.dungeonmanager.outline.house", Text.translatable("village.dungeonmanager.tier." + h.tier.toLowerCase()), h.beds.size()),
					rgb(c));
				boolean selected = v.name.equalsIgnoreCase(w.village) && h.id.equals(w.house);
				for (Pos bed : h.beds) {
					box(m, lines, cam, bed, bed, c[0], c[1], c[2], selected ? pulse : 0.7F, 0.02D);
					line(m, lines, cam, h.door, bed, c[0], c[1], c[2], 0.5F);
					bedLabel(context, cam, v, bed, rgb(c));
				}
			}
			for (Zone z : v.zones()) {
				float[] c = switch (z.type) {
					case Zone.CHURCH, Zone.CONVENT -> new float[] {0.55F, 0.8F, 1.0F};
					case Zone.TAVERN -> new float[] {1.0F, 0.6F, 0.25F};
					case Zone.PLOT -> new float[] {0.6F, 1.0F, 0.4F};
					default -> new float[] {0.3F, 0.95F, 0.95F};
				};
				box(m, lines, cam, z.min, z.max, c[0], c[1], c[2], 0.75F, 0.02D);
				Text name = Text.translatable("village.dungeonmanager.zone." + z.type.toLowerCase()).append(": " + z.id);
				if ((z.type.equals(Zone.SHOP) || z.type.equals(Zone.PLOT)) && !z.ownerName.isEmpty()) {
					name = Text.translatable("village.dungeonmanager.outline." + z.type.toLowerCase(), z.id, z.ownerName);
				}
				label(context, cam, center(z.min, z.max, z.max.y + 0.5), name, rgb(c));
				if (z.altar != null) {
					box(m, lines, cam, z.altar, z.altar, 1.0F, 0.85F, 0.3F, pulse, 0.05D);
					label(context, cam, top(z.altar), Text.translatable("village.dungeonmanager.wand.mode.altar"), 0xFFFFD866);
				}
				if (z.bar != null) {
					box(m, lines, cam, z.bar, z.bar, 1.0F, 0.6F, 0.25F, pulse, 0.05D);
					label(context, cam, top(z.bar), Text.translatable("village.dungeonmanager.wand.mode.bar"), 0xFFFF9A40);
				}
				if (z.kitchen != null) {
					box(m, lines, cam, z.kitchen, z.kitchen, 1.0F, 0.4F, 0.2F, pulse, 0.05D);
					label(context, cam, top(z.kitchen), Text.translatable("village.dungeonmanager.wand.mode.kitchen"), 0xFFFF6633);
				}
				int i = 1;
				for (TavernTable t : z.tables()) {
					boolean sel = v.name.equalsIgnoreCase(w.village) && z.id.equalsIgnoreCase(w.tableZone) && w.table == i - 1;
					box(m, lines, cam, t.pos, t.pos, 0.9F, 0.7F, 0.4F, sel ? pulse : 0.8F, 0.03D);
					label(context, cam, top(t.pos), Text.translatable("village.dungeonmanager.outline.table", i), 0xFFE6B266);
					for (Pos seat : t.seats) {
						box(m, lines, cam, seat, seat, 0.8F, 0.55F, 0.3F, 0.7F, 0.01D);
						line(m, lines, cam, t.pos, seat, 0.8F, 0.55F, 0.3F, 0.5F);
					}
					i++;
				}
				for (Pos bed : z.beds()) {
					box(m, lines, cam, bed, bed, c[0], c[1], c[2], 0.8F, 0.02D);
					bedLabel(context, cam, v, bed, rgb(c));
				}
			}
			for (Spot s : v.spots()) {
				float[] c = switch (s.kind) {
					case Spot.JOB -> new float[] {0.95F, 0.95F, 0.4F};
					case Spot.ENTRANCE -> new float[] {0.4F, 1.0F, 0.6F};
					default -> new float[] {0.9F, 0.5F, 0.9F};
				};
				box(m, lines, cam, s.pos, s.pos, c[0], c[1], c[2], pulse, 0.06D);
				Text text = switch (s.kind) {
					case Spot.JOB -> Text.literal("⚒ ").append(Text.translatable("village.dungeonmanager.job." + s.type));
					case Spot.ENTRANCE -> Text.literal("➜ ").append(Text.translatable("village.dungeonmanager.wand.mode.entrance"));
					default -> Text.literal("✦ ").append(Text.translatable("village.dungeonmanager.poi." + s.type));
				};
				label(context, cam, top(s.pos), text, rgb(c));
			}
		}
	}

	private static void bedLabel(WorldRenderContext context, Vec3d cam, Village v, Pos bed, int color) {
		for (Resident r : v.residents()) {
			if (bed.equals(r.bed)) {
				label(context, cam, new Vec3d(bed.x + 0.5, bed.y + 1.0, bed.z + 0.5), Text.literal("☾ " + r.name), color);
				return;
			}
		}
	}

	private static int rgb(float[] c) {
		return 0xFF000000 | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
	}

	private static Vec3d top(Pos p) {
		return new Vec3d(p.x + 0.5, p.y + 1.4, p.z + 0.5);
	}

	private static Vec3d center(Pos a, Pos b, double y) {
		return new Vec3d((a.x + b.x + 1) / 2.0, y, (a.z + b.z + 1) / 2.0);
	}

	private static Pos min(Pos a, Pos b) {
		return new Pos(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z));
	}

	private static Pos max(Pos a, Pos b) {
		return new Pos(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z));
	}

	private static void box(MatrixStack m, VertexConsumerProvider lines, Vec3d cam, Pos a, Pos b, float r, float g, float bl,
			float alpha, double grow) {
		Box box = new Box(a.x, a.y, a.z, b.x + 1, b.y + 1, b.z + 1).offset(-cam.x, -cam.y, -cam.z).expand(grow);
		WorldRenderer.drawBox(m, lines.getBuffer(RenderLayer.getLines()), box, r, g, bl, alpha);
	}

	private static void line(MatrixStack m, VertexConsumerProvider provider, Vec3d cam, Pos a, Pos b, float r, float g, float bl, float alpha) {
		float x1 = (float) (a.x + 0.5 - cam.x), y1 = (float) (a.y + 0.5 - cam.y), z1 = (float) (a.z + 0.5 - cam.z);
		float x2 = (float) (b.x + 0.5 - cam.x), y2 = (float) (b.y + 0.5 - cam.y), z2 = (float) (b.z + 0.5 - cam.z);
		float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1.0E-4F) {
			return;
		}
		MatrixStack.Entry e = m.peek();
		VertexConsumer lines = provider.getBuffer(RenderLayer.getLines());
		lines.vertex(e.getPositionMatrix(), x1, y1, z1).color(r, g, bl, alpha).normal(e.getNormalMatrix(), dx / len, dy / len, dz / len).next();
		lines.vertex(e.getPositionMatrix(), x2, y2, z2).color(r, g, bl, alpha).normal(e.getNormalMatrix(), dx / len, dy / len, dz / len).next();
	}

	private static void label(WorldRenderContext context, Vec3d cam, Vec3d at, Text text, int color) {
		double dx = at.x - cam.x, dy = at.y - cam.y, dz = at.z - cam.z;
		if (dx * dx + dy * dy + dz * dz > LABEL_RANGE * LABEL_RANGE) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		TextRenderer tr = client.textRenderer;
		MatrixStack m = context.matrixStack();
		int background = (int) (client.options.getTextBackgroundOpacity(0.25F) * 255.0F) << 24;
		m.push();
		m.translate(dx, dy, dz);
		m.multiply(context.camera().getRotation());
		m.scale(-LABEL_SCALE, -LABEL_SCALE, LABEL_SCALE);
		float x = -tr.getWidth(text) / 2.0F;
		int dimmed = (color & 0x00FFFFFF) | 0x80000000;
		tr.draw(text, x, 0, dimmed, false, m.peek().getPositionMatrix(), context.consumers(), TextRenderer.TextLayerType.SEE_THROUGH,
			background, LightmapTextureManager.MAX_LIGHT_COORDINATE);
		tr.draw(text, x, 0, color, false, m.peek().getPositionMatrix(), context.consumers(), TextRenderer.TextLayerType.NORMAL,
			0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
		m.pop();
	}
}
