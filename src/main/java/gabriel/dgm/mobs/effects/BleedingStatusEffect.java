package gabriel.dgm.mobs.effects;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;

/**
 * "Bleeding": applied by the Goblin Berserker's X slash. The effect itself only shows the icon and the red
 * particles; the damage over time is dealt by the berserker that caused it ({@link gabriel.dgm.mobs.goblin.berserker.GoblinBerserkerEntity}), with
 * itself as the attacker so Prominence scales it like any other mob hit. If the berserker dies, the bleeding stops
 * hurting.
 */
public class BleedingStatusEffect extends StatusEffect {
	public BleedingStatusEffect() {
		super(StatusEffectCategory.HARMFUL, 0x8A0A0A);
	}
}
