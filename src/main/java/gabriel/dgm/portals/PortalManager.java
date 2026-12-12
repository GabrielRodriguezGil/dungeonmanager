package gabriel.dgm.portals;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.ModBlocks;
import gabriel.dgm.blocks.portal.PortalFrameBlock;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.PortalDefinition;
import gabriel.dgm.network.DungeonNetworking;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Portals between floors (phase 41). Frames take the required items (consumed); when all of them are in, the area
 * fills with portal blocks and whoever walks in is taken to the destination. It closes again after the configured
 * time (the frames are emptied, so the next group needs new items). A portal with no required items is always open
 * (for example, the way back). All of it runs on the server; the configuration comes from the dungeon GUI.
 */
public final class PortalManager {
	/** How far (blocks) a frame can be from the portal area and still belong to it. */
	public static final int FRAME_MARGIN = 2;
	public static final int MAX_AREA_BLOCKS = 256;
	public static final int MAX_PORTALS_PER_DUNGEON = 16;
	public static final int MAX_ITEMS = 8;
	public static final int MAX_OPEN_SECONDS = 86_400;
	private static final int TELEPORT_COOLDOWN_TICKS = 60;
	private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]{1,32}");
	private static final String KEY = "message.dungeonmanager.portal.";

	private static final Map<UUID, Integer> lastTeleport = new HashMap<>();

	private PortalManager() {
	}

	private record Found(DungeonDefinition dungeon, PortalDefinition portal) {
	}

	// ------------------------------------------------------------------ frames and teleport

	public static ActionResult onFrameUse(ServerPlayerEntity player, BlockPos pos, BlockState state) {
		ServerWorld world = player.getServerWorld();
		Optional<Found> found = find(world, portal -> portal.isNear(pos, FRAME_MARGIN));
		if (found.isEmpty()) {
			player.sendMessage(Text.translatable(KEY + "no_portal").formatted(Formatting.GRAY), true);
			return ActionResult.SUCCESS;
		}
		PortalDefinition portal = found.get().portal();
		if (portal.isOpen()) {
			player.sendMessage(Text.translatable(KEY + "already_open").formatted(Formatting.LIGHT_PURPLE), true);
			return ActionResult.SUCCESS;
		}
		ItemStack held = player.getMainHandStack();
		boolean filled = state.get(PortalFrameBlock.FILLED);
		Optional<PortalDefinition.Slot> slot = portal.getSlots().stream().filter(s -> s.getPos().equals(pos)).findFirst();

		if (filled) {
			if (!held.isEmpty()) {
				sendProgress(player, portal);
				return ActionResult.SUCCESS;
			}
			// Take the item back while the portal is still closed.
			slot.ifPresent(s -> {
				portal.getSlots().remove(s);
				Item item = Registries.ITEM.get(Identifier.tryParse(s.getItem()));
				if (item != Items.AIR && !player.isCreative()) {
					player.getInventory().offerOrDrop(new ItemStack(item));
				}
			});
			world.setBlockState(pos, state.with(PortalFrameBlock.FILLED, false));
			world.playSound(null, pos, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.BLOCKS, 0.6F, 0.8F);
			DungeonManager.getInstance().save();
			sendProgress(player, portal);
			return ActionResult.SUCCESS;
		}

		String heldId = Registries.ITEM.getId(held.getItem()).toString();
		if (held.isEmpty() || !portal.getMissingItems().contains(heldId)) {
			sendProgress(player, portal);
			return ActionResult.SUCCESS;
		}
		slot.ifPresent(portal.getSlots()::remove);
		portal.getSlots().add(new PortalDefinition.Slot(pos, heldId));
		if (!player.isCreative()) {
			held.decrement(1);
		}
		world.setBlockState(pos, state.with(PortalFrameBlock.FILLED, true));
		world.playSound(null, pos, SoundEvents.BLOCK_END_PORTAL_FRAME_FILL, SoundCategory.BLOCKS, 1.0F, 1.0F);
		world.spawnParticles(ParticleTypes.WITCH, pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, 12,
			0.25D, 0.2D, 0.25D, 0.02D);
		if (portal.getMissingItems().isEmpty()) {
			open(world, portal);
		} else {
			sendProgress(player, portal);
		}
		DungeonManager.getInstance().save();
		return ActionResult.SUCCESS;
	}

	public static void onPortalCollision(ServerPlayerEntity player, BlockPos pos) {
		MinecraftServer server = player.getServer();
		if (server == null) {
			return;
		}
		int now = server.getTicks();
		Integer last = lastTeleport.get(player.getUuid());
		if (last != null && now - last < TELEPORT_COOLDOWN_TICKS) {
			return;
		}
		ServerWorld world = player.getServerWorld();
		Optional<Found> found = find(world, portal -> portal.isOpen() && portal.contains(pos));
		if (found.isEmpty()) {
			return;
		}
		PortalDefinition portal = found.get().portal();
		ServerWorld target = world(server, portal.getDestinationDimension());
		if (target == null) {
			player.sendMessage(Text.translatable(KEY + "no_destination").formatted(Formatting.RED), true);
			lastTeleport.put(player.getUuid(), now);
			return;
		}
		lastTeleport.put(player.getUuid(), now);
		world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1.0F, 0.8F);
		player.stopRiding();
		player.teleport(target, portal.getDestinationX(), portal.getDestinationY(), portal.getDestinationZ(),
			portal.getDestinationYaw(), 0.0F);
		target.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1.0F, 1.0F);
		target.spawnParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0D, player.getZ(), 40,
			0.4D, 0.8D, 0.4D, 0.3D);
	}

	private static void sendProgress(ServerPlayerEntity player, PortalDefinition portal) {
		List<String> missing = portal.getMissingItems();
		int total = portal.getRequiredItems().size();
		MutableText names = Text.empty();
		for (int i = 0; i < missing.size(); i++) {
			if (i > 0) {
				names.append(", ");
			}
			names.append(Registries.ITEM.get(Identifier.tryParse(missing.get(i))).getName());
		}
		player.sendMessage(Text.translatable(KEY + "needs", total - missing.size(), total, names)
			.formatted(Formatting.LIGHT_PURPLE), true);
	}

	// ------------------------------------------------------------------ open / close

	private static void open(ServerWorld world, PortalDefinition portal) {
		for (BlockPos pos : BlockPos.iterate(portal.getMin(), portal.getMax())) {
			if (world.getBlockState(pos).isAir()) {
				world.setBlockState(pos, ModBlocks.DUNGEON_PORTAL.getDefaultState(), 2);
			}
		}
		portal.setOpen(true);
		boolean timed = portal.getOpenSeconds() > 0 && !portal.getRequiredItems().isEmpty();
		portal.setCloseAt(timed ? world.getTime() + portal.getOpenSeconds() * 20L : 0L);
		BlockPos center = center(portal);
		world.playSound(null, center, SoundEvents.BLOCK_END_PORTAL_SPAWN, SoundCategory.BLOCKS, 1.0F, 1.0F);
		world.spawnParticles(ParticleTypes.REVERSE_PORTAL, center.getX() + 0.5D, center.getY() + 0.5D,
			center.getZ() + 0.5D, 80, 1.0D, 1.0D, 1.0D, 0.1D);
		for (ServerPlayerEntity player : world.getPlayers(p -> p.getBlockPos().isWithinDistance(center, 24.0D))) {
			player.sendMessage(Text.translatable(KEY + "opened").formatted(Formatting.LIGHT_PURPLE), true);
		}
	}

	/** Removes the portal blocks and empties the frames (the items are lost). */
	private static void close(ServerWorld world, PortalDefinition portal) {
		for (BlockPos pos : BlockPos.iterate(portal.getMin(), portal.getMax())) {
			if (world.getBlockState(pos).isOf(ModBlocks.DUNGEON_PORTAL)) {
				world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
			}
		}
		for (PortalDefinition.Slot slot : portal.getSlots()) {
			BlockState state = world.getBlockState(slot.getPos());
			if (state.isOf(ModBlocks.PORTAL_FRAME)) {
				world.setBlockState(slot.getPos(), state.with(PortalFrameBlock.FILLED, false));
			}
		}
		boolean wasOpen = portal.isOpen();
		portal.getSlots().clear();
		portal.setOpen(false);
		portal.setCloseAt(0L);
		if (wasOpen) {
			world.playSound(null, center(portal), SoundEvents.BLOCK_BEACON_DEACTIVATE, SoundCategory.BLOCKS, 1.0F, 0.7F);
		}
	}

	/** Every second: closes the portals whose time is up and opens the ones that need no items. */
	public static void onServerTick(MinecraftServer server) {
		if (server.getTicks() % 20 != 0) {
			return;
		}
		boolean changed = false;
		for (DungeonDefinition dungeon : DungeonManager.getInstance().getDungeons()) {
			ServerWorld world = world(server, dungeon.getDimension());
			if (world == null) {
				continue;
			}
			for (PortalDefinition portal : dungeon.getPortals()) {
				if (!world.isChunkLoaded(portal.getMin()) || !world.isChunkLoaded(portal.getMax())) {
					continue;
				}
				if (portal.isOpen() && portal.getCloseAt() > 0L && world.getTime() >= portal.getCloseAt()) {
					close(world, portal);
					changed = true;
				} else if (!portal.isOpen() && portal.getRequiredItems().isEmpty()) {
					open(world, portal);
					changed = true;
				}
			}
		}
		if (changed) {
			DungeonManager.getInstance().save();
		}
		lastTeleport.values().removeIf(tick -> server.getTicks() - tick > TELEPORT_COOLDOWN_TICKS);
	}

	// ------------------------------------------------------------------ GUI

	public static void handleAction(ServerPlayerEntity player, String action, String dungeonName, String portalId,
			String previousId, BlockPos first, BlockPos second, String dimension, double x, double y, double z, float yaw,
			String itemsText, int openSeconds) {
		if (!player.getCommandSource().hasPermissionLevel(2)) {
			DungeonNetworking.sendState(player, false, "You need operator permission to manage dungeons.");
			return;
		}
		String error;
		String message;
		try {
			DungeonManager manager = DungeonManager.getInstance();
			Optional<DungeonDefinition> dungeon = manager.getDungeons().stream()
				.filter(d -> d.getName().equalsIgnoreCase(dungeonName)).findFirst();
			ServerWorld world = dungeon.map(d -> world(player.getServer(), d.getDimension())).orElse(null);
			if (dungeon.isEmpty()) {
				error = "Dungeon '" + dungeonName + "' does not exist.";
				message = null;
			} else if (world == null) {
				error = "The dungeon's dimension is not loaded.";
				message = null;
			} else if (action.equals("add_portal") || action.equals("update_portal")) {
				error = update(player.getServer(), world, dungeon.get(), action.equals("add_portal"), portalId, previousId,
					first, second, dimension, x, y, z, yaw, itemsText, openSeconds);
				message = error == null ? "Portal '" + portalId + "' saved." : null;
			} else {
				Optional<PortalDefinition> portal = dungeon.get().getPortal(portalId);
				if (portal.isEmpty()) {
					error = "Portal '" + portalId + "' does not exist.";
					message = null;
				} else {
					error = null;
					switch (action) {
						case "open_portal" -> {
							open(world, portal.get());
							message = "Portal '" + portalId + "' opened.";
						}
						case "close_portal" -> {
							close(world, portal.get());
							message = "Portal '" + portalId + "' closed and its frames emptied.";
						}
						case "remove_portal" -> {
							close(world, portal.get());
							dungeon.get().getPortals().remove(portal.get());
							message = "Portal '" + portalId + "' removed.";
						}
						default -> {
							error = "Unknown GUI action.";
							message = null;
						}
					}
				}
			}
			if (error == null) {
				manager.save();
			}
		} catch (RuntimeException exception) {
			error = "The request could not be processed. Check the entered values.";
			message = null;
		}
		DungeonNetworking.sendState(player, error == null, error == null ? message : error);
	}

	private static String update(MinecraftServer server, ServerWorld world, DungeonDefinition dungeon, boolean adding,
			String portalId, String previousId, BlockPos first, BlockPos second, String dimension, double x, double y,
			double z, float yaw, String itemsText, int openSeconds) {
		if (!SAFE_ID.matcher(portalId).matches()) {
			return "Portal ID must use 1-32 letters, numbers, underscores, or hyphens.";
		}
		if (!dungeon.contains(first) || !dungeon.contains(second)) {
			return "Both portal corners must be inside the dungeon bounds.";
		}
		long volume = (long) (Math.abs(first.getX() - second.getX()) + 1) * (Math.abs(first.getY() - second.getY()) + 1)
			* (Math.abs(first.getZ() - second.getZ()) + 1);
		if (volume > MAX_AREA_BLOCKS) {
			return "A portal can have at most " + MAX_AREA_BLOCKS + " blocks.";
		}
		ServerWorld target = world(server, dimension);
		if (target == null) {
			return "The destination dimension does not exist.";
		}
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(yaw)
				|| Math.abs(x) > 29_999_000 || Math.abs(z) > 29_999_000
				|| y < target.getBottomY() || y > target.getTopY()) {
			return "The destination is outside the world.";
		}
		if (openSeconds < 0 || openSeconds > MAX_OPEN_SECONDS) {
			return "Open time must be between 0 (no limit) and 24 hours.";
		}
		List<String> items = new ArrayList<>();
		for (String part : itemsText.split(",")) {
			String text = part.trim().toLowerCase(java.util.Locale.ROOT);
			if (text.isEmpty()) {
				continue;
			}
			Identifier id = Identifier.tryParse(text.contains(":") ? text : DungeonManager.MOD_ID + ":" + text);
			if (id == null || !Registries.ITEM.containsId(id) || Registries.ITEM.get(id) == Items.AIR) {
				return "Unknown item: " + text;
			}
			items.add(id.toString());
		}
		if (items.size() > MAX_ITEMS) {
			return "A portal can need at most " + MAX_ITEMS + " items.";
		}

		Optional<PortalDefinition> existing = adding ? Optional.empty() : dungeon.getPortal(previousId);
		Optional<PortalDefinition> conflicting = dungeon.getPortal(portalId);
		if (adding && conflicting.isPresent()) {
			return "That portal ID already exists.";
		}
		if (!adding && existing.isEmpty()) {
			return "The selected portal no longer exists.";
		}
		if (!adding && conflicting.isPresent() && conflicting.get() != existing.get()) {
			return "Another portal already uses that ID.";
		}
		if (adding && dungeon.getPortals().size() >= MAX_PORTALS_PER_DUNGEON) {
			return "A dungeon can have at most " + MAX_PORTALS_PER_DUNGEON + " portals.";
		}
		PortalDefinition portal = existing.orElseGet(PortalDefinition::new);
		// Editing resets it: the frames are emptied and the portal closes.
		close(world, portal);
		portal.setId(portalId);
		portal.setBounds(first, second);
		portal.setDestination(target.getRegistryKey().getValue().toString(), x, y, z, yaw);
		portal.setRequiredItems(items);
		portal.setOpenSeconds(openSeconds);
		if (adding) {
			dungeon.getPortals().add(portal);
		}
		return null;
	}

	// ------------------------------------------------------------------ helpers

	private static Optional<Found> find(ServerWorld world, java.util.function.Predicate<PortalDefinition> filter) {
		String dimension = world.getRegistryKey().getValue().toString();
		for (DungeonDefinition dungeon : DungeonManager.getInstance().getDungeons()) {
			if (!dungeon.getDimension().equals(dimension)) {
				continue;
			}
			for (PortalDefinition portal : dungeon.getPortals()) {
				if (filter.test(portal)) {
					return Optional.of(new Found(dungeon, portal));
				}
			}
		}
		return Optional.empty();
	}

	private static ServerWorld world(MinecraftServer server, String dimension) {
		Identifier id = server == null ? null : Identifier.tryParse(dimension == null ? "" : dimension);
		return id == null ? null : server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id));
	}

	private static BlockPos center(PortalDefinition portal) {
		BlockPos min = portal.getMin();
		BlockPos max = portal.getMax();
		return new BlockPos((min.getX() + max.getX()) / 2, (min.getY() + max.getY()) / 2, (min.getZ() + max.getZ()) / 2);
	}

	/** Remaining open time in seconds (0 = closed or no limit), for the GUI. */
	public static long remainingSeconds(MinecraftServer server, DungeonDefinition dungeon, PortalDefinition portal) {
		ServerWorld world = world(server, dungeon.getDimension());
		if (world == null || !portal.isOpen() || portal.getCloseAt() <= 0L) {
			return 0L;
		}
		return Math.max(0L, (portal.getCloseAt() - world.getTime()) / 20L);
	}
}
