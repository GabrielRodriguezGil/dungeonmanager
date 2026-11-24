package gabriel.dgm.mobs;

import gabriel.dgm.DungeonManager;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** Status effects added by the mod's mobs. */
public final class ModEffects {
	/** Applied by the goblin shaman's roots (see {@link ShamanRootEntity}). */
	public static final StatusEffect ROOTED = Registry.register(Registries.STATUS_EFFECT,
		new Identifier(DungeonManager.MOD_ID, "rooted"), new RootedStatusEffect());
	/** Applied by the Goblin Berserker's X slash (see {@link GoblinBerserkerEntity}). */
	public static final StatusEffect BLEEDING = Registry.register(Registries.STATUS_EFFECT,
		new Identifier(DungeonManager.MOD_ID, "bleeding"), new BleedingStatusEffect());
	/** Given by the goblin wolf rider's pack howl to the mod's mobs around (see {@link GoblinWolfRiderEntity#howl}). */
	public static final StatusEffect PACK_FURY = Registry.register(Registries.STATUS_EFFECT,
		new Identifier(DungeonManager.MOD_ID, "pack_fury"), new PackFuryStatusEffect());

	private ModEffects() {
	}

	/** Loads the class so the effects are registered during mod initialization. */
	public static void register() {
	}
}
