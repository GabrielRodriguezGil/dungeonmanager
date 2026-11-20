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

	private ModEffects() {
	}

	/** Loads the class so the effects are registered during mod initialization. */
	public static void register() {
	}
}
