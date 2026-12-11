package gabriel.dgm.mobs.goblin.berserker;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Boomerang axe thrown by the {@link GoblinBerserkerEntity} ({@code dungeonmanager:berserker_axe}).
 * <ol>
 *   <li><b>Out:</b> flies straight, without gravity, towards where the player was, up to {@link #MAX_DISTANCE}
 *       blocks or until it hits a block.</li>
 *   <li><b>Back:</b> flies through blocks to the berserker's hand and disappears when it gets there.</li>
 * </ol>
 * It goes through players, hitting each one at most once on the way out and once on the way back, and never hurts
 * the mod's own mobs. Not saved: if it unloads, the berserker gets its axe back by itself.
 */
public class BerserkerAxeEntity extends ProjectileEntity implements GeoEntity {
	private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");
	private static final double OUT_SPEED = 0.8D;
	private static final double BACK_SPEED = 0.9D;
	private static final double MAX_DISTANCE = 14.0D;
	private static final double CATCH_DISTANCE = 1.5D;
	/** Safety limit: disappears after this many ticks even if it never got back. */
	private static final int MAX_AGE = 120;

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	private final Set<UUID> hitOut = new HashSet<>();
	private final Set<UUID> hitBack = new HashSet<>();
	private float damage;
	private boolean returning;
	private Vec3d origin;

	public BerserkerAxeEntity(EntityType<? extends BerserkerAxeEntity> type, World world) {
		super(type, world);
		setNoGravity(true);
	}

	public BerserkerAxeEntity(World world, GoblinBerserkerEntity owner, float damage) {
		this(ModMobs.BERSERKER_AXE, world);
		setOwner(owner);
		this.damage = damage;
	}

	/** Sets the outward flight towards {@code aim}. Call after positioning the axe. */
	public void launchTowards(Vec3d aim) {
		origin = getPos();
		Vec3d direction = aim.subtract(origin);
		if (direction.lengthSquared() < 1.0E-4D) {
			direction = new Vec3d(0.0D, 0.0D, 1.0D);
		}
		setVelocity(direction.normalize().multiply(OUT_SPEED));
		ProjectileUtil.setRotationFromVelocity(this, 1.0F);
	}

	@Override
	protected void initDataTracker() {
	}

	@Override
	public void tick() {
		super.tick();
		World world = getWorld();
		if (world instanceof ServerWorld server && !serverTick(server)) {
			return;
		}
		Vec3d velocity = getVelocity();
		setPosition(getX() + velocity.x, getY() + velocity.y, getZ() + velocity.z);
		ProjectileUtil.setRotationFromVelocity(this, 1.0F);
		if (world.isClient && age % 2 == 0) {
			world.addParticle(ParticleTypes.CRIT, getX(), getY() + 0.25D, getZ(), 0.0D, 0.0D, 0.0D);
		}
	}

	/** Steers the axe and hits players. Returns false if the axe was removed. */
	private boolean serverTick(ServerWorld world) {
		GoblinBerserkerEntity owner = getOwner() instanceof GoblinBerserkerEntity berserker ? berserker : null;
		if (owner == null || !owner.isAlive() || age > MAX_AGE) {
			if (owner != null) {
				owner.onAxeReturned();
			}
			discard();
			return false;
		}
		if (origin == null) {
			origin = getPos();
		}
		if (!returning) {
			HitResult wall = world.raycast(new RaycastContext(getPos(), getPos().add(getVelocity()),
				RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
			if (wall.getType() == HitResult.Type.BLOCK) {
				startReturn(world);
			} else if (getPos().squaredDistanceTo(origin) >= MAX_DISTANCE * MAX_DISTANCE) {
				startReturn(world);
			}
		}
		if (returning) {
			Vec3d toHand = owner.getHandPos().subtract(getPos());
			if (toHand.length() < CATCH_DISTANCE) {
				owner.onAxeReturned();
				world.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.ITEM_TRIDENT_RETURN,
					owner.getSoundCategory(), 1.2F, 0.7F);
				discard();
				return false;
			}
			setVelocity(toHand.normalize().multiply(BACK_SPEED));
		}
		hitPlayers(world, owner, returning ? hitBack : hitOut);
		velocityModified = true;
		if (age % 5 == 0) {
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP,
				owner.getSoundCategory(), 0.6F, 1.4F);
		}
		return true;
	}

	private void startReturn(ServerWorld world) {
		returning = true;
		noClip = true;
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_TRIDENT_HIT_GROUND, SoundCategory.HOSTILE,
			1.0F, 0.6F);
	}

	private void hitPlayers(ServerWorld world, GoblinBerserkerEntity owner, Set<UUID> alreadyHit) {
		Box box = getBoundingBox().stretch(getVelocity()).expand(0.3D);
		DamageSource source = new DamageSource(
			world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(GoblinBerserkerEntity.AXE_DAMAGE_TYPE),
			this, owner);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, box,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			if (player.isAlive() && alreadyHit.add(player.getUuid())
					&& ManaDamage.damage(player, source, damage, owner.getManaShare())) {
				world.spawnParticles(ParticleTypes.SWEEP_ATTACK, player.getX(), player.getBodyY(0.5D), player.getZ(),
					1, 0.0D, 0.0D, 0.0D, 0.0D);
			}
		}
	}

	/** Players cannot punch it out of the air. */
	@Override
	public boolean canHit() {
		return false;
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean shouldSave() {
		return false;
	}

	@Override
	public boolean shouldRender(double distance) {
		return distance < 64.0D * 64.0D;
	}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {
		// Never saved (see shouldSave).
	}

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {
		// Never saved (see shouldSave).
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(SPIN)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}
}
