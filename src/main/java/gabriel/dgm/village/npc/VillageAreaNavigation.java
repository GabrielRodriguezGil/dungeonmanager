package gabriel.dgm.village.npc;

import net.minecraft.entity.ai.pathing.LandPathNodeMaker;
import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.ai.pathing.PathNodeNavigator;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

import gabriel.dgm.village.VillageManager;

/**
 * Land navigation of the village NPCs: every block outside the village box counts as blocked (same idea as the camp
 * mobs of the dungeon, in its own class to keep both systems apart). Opens and walks through wooden doors. Only looks at
 * loaded chunks, like any vanilla pathfinding, so it never loads terrain. Adventurers arriving or leaving may go out.
 */
public class VillageAreaNavigation extends MobNavigation {
	public VillageAreaNavigation(VillagerNpcEntity npc, World world) {
		super(npc, world);
		setCanPathThroughDoors(true);
		setCanEnterOpenDoors(true);
	}

	@Override
	protected PathNodeNavigator createPathNodeNavigator(int range) {
		nodeMaker = new AreaNodeMaker((VillagerNpcEntity) entity);
		nodeMaker.setCanEnterOpenDoors(true);
		nodeMaker.setCanOpenDoors(true);
		return new PathNodeNavigator(nodeMaker, range);
	}

	static final class AreaNodeMaker extends LandPathNodeMaker {
		private final VillagerNpcEntity owner;

		AreaNodeMaker(VillagerNpcEntity owner) {
			this.owner = owner;
		}

		private boolean allowed(int x, int y, int z) {
			if (owner.isAllowedOutside()) {
				return true;
			}
			BlockBox box = VillageManager.get().boxOf(owner.getVillageName());
			// Outside the box it may path freely, so a pushed-out NPC can walk back in.
			BlockPos at = owner.getBlockPos();
			return box == null || !inside(box, at.getX(), at.getY(), at.getZ()) || inside(box, x, y, z);
		}

		private static boolean inside(BlockBox box, int x, int y, int z) {
			return x >= box.getMinX() && x <= box.getMaxX() && y >= box.getMinY() && y <= box.getMaxY()
				&& z >= box.getMinZ() && z <= box.getMaxZ();
		}

		@Override
		public PathNodeType getDefaultNodeType(BlockView world, int x, int y, int z) {
			return allowed(x, y, z) ? super.getDefaultNodeType(world, x, y, z) : PathNodeType.BLOCKED;
		}

		@Override
		public PathNodeType getNodeType(BlockView world, int x, int y, int z, MobEntity mob) {
			return allowed(x, y, z) ? super.getNodeType(world, x, y, z, mob) : PathNodeType.BLOCKED;
		}
	}
}
