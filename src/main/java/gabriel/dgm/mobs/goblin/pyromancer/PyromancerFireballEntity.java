package gabriel.dgm.mobs.goblin.pyromancer;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Fireball of the goblin pyromancer ({@code dungeonmanager:pyromancer_fireball}). Slow (it can be dodged), straight,
 * without gravity, and it flies through every Dungeon Manager mob. On any hit it bursts in {@link #BLAST_RADIUS}:
 * the players inside take its damage ({@code dungeonmanager:goblin_pyromancer_fireball}) and catch fire. It is not a
 * vanilla explosion: it never breaks blocks, never hurts the mod's mobs and cannot be batted back.
 * <p>
 * Drawn with its own GeckoLib model (a burning core inside a broken shell of fire, animation {@code spin}).
 */
public class PyromancerFireballEntity extends ProjectileEntity implements GeoEntity {
	public static final RegistryKey<DamageType> DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_pyromancer_fireball"));
	public static final double SPEED = 0.6D;
	private static final double BLAST_RADIUS = 2.5D;
	private static final int FIRE_SECONDS = 3;
	private static final int MAX_AGE = 100;
	private static final String DAMAGE_NBT_KEY = "PyromancerFireballDamage";
	private static final String MANA_NBT_KEY = "PyromancerFireballManaShare";
	private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);

	private double fixedDamage = 1.0D;
	/** Mana share (0–1) of the shooter when it was fired; negative = read it from the owner (old saves). */
	private float manaShare = -1.0F;

	public PyromancerFireballEntity(EntityType<? extends PyromancerFireballEntity> type, World world) {
		super(type, world);
		setNoGravity(true);
	}

	public PyromancerFireballEntity(World world, LivingEntity owner, double fixedDamage) {
		this(ModMobs.PYROMANCER_FIREBALL, world);
		setOwner(owner);
		this.fixedDamage = fixedDamage;
		this.manaShare = ManaDamage.shareOf(owner);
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
				discard();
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
			world.addParticle(ParticleTypes.FLAME, getX(), getY() + 0.15D, getZ(), 0.0D, 0.0D, 0.0D);
			if (age % 3 == 0) {
				world.addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.15D, getZ(), 0.0D, 0.02D, 0.0D);
			}
		}
	}

	@Override
	protected boolean canHit(Entity entity) {
		return !(entity instanceof DungeonMobEntity) && super.canHit(entity);
	}

	@Override
	protected void onCollision(HitResult hitResult) {
		super.onCollision(hitResult);
		if (getWorld() instanceof ServerWorld server) {
			burst(server);
			discard();
		}
	}

	/** Damages and ignites every player in the blast (players only) and draws the burst of fire. */
	private void burst(ServerWorld world) {
		Entity owner = getOwner();
		DamageSource source = new DamageSource(
			world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DAMAGE_TYPE),
			this, owner == null ? this : owner);
		Box area = getBoundingBox().expand(BLAST_RADIUS);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			if (player.squaredDistanceTo(getX(), getY(), getZ()) <= BLAST_RADIUS * BLAST_RADIUS
					&& ManaDamage.damage(player, source, (float) fixedDamage, manaShare())) {
				player.setOnFireFor(FIRE_SECONDS);
			}
		}
		world.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY(), getZ(), 2, 0.4D, 0.4D, 0.4D, 0.0D);
		world.spawnParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 40, 0.6D, 0.6D, 0.6D, 0.12D);
		world.spawnParticles(ParticleTypes.LAVA, getX(), getY(), getZ(), 8, 0.5D, 0.3D, 0.5D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE,
			0.8F, 1.2F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.HOSTILE,
			1.0F, 0.8F);
	}

	@Override
	public boolean shouldRender(double distance) {
		return distance < 64.0D * 64.0D;
	}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putDouble(DAMAGE_NBT_KEY, fixedDamage);
		if (manaShare >= 0.0F) {
			nbt.putFloat(MANA_NBT_KEY, manaShare);
		}
	}

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		if (nbt.contains(DAMAGE_NBT_KEY)) {
			fixedDamage = nbt.getDouble(DAMAGE_NBT_KEY);
		}
		manaShare = nbt.contains(MANA_NBT_KEY) ? nbt.getFloat(MANA_NBT_KEY) : -1.0F;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(SPIN)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}

	/** Mana share of this projectile's hits ({@link ManaDamage}). */
	private float manaShare() {
		return manaShare >= 0.0F ? manaShare : ManaDamage.shareOf(getOwner());
	}
}
