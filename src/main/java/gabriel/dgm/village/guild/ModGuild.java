package gabriel.dgm.village.guild;

import gabriel.dgm.DungeonManager;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/** Registers the adventurers' guild counter (phase 35a). */
public final class ModGuild {
	public static final GuildCounterBlock COUNTER = Registry.register(Registries.BLOCK,
		new Identifier(DungeonManager.MOD_ID, "guild_counter"),
		new GuildCounterBlock(AbstractBlock.Settings.create().strength(2.0F, 3_600_000.0F).sounds(BlockSoundGroup.WOOD)
			.nonOpaque().pistonBehavior(PistonBehavior.BLOCK)));

	static {
		Registry.register(Registries.ITEM, new Identifier(DungeonManager.MOD_ID, "guild_counter"),
			new BlockItem(COUNTER, new FabricItemSettings()));
	}

	private ModGuild() {
	}

	public static void register() {
		GuildNetworking.register();
		// Second guard: only ops break a counter, whatever the breaking speed says.
		PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> !state.isOf(COUNTER) || player.hasPermissionLevel(2));
	}
}
