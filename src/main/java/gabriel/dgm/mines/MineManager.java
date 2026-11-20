package gabriel.dgm.mines;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.blocks.DepletableOre;
import gabriel.dgm.model.DungeonDefinition;
import gabriel.dgm.model.MineDefinition;
import gabriel.dgm.model.MineOre;
import net.fabricmc.fabric.api.tag.convention.v1.ConventionalBlockTags;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkSectionPos;

/**
 * Regenerating mines: capture of the ore blocks of a zone, depletion when they are mined and restoration
 * after the mine's interval (real time). Only works on loaded chunks and never uses mixins.
 */
public final class MineManager {
	public static final int MAX_MINES_PER_DUNGEON = 32;
	public static final int MAX_CAPTURE_SIDE = 64;
	public static final int MAX_ORES_PER_MINE = 4096;
	public static final int MAX_EXTRA_BLOCKS = 16;
	/** Datapack-extensible tag: blocks that always count as ore when capturing. Empty by default. */
	public static final TagKey<Block> MINE_ORES = TagKey.of(RegistryKeys.BLOCK,
		new Identifier(DungeonManager.MOD_ID, "mine_ores"));

	/** Parsed block states by their string; an empty Optional marks an unknown state (warned once). */
	private final Map<String, Optional<BlockState>> stateCache = new HashMap<>();

	// ---------------------------------------------------------------- ore detection and states

	public static boolean isOre(BlockState state, MineDefinition mine) {
		if (state.isAir() || state.hasBlockEntity()) {
			return false;
		}
		if (state.getBlock() instanceof DepletableOre ore && !ore.isCapturable(state)) {
			// Extra part of a multi-block ore (the top of a large mana crystal): the mine tracks its base.
			return false;
		}
		if (state.isIn(ConventionalBlockTags.ORES) || state.isIn(MINE_ORES)) {
			return true;
		}
		Identifier id = Registries.BLOCK.getId(state.getBlock());
		String path = id.getPath();
		if (path.endsWith("_ore") || path.contains("_ore_")) {
			return true;
		}
		return mine.getExtraBlocks().contains(id.toString());
	}

	public Optional<BlockState> parseState(String state) {
		return stateCache.computeIfAbsent(state, key -> {
			try {
				return Optional.of(BlockArgumentParser.block(Registries.BLOCK.getReadOnlyWrapper(), key, false).blockState());
			} catch (CommandSyntaxException | RuntimeException exception) {
				DungeonManager.LOGGER.warn("Mine ore block '{}' is not registered any more; it will be ignored.", key);
				return Optional.empty();
			}
		});
	}

	private BlockState fillerFor(MineDefinition mine, BlockState ore) {
		if (ore.getBlock() instanceof DepletableOre depletable) {
			// Ores of this mod have their own mined-out look (e.g. a dull mana crystal), above any filler.
			return depletable.getDepletedState(ore);
		}
		if (!mine.getFiller().isEmpty()) {
			Optional<BlockState> filler = parseState(mine.getFiller());
			if (filler.isPresent()) {
				return filler.get();
			}
		}
		String path = Registries.BLOCK.getId(ore.getBlock()).getPath();
		if (path.contains("deepslate")) {
			return Blocks.DEEPSLATE.getDefaultState();
		}
		if (path.contains("nether")) {
			return Blocks.NETHERRACK.getDefaultState();
		}
		if (path.contains("end")) {
			return Blocks.END_STONE.getDefaultState();
		}
		return Blocks.STONE.getDefaultState();
	}

	private static boolean isLoaded(ServerWorld world, BlockPos pos) {
		return world.isChunkLoaded(ChunkSectionPos.getSectionCoord(pos.getX()), ChunkSectionPos.getSectionCoord(pos.getZ()));
	}

	// ---------------------------------------------------------------- runtime

