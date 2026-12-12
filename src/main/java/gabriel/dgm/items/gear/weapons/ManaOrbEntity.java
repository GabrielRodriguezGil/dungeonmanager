package gabriel.dgm.items.gear.weapons;

import java.util.List;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.stats.MagicSchool;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.goblin.devourer.WanderingSkullEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Mana orb of the mage staff ({@code dungeonmanager:mana_orb}, fase 29; {@code frost_orb} and {@code fire_orb} of the
 * frost and fire staffs since 1.55.0: same flight and damage, other look, particles and sounds). Flies straight without gravity and bursts on
 * the first block or creature it touches, or after {@link #MAX_AGE} ticks: the creature it hits takes the spell power
 * fixed when it was cast and every other creature within {@link #SPLASH_RADIUS} takes {@link #SPLASH_FACTOR} of it,
 * once. It never damages its caster, other players, pets of players or armor stands, and breaks no blocks.
 * <p>
 * The attacker of its damage is the caster, so the tank set penalty (fase 26b) applies to it as to any other hit.
 */
public class ManaOrbEntity extends ProjectileEntity implements GeoEntity {
	public static final RegistryKey<DamageType> DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "mana_orb"));
	/** Blocks per tick. */
	public static final double SPEED = 1.5D;
	/** Radius of the burst, in blocks. */
	public static final double SPLASH_RADIUS = 3.0D;
	/** Share of the spell power the creatures around the hit one take. */
	public static final double SPLASH_FACTOR = 0.6D;
	private static final int MAX_AGE = 30;
	private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");
	private static final String POWER_NBT_KEY = "ManaOrbPower";

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	private double power;

	public ManaOrbEntity(EntityType<? extends ManaOrbEntity> type, World world) {
		super(type, world);
		setNoGravity(true);
	}

	public ManaOrbEntity(World world, LivingEntity caster, double power, MagicSchool school) {
		this(typeOf(school), world);
		setOwner(caster);
		this.power = power;
	}

	/** The entity type of the orb of a school. */
	public static EntityType<ManaOrbEntity> typeOf(MagicSchool school) {
		return switch (school) {
			case FROST -> ModMobs.FROST_ORB;
			case FIRE -> ModMobs.FIRE_ORB;
			default -> ModMobs.MANA_ORB;
		};
	}

	/** The school of this orb, from its entity type. */
	public MagicSchool school() {
		EntityType<?> type = getType();
		return type == ModMobs.FROST_ORB ? MagicSchool.FROST : type == ModMobs.FIRE_ORB ? MagicSchool.FIRE
			: MagicSchool.ARCANE;
	}

	@Override
	protected void initDataTracker() {
	}

	@Override
	public void tick() {
		super.tick();
		World world = getWorld();
		if (!world.isClient) {
			if (age > MAX_AGE) {
				burst(null);
				return;
			}
			HitResult hit = ProjectileUtil.getCollision(this, this::canHit);
			if (hit.getType() != HitResult.Type.MISS) {
				onCollision(hit);
				if (isRemoved()) {
					return;
				}
			}
		}
		Vec3d velocity = getVelocity();
		setPosition(getX() + velocity.x, getY() + velocity.y, getZ() + velocity.z);
		ProjectileUtil.setRotationFromVelocity(this, 1.0F);
		if (world.isClient) {
			MagicSchool school = school();
			world.addParticle(trail(school), getX(), getY() + 0.25D, getZ(), 0.0D, 0.0D, 0.0D);
			if (random.nextInt(2) == 0) {
				world.addParticle(secondary(school), getX(), getY() + 0.25D, getZ(), 0.0D, 0.0D, 0.0D);
			}
		}
	}

	@Override
	protected void onEntityHit(EntityHitResult entityHitResult) {
		burst(entityHitResult.getEntity());
	}

	@Override
	protected void onBlockHit(BlockHitResult blockHitResult) {
		super.onBlockHit(blockHitResult);
		burst(null);
	}

	/** Damages the hit creature (if any) and the ones around it, then vanishes. Server only. */
	private void burst(@Nullable Entity hit) {
		if (!(getWorld() instanceof ServerWorld server) || isRemoved()) {
			return;
		}
		Entity owner = getOwner();
		DamageSource source = new DamageSource(
			server.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DAMAGE_TYPE),
			this, owner == null ? this : owner);
		if (hit instanceof LivingEntity living && canDamage(living, owner)) {
			living.damage(source, (float) power);
		} else if (hit instanceof WanderingSkullEntity skull) {
			// The Goblin Devourer's skulls are not living, but the mage can shoot them down (fase 30a).
			skull.damage(source, (float) power);
		}
		Vec3d center = hit != null ? hit.getPos().add(0.0D, hit.getHeight() / 2.0D, 0.0D) : getPos();
		float splash = (float) (power * SPLASH_FACTOR);
		if (splash > 0.0F) {
			List<LivingEntity> around = server.getEntitiesByClass(LivingEntity.class,
				new Box(center, center).expand(SPLASH_RADIUS),
				e -> e != hit && e.isAlive() && canDamage(e, owner)
					&& e.squaredDistanceTo(center) <= SPLASH_RADIUS * SPLASH_RADIUS);
			for (LivingEntity target : around) {
				target.damage(source, splash);
			}
		}
		MagicSchool school = school();
		server.spawnParticles(trail(school), center.x, center.y, center.z, 30, 0.6D, 0.6D, 0.6D, 0.12D);
		server.spawnParticles(secondary(school), center.x, center.y, center.z, 24, 1.2D, 0.6D, 1.2D, 0.05D);
		server.spawnParticles(ParticleTypes.FLASH, center.x, center.y, center.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
		switch (school) {
			case FROST -> {
				server.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_GLASS_BREAK,
					SoundCategory.PLAYERS, 1.0F, 1.3F);
				server.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_POWDER_SNOW_BREAK,
					SoundCategory.PLAYERS, 1.2F, 0.8F);
			}
			case FIRE -> {
				server.playSound(null, center.x, center.y, center.z, SoundEvents.ITEM_FIRECHARGE_USE,
					SoundCategory.PLAYERS, 1.0F, 0.9F);
				server.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST,
					SoundCategory.PLAYERS, 0.7F, 0.8F);
			}
			default -> {
				server.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK,
					SoundCategory.PLAYERS, 1.2F, 0.8F);
				server.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST,
					SoundCategory.PLAYERS, 0.8F, 1.2F);
			}
		}
		discard();
	}

	/** Main particle of the trail and the burst of a school. */
	private static ParticleEffect trail(MagicSchool school) {
		return switch (school) {
			case FROST -> ParticleTypes.SNOWFLAKE;
			case FIRE -> ParticleTypes.FLAME;
			default -> ParticleTypes.END_ROD;
		};
	}

	/** Second particle of the trail and the burst of a school. */
	private static ParticleEffect secondary(MagicSchool school) {
		return switch (school) {
			case FROST -> ParticleTypes.ITEM_SNOWBALL;
			case FIRE -> ParticleTypes.SMALL_FLAME;
			default -> ParticleTypes.WITCH;
		};
	}

	/** Not the caster, nor any player, nor a pet of a player, nor an armor stand. */
	private static boolean canDamage(LivingEntity target, @Nullable Entity owner) {
		if (target == owner || target instanceof PlayerEntity || target instanceof ArmorStandEntity) {
			return false;
		}
		return !(target instanceof Tameable pet && pet.getOwner() instanceof PlayerEntity);
	}

	@Override
	protected boolean canHit(Entity entity) {
		return entity != getOwner() && !(entity instanceof PlayerEntity) && super.canHit(entity);
	}

	@Override
	public boolean shouldRender(double distance) {
		return distance < 64.0D * 64.0D;
	}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putDouble(POWER_NBT_KEY, power);
	}

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		power = nbt.getDouble(POWER_NBT_KEY);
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
