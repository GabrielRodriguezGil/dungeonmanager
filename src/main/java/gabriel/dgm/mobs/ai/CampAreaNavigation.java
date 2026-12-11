package gabriel.dgm.mobs.ai;

import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.ai.pathing.PathNodeNavigator;
import net.minecraft.world.World;

/** Vanilla land navigation with a {@link CampAreaNodeMaker}: camp mobs never path out of their camp area. */
public class CampAreaNavigation extends MobNavigation {
	public CampAreaNavigation(DungeonMobEntity mob, World world) {
		super(mob, world);
	}

	@Override
	protected PathNodeNavigator createPathNodeNavigator(int range) {
		// Called from the EntityNavigation constructor; the entity field is already set by then.
		nodeMaker = new CampAreaNodeMaker((DungeonMobEntity) entity);
		nodeMaker.setCanEnterOpenDoors(true);
		return new PathNodeNavigator(nodeMaker, range);
	}
}