	/**
	 * A player broke a block. In survival/adventure a captured ore is depleted and replaced by the filler;
	 * in creative the ore is removed from the mine (that is how admins edit a mine).
	 * Returns true when the saved data changed.
	 */
	public boolean onBlockBroken(ServerWorld world, DungeonDefinition dungeon, BlockPos pos, BlockState broken,
			boolean creative, long now) {
		// Breaking any part of a multi-block ore counts as breaking the block the mine tracks.
		BlockPos orePos = broken.getBlock() instanceof DepletableOre depletable ? depletable.getOrePos(broken, pos) : pos;
		boolean changed = false;
		for (MineDefinition mine : dungeon.getMines()) {
			if (!mine.contains(orePos)) {
				continue;
			}
			MineOre ore = mine.getOre(orePos);
			if (ore == null) {
				continue;
			}
			if (creative) {
				mine.removeOre(ore);
				changed = true;
			} else if (!ore.isDepleted()) {
				changed |= deplete(world, mine, ore, now, true);
			}
		}
		return changed;
	}

	/** Marks an ore as mined out and, when the spot is empty, puts the filler block there. */
	private boolean deplete(ServerWorld world, MineDefinition mine, MineOre ore, long now, boolean placeFiller) {
		Optional<BlockState> oreState = parseState(ore.getState());
		if (oreState.isEmpty()) {
			return false;
		}
		ore.setDepletedUntil(Math.max(1L, now + mine.getIntervalMillis()));
		BlockPos pos = ore.getPos();
		BlockState current = world.getBlockState(pos);
		if (placeFiller && (current.isAir() || current.isReplaceable())) {
			world.setBlockState(pos, fillerFor(mine, oreState.get()), Block.NOTIFY_ALL);
		}
		return true;
	}

	/** Runs once per second for each dungeon whose world is loaded. Returns true when the saved data changed. */
	public boolean tick(ServerWorld world, DungeonDefinition dungeon, long now) {
		boolean changed = false;
		for (MineDefinition mine : dungeon.getMines()) {
			for (MineOre ore : mine.getOres()) {
				BlockPos pos = ore.getPos();
				if (!isLoaded(world, pos)) {
					continue;
				}
				Optional<BlockState> oreState = parseState(ore.getState());
				if (oreState.isEmpty()) {
					continue;
				}
				BlockState current = world.getBlockState(pos);
				boolean present = current.isOf(oreState.get().getBlock());
				if (!ore.isDepleted()) {
					if (!present) {
						// Removed without a player breaking it (explosion, piston, another mod...).
						changed |= deplete(world, mine, ore, now, true);
					}
					continue;
				}
				if (present) {
					// Put back by hand.
					ore.setDepletedUntil(0L);
					changed = true;
					continue;
				}
				if (mine.isEnabled() && now >= ore.getDepletedUntil() && restore(world, ore, oreState.get())) {
					changed = true;
				}
			}
		}
		return changed;
	}

	/** Puts the ore back unless a block entity or a living entity occupies the spot. */
	private boolean restore(ServerWorld world, MineOre ore, BlockState oreState) {
		BlockPos pos = ore.getPos();
		BlockState current = world.getBlockState(pos);
		if (current.hasBlockEntity()) {
			return false;
		}
		if (!world.getEntitiesByClass(LivingEntity.class, new Box(pos), LivingEntity::isAlive).isEmpty()) {
			return false;
		}
		if (oreState.getBlock() instanceof DepletableOre depletable) {
			if (!depletable.canRestore(world, pos, oreState)) {
				return false;
			}
			depletable.restore(world, pos, oreState);
		} else {
			world.setBlockState(pos, oreState, Block.NOTIFY_ALL);
		}
		ore.setDepletedUntil(0L);
		return true;
	}

	/** Restores every depleted ore of the mine in loaded chunks, ignoring the timer. Returns how many. */
	public int restoreAll(ServerWorld world, MineDefinition mine) {
		int restored = 0;
		for (MineOre ore : mine.getOres()) {
			if (!ore.isDepleted() || !isLoaded(world, ore.getPos())) {
				continue;
			}
			Optional<BlockState> oreState = parseState(ore.getState());
			if (oreState.isPresent() && restore(world, ore, oreState.get())) {
				restored++;
			}
		}
		return restored;
	}

