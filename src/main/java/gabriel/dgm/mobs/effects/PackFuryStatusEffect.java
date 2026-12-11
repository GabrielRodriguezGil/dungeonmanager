package gabriel.dgm.mobs.effects;

import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;

/**
 * "Pack Fury": given by the goblin wolf rider's howl to the mod's mobs around it. +20 % movement speed and +30 %
 * attack damage, both multiplying the total, so it scales the same on a goblin warrior (damage 2) as on the rider
 * (damage 6). Vanilla Strength adds a flat +3, which would more than double a weak goblin's hits.
 */
public class PackFuryStatusEffect extends StatusEffect {
	public PackFuryStatusEffect() {
		super(StatusEffectCategory.BENEFICIAL, 0xB0301E);
		addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, "6f1d3c52-8a2e-4b8e-9d0f-2c7a5b1e4a01", 0.2D,
			EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
		addAttributeModifier(EntityAttributes.GENERIC_ATTACK_DAMAGE, "6f1d3c52-8a2e-4b8e-9d0f-2c7a5b1e4a02", 0.3D,
			EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
	}
}
