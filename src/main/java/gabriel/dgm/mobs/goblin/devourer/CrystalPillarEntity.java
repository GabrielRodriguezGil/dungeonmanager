package gabriel.dgm.mobs.goblin.devourer;

import java.util.UUID;

import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModMobs;
import org.joml.Vector3f;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.block.Blocks;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Crystal pillar of the {@link GoblinDevourerEntity}'s phase 2 (fase 30b). The boss raises 3 at a time; while any of
 * them stands it takes much less damage, and a cyan beam of particles links each pillar to it. Breaking the last one
 * stuns the boss.
 * <p>
 * It never moves, attacks or despawns, and only players can hurt it (the penalty of the tank set applies, as on the
 * mod's mobs). Its health is a share of the boss's max health, set when it is raised. Not summonable (so it cannot be
 * put in a spawn) and never saved: it vanishes with its boss, and a mutated boss raises a new set after a reload.
 * Animated with GeckoLib ({@code emerge}, then {@code idle}).
 */
public class CrystalPillarEntity extends MobEntity implements GeoEntity {
	private static final DustParticleEffect CYAN_DUST = new DustParticleEffect(new Vector3f(0.25F, 0.95F, 1.0F), 1.0F);
	private static final RawAnimation EMERGE_THEN_IDLE = RawAnimation.begin().thenPlay("emerge").thenLoop("idle");
	/** Ticks between two draws of the beam that links it to its boss. */
	private static final int LINK_INTERVAL = 4;

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	private UUID ownerUuid;
	private GoblinDevourerEntity owner;

	public CrystalPillarEntity(EntityType<? extends CrystalPillarEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 0;
		setAiDisabled(true);
		setPersistent();
	}

	/** Base attributes; the real health is set by {@link #raise}. */
	public static DefaultAttributeContainer.Builder createCrystalPillarAttributes() {
		return MobEntity.createMobAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 750.0D)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.0D);
	}

	/** Raises a pillar for {@code owner} at {@code pos} with {@code health} health. Server only. */
	public static CrystalPillarEntity raise(ServerWorld world, GoblinDevourerEntity owner, Vec3d pos, float health) {
		CrystalPillarEntity pillar = new CrystalPillarEntity(ModMobs.CRYSTAL_PILLAR, world);
		pillar.refreshPositionAndAngles(pos.x, pos.y, pos.z, world.random.nextFloat() * 360.0F, 0.0F);
		pillar.setBodyYaw(pillar.getYaw());
		pillar.setHeadYaw(pillar.getYaw());
		EntityAttributeInstance maxHealth = pillar.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
		if (maxHealth != null) {
			maxHealth.setBaseValue(Math.max(1.0F, health));
		}
		pillar.setHealth(pillar.getMaxHealth());
		pillar.owner = owner;
		pillar.ownerUuid = owner.getUuid();
		world.spawnEntity(pillar);
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK,
			world.getBlockState(pillar.getBlockPos().down()).isAir() ? Blocks.STONE.getDefaultState()
				: world.getBlockState(pillar.getBlockPos().down())),
			pos.x, pos.y + 0.2D, pos.z, 40, 0.6D, 0.1D, 0.6D, 0.25D);
		world.spawnParticles(CYAN_DUST, pos.x, pos.y + 1.4D, pos.z, 30, 0.5D, 1.0D, 0.5D, 0.0D);
		world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_PLACE, pillar.getSoundCategory(),
			2.0F, 0.6F);
		world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLOCK_POINTED_DRIPSTONE_LAND,
			pillar.getSoundCategory(), 1.5F, 0.6F);
		return pillar;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		GoblinDevourerEntity boss = getOwner(world);
		if (boss == null || !boss.isAlive() || !boss.isMutated()) {
			shatter(world);
			discard();
			return;
		}
		if (age % LINK_INTERVAL == 0) {
			drawLink(world, boss);
		}
	}

	/** Cyan beam of particles from the top of the pillar to the boss's chest. */
	private void drawLink(ServerWorld world, GoblinDevourerEntity boss) {
		Vec3d from = getPos().add(0.0D, getHeight() * 0.8D, 0.0D);
		Vec3d to = boss.getPos().add(0.0D, boss.getHeight() * 0.55D, 0.0D);
		Vec3d step = to.subtract(from);
		int points = Math.max(2, (int) (step.length() / 0.6D));
		for (int i = 0; i <= points; i++) {
			Vec3d at = from.add(step.multiply(i / (double) points));
			world.spawnParticles(CYAN_DUST, at.x, at.y, at.z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
		}
	}

	private GoblinDevourerEntity getOwner(ServerWorld world) {
		if ((owner == null || owner.isRemoved()) && ownerUuid != null
				&& world.getEntity(ownerUuid) instanceof GoblinDevourerEntity boss) {
			owner = boss;
		}
		return owner;
	}

	/** Only players (directly, or with arrows and spells) can break it; /kill and the void always can. */
	@Override
	public boolean damage(DamageSource source, float amount) {
		if (getWorld().isClient) {
			return false;
		}
		if (!source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			if (!(source.getAttacker() instanceof PlayerEntity)) {
				return false;
			}
			amount = DungeonMobEntity.applyDamagePenalty(source, amount);
		}
		boolean hurt = super.damage(source, amount);
		if (hurt && getWorld() instanceof ServerWorld world) {
			world.spawnParticles(CYAN_DUST, getX(), getBodyY(0.5D), getZ(), 8, 0.4D, 0.6D, 0.4D, 0.0D);
		}
		return hurt;
	}

	/** Shatters at once instead of falling over like a mob. */
	@Override
	protected void updatePostDeath() {
		if (getWorld() instanceof ServerWorld world && !isRemoved()) {
			shatter(world);
			remove(RemovalReason.KILLED);
		}
	}

	private void shatter(ServerWorld world) {
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.getDefaultState()),
			getX(), getBodyY(0.5D), getZ(), 60, 0.5D, 1.0D, 0.5D, 0.2D);
		world.spawnParticles(CYAN_DUST, getX(), getBodyY(0.5D), getZ(), 40, 0.5D, 1.0D, 0.5D, 0.0D);
		world.spawnParticles(ParticleTypes.END_ROD, getX(), getBodyY(0.5D), getZ(), 15, 0.4D, 0.8D, 0.4D, 0.08D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, getSoundCategory(), 2.0F,
			0.5F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_GLASS_BREAK, getSoundCategory(), 1.5F, 0.6F);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.BLOCK_AMETHYST_BLOCK_HIT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return null;
	}

	@Override
	public void takeKnockback(double strength, double x, double z) {
		// Rooted in the ground.
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void pushAway(Entity entity) {
		// Never pushes nor is pushed.
	}

	@Override
	public boolean canHaveStatusEffect(StatusEffectInstance effect) {
		return false;
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	@Override
	public boolean shouldSave() {
		return false;
	}

	@Override
	protected boolean shouldDropLoot() {
		return false;
	}

	@Override
	public boolean shouldDropXp() {
		return false;
	}

	@Override
	public boolean canBreatheInWater() {
		return true;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main", 0, state -> state.setAndContinue(EMERGE_THEN_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}
}