	/** Before forgetting a dungeon: put its mined-out ores back so the build is not left damaged. */
	public void restoreDungeon(ServerWorld world, DungeonDefinition dungeon) {
		for (MineDefinition mine : dungeon.getMines()) {
			restoreAll(world, mine);
		}
	}

	// ---------------------------------------------------------------- capture

	/**
	 * Scans the mine area and merges the result with the current ores: new ores are added, mined-out ones
	 * are kept and positions that are no longer ore are dropped. Returns an error message or null.
	 */
	public String capture(ServerWorld world, MineDefinition mine) {
		BlockPos min = mine.getMin();
		BlockPos max = mine.getMax();
		for (int chunkX = min.getX() >> 4; chunkX <= max.getX() >> 4; chunkX++) {
			for (int chunkZ = min.getZ() >> 4; chunkZ <= max.getZ() >> 4; chunkZ++) {
				if (!world.isChunkLoaded(chunkX, chunkZ)) {
					return "The whole mine area must be loaded to capture it. Stand closer and try again.";
				}
			}
		}

		Map<Long, MineOre> previous = new LinkedHashMap<>();
		for (MineOre ore : mine.getOres()) {
			previous.put(ore.getPackedPos(), ore);
		}
		List<MineOre> captured = new ArrayList<>();
		for (BlockPos pos : BlockPos.iterate(min, max)) {
			BlockState state = world.getBlockState(pos);
			MineOre existing = previous.remove(pos.asLong());
			if (isOre(state, mine)) {
				MineOre ore = existing != null ? existing : new MineOre(pos.toImmutable(), "");
				ore.setState(BlockArgumentParser.stringifyBlockState(state));
				ore.setDepletedUntil(0L);
				captured.add(ore);
			} else if (existing != null && existing.isDepleted()) {
				captured.add(existing);
			}
			if (captured.size() > MAX_ORES_PER_MINE) {
				return "A mine can have at most " + MAX_ORES_PER_MINE + " ores. Make the area smaller.";
			}
		}
		// Mined-out ores left outside a resized area are put back before being forgotten.
		for (MineOre dropped : previous.values()) {
			if (dropped.isDepleted() && isLoaded(world, dropped.getPos())) {
				parseState(dropped.getState()).ifPresent(state -> restore(world, dropped, state));
			}
		}
		mine.setOres(captured);
		return null;
	}

	// ---------------------------------------------------------------- validation helpers for the GUI

	/** Parses "a:b, c:d" into block IDs added to {@code out}. Returns an error message, or null. */
	public static String parseExtraBlocks(String text, List<String> out) {
		if (text == null || text.isBlank()) {
			return null;
		}
		for (String part : text.split("[,\\s]+")) {
			if (part.isEmpty()) {
				continue;
			}
			Identifier id = Identifier.tryParse(part.toLowerCase(Locale.ROOT));
			if (id == null || !Registries.BLOCK.containsId(id) || Registries.BLOCK.get(id).getDefaultState().isAir()) {
				return "Extra block '" + part + "' is not a registered block.";
			}
			if (!out.contains(id.toString())) {
				out.add(id.toString());
			}
		}
		if (out.size() > MAX_EXTRA_BLOCKS) {
			return "A mine can have at most " + MAX_EXTRA_BLOCKS + " extra blocks.";
		}
		return null;
	}

	/** Returns an error message or null; an empty filler means "automatic". */
	public String validateFiller(String filler) {
		if (filler == null || filler.isBlank()) {
			return null;
		}
		Optional<BlockState> state;
		try {
			state = Optional.of(BlockArgumentParser.block(Registries.BLOCK.getReadOnlyWrapper(), filler.trim(), false).blockState());
		} catch (CommandSyntaxException | RuntimeException exception) {
			state = Optional.empty();
		}
		if (state.isEmpty()) {
			return "Filler '" + filler + "' is not a valid block.";
		}
		if (state.get().hasBlockEntity()) {
			return "The filler cannot be a block with an inventory or block entity.";
		}
		return null;
	}
}
