package gabriel.dgm.mobs.ai;

import net.minecraft.entity.LivingEntity;

/** Ranged mob that swats a target that gets too close with its staff (used by {@link KiteGoal}). */
public interface StaffStriker {
	/** Hits and pushes away a target within melee reach. Called on the server. */
	void staffStrike(LivingEntity target);
}
