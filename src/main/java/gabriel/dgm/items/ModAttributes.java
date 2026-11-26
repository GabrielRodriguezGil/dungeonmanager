package gabriel.dgm.items;

import gabriel.dgm.DungeonManager;
import net.minecraft.entity.attribute.ClampedEntityAttribute;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Attributes of the mod (namespace {@code dungeonmanager}). Only what vanilla lacks: health, armor, toughness and
 * knockback resistance of the dungeon gear use the vanilla attributes.
 * <p>
 * Registered when this class loads, which happens the first time the player attributes are built (see
 * {@code PlayerAttributesMixin}, during bootstrap, before the registries freeze) or at mod init, whichever is first.
 */
public final class ModAttributes {
	/** Health points healed per second, applied every tick on the server ({@link HealthRegenHandler}). Players only. */
	public static final EntityAttribute HEALTH_REGEN = Registry.register(Registries.ATTRIBUTE,
		new Identifier(DungeonManager.MOD_ID, "generic.health_regen"),
		new ClampedEntityAttribute("attribute.name.dungeonmanager.generic.health_regen", 0.0D, 0.0D, 10_000.0D)
			.setTracked(true));

	private ModAttributes() {
	}

	/** Forces the class to load, which registers the attributes. */
	public static void register() {
	}
}
