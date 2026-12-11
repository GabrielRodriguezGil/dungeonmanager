package gabriel.dgm.mobs.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import gabriel.dgm.blocks.ModBlocks;
import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.block.BlockState;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * What a camp mob does without a target (phase 38), instead of vanilla's random wandering: it guards its spawn point
 * looking at the open side of the room, visits the props of the camp (stew pot, table, totem) and chats with other
 * mobs. It always ends up looking at something that makes sense, never at a wall.
 * <p>
 * Priority 4: above wandering and looking around (5+), below every attack, so a target interrupts it at once. Each mob
 * claims the block it stands on ({@link DungeonMobEntity#getCampSpot}), so two mobs never pick the same one.
 * Boss zones and the big mobs only guard ({@link DungeonMobEntity#isCampGuardOnly}).
 */
public class CampRoutineGoal extends Goal {
	private enum Activity { GUARD, PROP, CHAT }

	private static final double SPEED = 0.7D;
	private static final int REPATH_TICKS = 20;
	private static final int MAX_WALK_TICKS = 300;
	private static final double ARRIVE_DISTANCE = 0.5D;
	/** The navigation may stop a bit short of the block: this close is good enough. */
	private static final double CLOSE_ENOUGH = 1.3D;
	/** Pushed farther than this from its spot, the mob walks back to it. */
	private static final double PUSHED_DISTANCE = 2.0D;

	/** A guard spot this close to the spawn point counts as its post (the corner of the second ring, and a bit). */
	private static final double POST_RADIUS = 3.5D;

	private static final int PROP_RADIUS = 16;
	private static final int PROP_HEIGHT = 3;
	private static final int PROP_SCAN_TICKS = 1200;
	private static final double CHAT_RADIUS = 12.0D;

	private static final int VIEW_DIRECTIONS = 16;
	private static final double VIEW_DISTANCE = 12.0D;
	/** A direction counts as open when its view is at least this share of the longest one. */
	private static final double OPEN_SHARE = 0.6D;

	private final DungeonMobEntity actor;
	private final List<BlockPos> props = new ArrayList<>();
	private long nextPropScan;

	private Activity activity = Activity.GUARD;
	private Vec3d spot;
	private boolean walking;
	private int walkTicks;
	private int repathIn;
	private int actTicksLeft;
	private int lookTicksLeft;
	private Vec3d lookAt;
	private DungeonMobEntity partner;

	public CampRoutineGoal(DungeonMobEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		return actor.getCampArea() != null && actor.getCampHome() != null && actor.getTarget() == null
			&& actor.getPatrolPath() == null && !actor.isReturningToCamp();
	}

	@Override
	public boolean shouldContinue() {
		return canStart();
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void start() {
		// Spawn, end of a fight, reload: back to its post first.
		startGuard();
	}

	@Override
	public void stop() {
		actor.getNavigation().stop();
		actor.setCampSpot(null);
		spot = null;
		partner = null;
		walking = false;
	}

	@Override
	public void tick() {
		if (spot == null) {
			startGuard();
		}
		if (activity == Activity.CHAT && !isPartnerAvailable()) {
			startGuard();
		}
		if (walking) {
			tickWalk();
		} else {
			tickAct();
		}
	}

	// ------------------------------------------------------------------ walking

	private void tickWalk() {
		double distance = horizontalDistance(spot);
		boolean closeY = Math.abs(spot.y - actor.getY()) < 1.5D;
		if (closeY && distance <= ARRIVE_DISTANCE) {
			arrive();
			return;
		}
		boolean idle = actor.getNavigation().isIdle();
		if (idle && closeY && distance <= CLOSE_ENOUGH && walkTicks > 0) {
			arrive();
			return;
		}
		if (++walkTicks > MAX_WALK_TICKS) {
			giveUpWalking();
			return;
		}
		if (--repathIn <= 0) {
			repathIn = REPATH_TICKS;
			actor.getNavigation().startMovingTo(spot.x, spot.y, spot.z, SPEED);
		}
	}

	/** The spot cannot be reached: guard the post instead or, if that is the post, stay right here. */
	private void giveUpWalking() {
		if (activity != Activity.GUARD) {
			startGuard();
			return;
		}
		spot = actor.getPos();
		actor.setCampSpot(actor.getBlockPos());
		arrive();
	}

	private void walkTo(Activity next, Vec3d target) {
		activity = next;
		spot = target;
		actor.setCampSpot(BlockPos.ofFloored(target));
		walking = true;
		walkTicks = 0;
		repathIn = 0;
	}

	private void arrive() {
		actor.getNavigation().stop();
		walking = false;
		lookTicksLeft = 0;
		Random random = actor.getRandom();
		switch (activity) {
			case GUARD -> actTicksLeft = random.nextBetween(200, 500);
			case PROP -> actTicksLeft = random.nextBetween(160, 300);
			case CHAT -> {
				actTicksLeft = random.nextBetween(120, 240);
				if (!partner.getCampRoutine().joinChat(actor, actTicksLeft)) {
					startGuard();
				}
			}
		}
	}

	// ------------------------------------------------------------------ acting

	private void tickAct() {
		if (horizontalDistance(spot) > PUSHED_DISTANCE) {
			if (activity == Activity.CHAT) {
				startGuard();
			} else {
				walkTo(activity, spot);
			}
			return;
		}
		if (--actTicksLeft <= 0) {
			pickNext();
			return;
		}
		if (activity == Activity.CHAT) {
			actor.getLookControl().lookAt(partner, 30.0F, 30.0F);
			if (actor.getRandom().nextInt(80) == 0) {
				actor.playAmbientSound();
			}
			return;
		}
		if (activity == Activity.GUARD && --lookTicksLeft <= 0) {
			lookTicksLeft = actor.getRandom().nextBetween(80, 180);
			lookAt = pickOpenView();
		}
		if (lookAt != null) {
			actor.getLookControl().lookAt(lookAt.x, lookAt.y, lookAt.z);
		}
	}

	/** Alternates the post with the props and the chats, so the camp is never left without guards. */
	private void pickNext() {
		if (actor.isCampGuardOnly()) {
			actTicksLeft = actor.getRandom().nextBetween(200, 500);
			return;
		}
		float roll = actor.getRandom().nextFloat();
		if (activity == Activity.GUARD) {
			boolean chatFirst = roll < 0.35F;
			if (roll < 0.75F && (chatFirst ? startChat() || startProp() : startProp() || startChat())) {
				return;
			}
		} else if (roll < 0.35F && startProp()) {
			return;
		}
		if (activity == Activity.GUARD && spot.squaredDistanceTo(actor.getCampHome()) <= POST_RADIUS * POST_RADIUS) {
			// Still at its post: keep the same block instead of shuffling around.
			actTicksLeft = actor.getRandom().nextBetween(200, 500);
			return;
		}
		startGuard();
	}

	// ------------------------------------------------------------------ guard

	private void startGuard() {
		partner = null;
		lookAt = null;
		Vec3d home = actor.getCampHome();
		BlockPos homePos = BlockPos.ofFloored(home);
		List<BlockPos> claimed = claimedSpots();
		if (!claimed.contains(homePos)) {
			walkTo(Activity.GUARD, home);
			return;
		}
		// Several mobs share the spawn point: each one takes its own block around it.
		for (int radius = 1; radius <= 2; radius++) {
			BlockPos free = freeSpotAround(homePos, radius, claimed);
			if (free != null) {
				walkTo(Activity.GUARD, Vec3d.ofBottomCenter(free));
				return;
			}
		}
		walkTo(Activity.GUARD, home);
	}

	/** A point in one of the open directions around the mob: the longest views, so it never faces a near wall. */
	private Vec3d pickOpenView() {
		Vec3d eye = actor.getEyePos();
		double[] views = new double[VIEW_DIRECTIONS];
		double longest = 0.0D;
		for (int i = 0; i < VIEW_DIRECTIONS; i++) {
			Vec3d end = eye.add(viewDirection(i).multiply(VIEW_DISTANCE));
			HitResult hit = actor.getWorld().raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.NONE, actor));
			views[i] = hit.getType() == HitResult.Type.MISS ? VIEW_DISTANCE : hit.getPos().distanceTo(eye);
			longest = Math.max(longest, views[i]);
		}
		List<Vec3d> open = new ArrayList<>();
		for (int i = 0; i < VIEW_DIRECTIONS; i++) {
			if (views[i] >= longest * OPEN_SHARE) {
				open.add(eye.add(viewDirection(i).multiply(VIEW_DISTANCE)));
			}
		}
		return open.get(actor.getRandom().nextInt(open.size()));
	}

	private static Vec3d viewDirection(int index) {
		float angle = index * MathHelper.TAU / VIEW_DIRECTIONS;
		return new Vec3d(MathHelper.cos(angle), 0.0D, MathHelper.sin(angle));
	}

	// ------------------------------------------------------------------ props

	private boolean startProp() {
		scanProps();
		if (props.isEmpty()) {
			return false;
		}
		List<BlockPos> claimed = claimedSpots();
		Collections.shuffle(props, new java.util.Random(actor.getRandom().nextLong()));
		int tries = 0;
		for (BlockPos prop : props) {
			if (!isRoutineProp(actor.getWorld().getBlockState(prop))) {
				continue;
			}
			BlockPos free = freeSpotAround(prop, 1, claimed);
			if (free != null && canReach(free)) {
				partner = null;
				lookAt = Vec3d.ofCenter(prop);
				walkTo(Activity.PROP, Vec3d.ofBottomCenter(free));
				return true;
			}
			if (++tries >= 3) {
				break;
			}
		}
		return false;
	}

	/** Props near the spawn point, inside the camp. Scanned again every minute, in case the camp is redecorated. */
	private void scanProps() {
		World world = actor.getWorld();
		if (world.getTime() < nextPropScan) {
			return;
		}
		nextPropScan = world.getTime() + PROP_SCAN_TICKS;
		props.clear();
		BlockBox area = actor.getCampArea();
		BlockPos home = BlockPos.ofFloored(actor.getCampHome());
		BlockPos from = new BlockPos(Math.max(area.getMinX(), home.getX() - PROP_RADIUS),
			Math.max(area.getMinY(), home.getY() - PROP_HEIGHT), Math.max(area.getMinZ(), home.getZ() - PROP_RADIUS));
		BlockPos to = new BlockPos(Math.min(area.getMaxX(), home.getX() + PROP_RADIUS),
			Math.min(area.getMaxY(), home.getY() + PROP_HEIGHT), Math.min(area.getMaxZ(), home.getZ() + PROP_RADIUS));
		if (!world.isRegionLoaded(from, to)) {
			return;
		}
		for (BlockPos pos : BlockPos.iterate(from, to)) {
			BlockState state = world.getBlockState(pos);
			// The totem has two halves: only the lower one, next to the floor, has free spots around it.
			if (isRoutineProp(state) && !world.getBlockState(pos.down()).isOf(state.getBlock())) {
				props.add(pos.toImmutable());
			}
		}
	}

	private static boolean isRoutineProp(BlockState state) {
		return state.isOf(ModBlocks.GOBLIN_STEW_POT) || state.isOf(ModBlocks.GOBLIN_TABLE)
			|| state.isOf(ModBlocks.GOBLIN_TOTEM);
	}

	// ------------------------------------------------------------------ chat

	private boolean startChat() {
		List<DungeonMobEntity> others = campMates(CHAT_RADIUS);
		Collections.shuffle(others, new java.util.Random(actor.getRandom().nextLong()));
		List<BlockPos> claimed = claimedSpots();
		int tries = 0;
		for (DungeonMobEntity other : others) {
			if (!other.getCampRoutine().canChat() || !actor.getVisibilityCache().canSee(other)) {
				continue;
			}
			BlockPos free = freeSpotAround(other.getBlockPos(), 1, claimed);
			if (free != null && canReach(free)) {
				partner = other;
				walkTo(Activity.CHAT, Vec3d.ofBottomCenter(free));
				return true;
			}
			if (++tries >= 3) {
				break;
			}
		}
		return false;
	}

	/** True while the mob stands at its post or at a prop, free to talk. */
	private boolean canChat() {
		return spot != null && !walking && activity != Activity.CHAT && !actor.isCampGuardOnly()
			&& actor.getTarget() == null;
	}

	/** Another mob arrived to talk: face it for as long as the chat lasts. The mob stays on its own spot. */
	private boolean joinChat(DungeonMobEntity other, int ticks) {
		if (!canChat()) {
			return false;
		}
		activity = Activity.CHAT;
		partner = other;
		actTicksLeft = ticks;
		return true;
	}

	/** While walking, the partner must still be free; while talking, it must still be talking to this mob. */
	private boolean isPartnerAvailable() {
		if (partner == null || !partner.isAlive() || partner.isRemoved() || partner.getTarget() != null) {
			return false;
		}
		CampRoutineGoal other = partner.getCampRoutine();
		return walking ? other.canChat() : other.activity == Activity.CHAT && other.partner == actor;
	}

	// ------------------------------------------------------------------ spots

	/** Other dungeon mobs of the same camp. */
	private List<DungeonMobEntity> campMates(double radius) {
		Box box = actor.getBoundingBox().expand(radius, 4.0D, radius);
		return new ArrayList<>(actor.getWorld().getEntitiesByClass(DungeonMobEntity.class, box,
			other -> other != actor && other.isAlive() && actor.getCampArea().equals(other.getCampArea())));
	}

	private List<BlockPos> claimedSpots() {
		List<BlockPos> claimed = new ArrayList<>();
		for (DungeonMobEntity other : campMates(PROP_RADIUS * 2.0D)) {
			if (other.getCampSpot() != null) {
				claimed.add(other.getCampSpot());
			}
		}
		return claimed;
	}

	/** A random free block on the ring around {@code center} where the mob fits, or {@code null}. */
	private BlockPos freeSpotAround(BlockPos center, int radius, List<BlockPos> claimed) {
		List<BlockPos> free = new ArrayList<>();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
					continue;
				}
				for (int dy = 0; dy >= -1; dy--) {
					BlockPos pos = center.add(dx, dy, dz);
					if (!claimed.contains(pos) && canStandAt(pos)) {
						free.add(pos);
						break;
					}
				}
			}
		}
		return free.isEmpty() ? null : free.get(actor.getRandom().nextInt(free.size()));
	}

	private boolean canStandAt(BlockPos pos) {
		World world = actor.getWorld();
		if (!actor.getCampArea().contains(pos)) {
			return false;
		}
		BlockPos below = pos.down();
		if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)
				|| !world.getFluidState(pos).isEmpty()) {
			return false;
		}
		Box box = actor.getDimensions(actor.getPose()).getBoxAt(Vec3d.ofBottomCenter(pos));
		return world.isSpaceEmpty(actor, box);
	}

	private boolean canReach(BlockPos pos) {
		Path path = actor.getNavigation().findPathTo(pos, 0);
		return path != null && path.reachesTarget();
	}

	private double horizontalDistance(Vec3d point) {
		double dx = point.x - actor.getX();
		double dz = point.z - actor.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}
}
