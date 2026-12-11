package gabriel.dgm.mobs.effects;

import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;

/**
 * "Rooted": the goblin shaman's roots hold the target in place. It only zeroes the movement speed through a vanilla
 * effect attribute modifier, so it is removed by itself when the effect ends (also after a server restart) and
 * never leaves a player stuck. Jumping on the spot is still possible.
 */
public class RootedStatusEffect extends StatusEffect {
	private static final String MODIFIER_UUID = "6c1f3b7e-2d4a-4f58-9a61-3e0b9d5c7a21";

	public RootedStatusEffect() {
		super(StatusEffectCategory.HARMFUL, 0x7FE0C0);
		addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, MODIFIER_UUID, -1.0D,
			EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
	}
}
