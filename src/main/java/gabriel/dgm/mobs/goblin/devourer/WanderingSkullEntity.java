package gabriel.dgm.mobs.goblin.devourer;

import java.util.UUID;

import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import org.joml.Vector3f;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Wandering skull thrown by the {@link GoblinDevourerEntity} ({@code dungeonmanager:wandering_skull}, fase 30a). It
 * rises from the boss's back wrapped in green fire and chases one player slowly (slower than a walking player), so it
 * can be outrun. It explodes when it touches a player or after {@link #LIFETIME} ticks, hurting the players in
 * {@link #BLAST_RADIUS} ({@code dungeonmanager:goblin_devourer_skull}).
 * <p>
 * A single hit of a player shoots it down: melee, arrows, the mage's orbs or anything whose attacker is a player. It
 * never hurts the mod's mobs, does not break blocks and is never saved: if it unloads it is gone (the boss grows its
 * skull back anyway).
 */
public class WanderingSkullEntity extends ProjectileEntity implements GeoEntity {
	/** Blocks per tick: a walking player does ~0.22, sprinting ~0.28. */
	public static final double SPEED = 0.19D;
	/** How fast it turns towards its target (0-1, share of the wanted velocity taken each tick). */
	private static final double TURN = 0.12D;
	/** Ticks it rises out of the boss's back before chasing. */
	private static final int RISE_TICKS = 10;
	/** It explodes by itself after 6 s. */
	public static final int LIFETIME = 120;
	public static final double BLAST_RADIUS = 2.0D;
	/** Extra margin around its box that counts as touching a player. */
	private static final double TOUCH_MARGIN = 0.2D;
	private static final DustParticleEffect GREEN_FIRE = new DustParticleEffect(new Vector3f(0.4F, 1.0F, 0.25F), 1.0F);
	private static final RawAnimation FLY = RawAnimation.begin().thenLoop("fly");

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	private float damage;
	private float manaShare;
	private UUID targetUuid;

	public WanderingSkullEntity(EntityType<? extends WanderingSkullEntity> type, World world) {
		super(type, world);
		setNoGravity(true);
	}

	/** Throws a skull from {@code from} (the boss's back) at {@code target}. Server only. */
	public static WanderingSkullEntity launch(ServerWorld world, GoblinDevourerEntity owner, Vec3d from,
			PlayerEntity target, float damage) {
		WanderingSkullEntity skull = new WanderingSkullEntity(ModMobs.WANDERING_SKULL, world);
		skull.setOwner(owner);
		skull.damage = damage;
		skull.manaShare = owner.getManaShare();
		skull.targetUuid = target.getUuid();
		skull.refreshPositionAndAngles(from.x, from.y - skull.getHeight() / 2.0D, from.z, owner.getYaw(), 0.0F);
		Vec3d toTarget = target.getPos().subtract(from).multiply(1.0D, 0.0D, 1.0D);
		Vec3d out = toTarget.lengthSquared() > 1.0E-4D ? toTarget.normalize().multiply(0.08D) : Vec3d.ZERO;
		skull.setVelocity(out.add(0.0D, 0.18D, 0.0D));
		world.spawnEntity(skull);
		return skull;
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
		move(MovementType.SELF, velocity);
		if (velocity.horizontalLengthSquared() > 1.0E-4D) {
			setYaw((float) (MathHelper.atan2(velocity.z, velocity.x) * 180.0D / Math.PI) - 90.0F);
		}
		if (world.isClient) {
			world.addParticle(GREEN_FIRE, getX() + (random.nextDouble() - 0.5D) * 0.4D, getY() + 0.3D + random.nextDouble() * 0.4D,
				getZ() + (random.nextDouble() - 0.5D) * 0.4D, 0.0D, 0.0D, 0.0D);
			if (age % 3 == 0) {
				world.addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.5D, getZ(), 0.0D, 0.02D, 0.0D);
			}
		}
	}

	/** Steers towards the target and explodes when due. Returns false if the skull was removed. */
	private boolean serverTick(ServerWorld world) {
		Entity owner = getOwner();
		if (!(owner instanceof GoblinDevourerEntity devourer) || !devourer.isAlive()) {
			fizzle(world);
			return false;
		}
		if (age >= LIFETIME || touchesPlayer(world)) {
			explode(world);
			return false;
		}
		Vec3d velocity = getVelocity();
		if (age < RISE_TICKS) {
			velocity = velocity.multiply(0.92D);
		} else {
			PlayerEntity target = findTarget(world);
			if (target != null) {
				Vec3d wanted = target.getPos().add(0.0D, target.getHeight() * 0.5D, 0.0D)
					.subtract(getPos().add(0.0D, getHeight() / 2.0D, 0.0D));
				if (wanted.lengthSquared() > 1.0E-4D) {
					velocity = velocity.lerp(wanted.normalize().multiply(SPEED), TURN);
				}
			} else {
				velocity = velocity.multiply(0.9D);
			}
			if (velocity.length() > SPEED) {
				velocity = velocity.normalize().multiply(SPEED);
			}
		}
		setVelocity(velocity);
		velocityModified = true;
		if (age % 10 == 0) {
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.HOSTILE,
				0.6F, 1.4F);
		}
		return true;
	}

	/** Its player, or the closest one around if that one is gone. */
	private PlayerEntity findTarget(ServerWorld world) {
		PlayerEntity target = targetUuid != null ? world.getPlayerByUuid(targetUuid) : null;
		if (target != null && target.isAlive() && !target.isSpectator() && !target.isCreative()
				&& target.squaredDistanceTo(this) < 32.0D * 32.0D) {
			return target;
		}
		PlayerEntity closest = world.getClosestPlayer(getX(), getY(), getZ(), 24.0D,
			EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR);
		targetUuid = closest != null ? closest.getUuid() : null;
		return closest;
	}

	private boolean touchesPlayer(ServerWorld world) {
		Box box = getBoundingBox().expand(TOUCH_MARGIN);
		return !world.getEntitiesByClass(PlayerEntity.class, box,
			player -> player.isAlive() && EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR.test(player)).isEmpty();
	}

	/** Blast of green fire: damages every player in {@link #BLAST_RADIUS} (players only). */
	private void explode(ServerWorld world) {
		Entity owner = getOwner();
		DamageSource source = new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE)
			.entryOf(GoblinDevourerEntity.SKULL_DAMAGE_TYPE), this, owner == null ? this : owner);
		Vec3d center = getPos().add(0.0D, getHeight() / 2.0D, 0.0D);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, new Box(center, center).expand(
				BLAST_RADIUS + 1.0D), EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			Vec3d body = player.getPos().add(0.0D, player.getHeight() / 2.0D, 0.0D);
			if (player.isAlive() && body.squaredDistanceTo(center) <= (BLAST_RADIUS + 0.5D) * (BLAST_RADIUS + 0.5D)) {
				ManaDamage.damage(player, source, damage, manaShare);
			}
		}
		world.spawnParticles(GREEN_FIRE, center.x, center.y, center.z, 50, BLAST_RADIUS * 0.4D, BLAST_RADIUS * 0.4D,
			BLAST_RADIUS * 0.4D, 0.0D);
		world.spawnParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 2, 0.3D, 0.3D, 0.3D, 0.0D);
		world.spawnParticles(ParticleTypes.SMOKE, center.x, center.y, center.z, 20, 0.5D, 0.5D, 0.5D, 0.05D);
		world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE,
			0.9F, 1.3F);
		world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_SKELETON_DEATH, SoundCategory.HOSTILE,
			1.0F, 0.6F);
		discard();
	}

	/** Shot down by a player: bursts into bone shards, no damage. */
	private void shatter(ServerWorld world) {
		Vec3d center = getPos().add(0.0D, getHeight() / 2.0D, 0.0D);
		world.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(Items.BONE)), center.x,
			center.y, center.z, 20, 0.2D, 0.2D, 0.2D, 0.1D);
		world.spawnParticles(GREEN_FIRE, center.x, center.y, center.z, 15, 0.3D, 0.3D, 0.3D, 0.0D);
		world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_SKELETON_HURT, SoundCategory.HOSTILE,
			1.2F, 0.7F);
		world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_BONE_BLOCK_BREAK, SoundCategory.HOSTILE,
			1.0F, 1.0F);
		discard();
	}

	/** The boss died or the fight reset: it just goes out. */
	private void fizzle(ServerWorld world) {
		world.spawnParticles(ParticleTypes.POOF, getX(), getY() + 0.3D, getZ(), 8, 0.2D, 0.2D, 0.2D, 0.02D);
		discard();
	}

	/** Any hit whose attacker is a player shoots it down. */
	@Override
	public boolean damage(DamageSource source, float amount) {
		if (isRemoved() || !(getWorld() instanceof ServerWorld world)) {
			return false;
		}
		if (source.getAttacker() instanceof PlayerEntity) {
			shatter(world);
			return true;
		}
		return false;
	}

	/** Players can target it with the crosshair, and arrows and orbs collide with it. */
	@Override
	public boolean canHit() {
		return true;
	}

	@Override
	public float getTargetingMargin() {
		return 0.3F;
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
		controllers.add(new AnimationController<>(this, "fly", 0, state -> state.setAndContinue(FLY)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}
}
