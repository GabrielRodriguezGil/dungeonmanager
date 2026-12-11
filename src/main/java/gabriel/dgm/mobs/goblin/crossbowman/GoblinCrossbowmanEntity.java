package gabriel.dgm.mobs.goblin.crossbowman;

import gabriel.dgm.mobs.goblin.GoblinEntity;
import org.joml.Vector3f;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Goblin crossbowman (floor 2+): a slow, heavy shooter. It plants itself, aims for one second with a visible red
 * line and a crossbow click, and fires a {@link GoblinBoltEntity} that partly ignores armour, Protection and
 * Resistance. Then it reloads (~3.5 s). See {@link GoblinCrossbowAttackGoal}.
 * <p>
 * Like the archer it holds nothing: the crossbow is part of the GeckoLib model and the shot is our own, so mods that
 * rescale crossbow shots by mobs do not apply. {@code attack_damage} is the total damage of each bolt.
 */
public class GoblinCrossbowmanEntity extends GoblinEntity {
	public static final byte STATE_IDLE = 0;
	public static final byte STATE_AIMING = 1;
	public static final byte STATE_RELOADING = 2;
	private static final float BOLT_SPEED = 3.0F;
	/** Height of the crossbow above the feet (the model holds it at shoulder height). */
	private static final double MUZZLE_HEIGHT = 0.6D;
	private static final DustParticleEffect AIM_DUST = new DustParticleEffect(new Vector3f(1.0F, 0.08F, 0.05F), 0.6F);
	private static final RawAnimation AIM = RawAnimation.begin().thenPlayAndHold("aim");
	private static final RawAnimation SHOOT_AND_RELOAD = RawAnimation.begin().thenPlay("attack").thenPlayAndHold("reload");
	private static final TrackedData<Byte> STATE =
		DataTracker.registerData(GoblinCrossbowmanEntity.class, TrackedDataHandlerRegistry.BYTE);

	public GoblinCrossbowmanEntity(EntityType<? extends GoblinCrossbowmanEntity> type, World world) {
		super(type, world);
	}

	/**
	 * Base stats: tougher than the archer and a heavier shot (5 per bolt against the archer's 2), vanilla-scale
	 * because Prominence multiplies mob damage by the player's level.
	 */
	public static DefaultAttributeContainer.Builder createGoblinCrossbowmanAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 300.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.26D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 28.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 3.0D);
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(STATE, STATE_IDLE);
	}

	public byte getShotState() {
		return dataTracker.get(STATE);
	}

	public void setShotState(byte state) {
		dataTracker.set(STATE, state);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(2, new GoblinCrossbowAttackGoal(this, 1.0D));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.8D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	public Vec3d getMuzzlePos() {
		return new Vec3d(getX(), getY() + MUZZLE_HEIGHT, getZ());
	}

	/** Red dotted line from the crossbow to {@code aim}, cut at the first block. Server side, seen by everyone. */
	public void drawAimLine(Vec3d aim) {
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		Vec3d from = getMuzzlePos();
		HitResult blockHit = world.raycast(new RaycastContext(from, aim, RaycastContext.ShapeType.COLLIDER,
			RaycastContext.FluidHandling.NONE, this));
		Vec3d to = blockHit.getType() == HitResult.Type.MISS ? aim : blockHit.getPos();
		Vec3d step = to.subtract(from);
		double length = step.length();
		int points = (int) (length / 0.5D);
		if (points <= 0) {
			return;
		}
		step = step.multiply(1.0D / points);
		for (int i = 1; i <= points; i++) {
			Vec3d p = from.add(step.multiply(i));
			world.spawnParticles(AIM_DUST, p.x, p.y, p.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
		}
	}

	/** Fires one bolt straight at {@code aim}. Each hit deals attack_damage, split as described in GoblinBoltEntity. */
	public void shootAt(Vec3d aim) {
		double damage = getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
		GoblinBoltEntity bolt = new GoblinBoltEntity(getWorld(), this, damage);
		Vec3d from = getMuzzlePos();
		bolt.setPosition(from.x, from.y, from.z);
		Vec3d dir = aim.subtract(from);
		bolt.setVelocity(dir.x, dir.y, dir.z, BOLT_SPEED, 0.0F);
		playSound(SoundEvents.ITEM_CROSSBOW_SHOOT, 1.0F, 0.8F + getRandom().nextFloat() * 0.1F);
		getWorld().spawnEntity(bolt);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 4, state ->
			state.setAndContinue(state.isMoving() ? WALK : IDLE)));
		controllers.add(new AnimationController<>(this, "attack", 2, state -> {
			byte shot = getShotState();
			if (shot == STATE_AIMING) {
				return state.setAndContinue(AIM);
			}
			if (shot == STATE_RELOADING) {
				return state.setAndContinue(SHOOT_AND_RELOAD);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}
}
