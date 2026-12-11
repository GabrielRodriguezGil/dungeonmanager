package gabriel.dgm.mobs.ai;

import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.entity.ai.pathing.LandPathNodeMaker;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.world.BlockView;

/**
 * Land path node maker of the dungeon mobs: while a camp mob is inside its camp area, every block outside the area
 * counts as blocked. The pathfinder then stops at the edge (partial path) instead of chasing a target out of the
 * camp, and strafing ({@code MoveControl.strafeTo} checks {@link #getDefaultNodeType}) never steps out either.
 * A mob that is already outside paths freely, so it can walk back in.
 */
public class CampAreaNodeMaker extends LandPathNodeMaker {
	private final DungeonMobEntity owner;

	public CampAreaNodeMaker(DungeonMobEntity owner) {
		this.owner = owner;
	}

	@Override
	public PathNodeType getDefaultNodeType(BlockView world, int x, int y, int z) {
		if (!owner.isCampNodeAllowed(x, y, z)) {
			return PathNodeType.BLOCKED;
		}
		return super.getDefaultNodeType(world, x, y, z);
	}

	@Override
	public PathNodeType getNodeType(BlockView world, int x, int y, int z, MobEntity mob) {
		if (!owner.isCampNodeAllowed(x, y, z)) {
			return PathNodeType.BLOCKED;
		}
		return super.getNodeType(world, x, y, z, mob);
	}
}
