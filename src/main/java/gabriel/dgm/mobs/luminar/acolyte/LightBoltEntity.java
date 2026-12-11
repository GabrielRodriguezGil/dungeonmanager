package gabriel.dgm.mobs.luminar.acolyte;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Light bolt of the Luminar acolyte ({@code dungeonmanager:light_bolt}). Flies straight without gravity, leaves a
 * trail of light and vanishes after {@link #MAX_AGE} ticks or on any hit. Like the goblin arrow it deals a fixed
 * damage through its own damage type and flies through every Dungeon Manager mob.
 */
public class LightBoltEntity extends ProjectileEntity implements GeoEntity {
	public static final RegistryKey<DamageType> DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "light_bolt"));
	private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");
	private static final String DAMAGE_NBT_KEY = "LightBoltDamage";
	private static final String MANA_NBT_KEY = "LightBoltManaShare";
	private static final int MAX_AGE = 60;

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	private double fixedDamage = 1.0D;
	/** Mana share (0–1) of the shooter when it was fired; negative = read it from the owner (old saves). */
	private float manaShare = -1.0F;

	public LightBoltEntity(EntityType<? extends LightBoltEntity> type, World world) {
		super(type, world);
		setNoGravity(true);
	}

	public LightBoltEntity(World world, LivingEntity owner, double fixedDamage) {
		this(ModMobs.LIGHT_BOLT, world);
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
			world.addParticle(ParticleTypes.END_ROD, getX(), getY() + 0.15D, getZ(), 0.0D, 0.0D, 0.0D);
		}
	}

	@Override
	protected boolean canHit(Entity entity) {
		return !(entity instanceof DungeonMobEntity) && super.canHit(entity);
	}

	@Override
	protected void onEntityHit(EntityHitResult entityHitResult) {
		Entity owner = getOwner();
		DamageSource source = new DamageSource(
			getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DAMAGE_TYPE),
			this, owner == null ? this : owner);
		ManaDamage.damage(entityHitResult.getEntity(), source, (float) fixedDamage, manaShare());
	}

	@Override
	protected void onBlockHit(BlockHitResult blockHitResult) {
		super.onBlockHit(blockHitResult);
	}

	@Override
	protected void onCollision(HitResult hitResult) {
		super.onCollision(hitResult);
		if (getWorld() instanceof ServerWorld server) {
			server.spawnParticles(ParticleTypes.END_ROD, getX(), getY() + 0.15D, getZ(), 8, 0.15D, 0.15D, 0.15D, 0.05D);
			playSound(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.0F, 1.6F);
			discard();
		}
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
