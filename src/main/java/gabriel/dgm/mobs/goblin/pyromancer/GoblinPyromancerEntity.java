package gabriel.dgm.mobs.goblin.pyromancer;

import gabriel.dgm.mobs.ai.KiteGoal;
import gabriel.dgm.mobs.ai.StaffStriker;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.goblin.GoblinEntity;
import gabriel.dgm.mobs.goblin.shaman.ShamanCircleEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Goblin pyromancer (floor 2+): fire mage without a staff, it throws flames from its bare hands. It keeps its distance
 * like the shaman ({@link KiteGoal}, swatting a cornering target away with a burning hand) and casts
 * {@link GoblinPyromancerSpellGoal}: a slow {@link PyromancerFireballEntity}, a flame pool and a rare ember rain (both
 * marked on the ground by an orange {@link ShamanCircleEntity}).
 * <p>
 * Spell damage is {@code attack_damage} x the spell's factor, so the "Damage" stat of a spawn tunes it. Only players
 * are hurt, never the mod's own mobs.
 */
public class GoblinPyromancerEntity extends GoblinEntity implements StaffStriker {
	public static final float FIREBALL_DAMAGE_FACTOR = 1.0F;
	/** Damage of each second inside a burning flame pool. */
	public static final float POOL_DAMAGE_FACTOR = 0.4F;
	public static final float EMBER_DAMAGE_FACTOR = 0.8F;
	private static final float STRIKE_DAMAGE_FACTOR = 0.5F;
	private static final float STRIKE_KNOCKBACK = 0.8F;
	private static final int STRIKE_FIRE_SECONDS = 2;
	private static final float KEEP_DISTANCE = 12.0F;
	/** Height of the hands (where the fireball leaves from) above the feet. */
	private static final double HAND_HEIGHT = 0.55D;

	public static final int CAST_NONE = 0;
	public static final int CAST_FIREBALL = 1;
	public static final int CAST_POOL = 2;
	public static final int CAST_EMBERS = 3;
	private static final RawAnimation CAST_FIREBALL_ANIM = RawAnimation.begin().thenPlay("cast_fireball");
	private static final RawAnimation CAST_POOL_ANIM = RawAnimation.begin().thenPlay("cast_pool");
	private static final RawAnimation CAST_EMBERS_ANIM = RawAnimation.begin().thenPlay("cast_embers");
	private static final TrackedData<Integer> CASTING =
		DataTracker.registerData(GoblinPyromancerEntity.class, TrackedDataHandlerRegistry.INTEGER);

	public GoblinPyromancerEntity(EntityType<? extends GoblinPyromancerEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 10;
	}

	/**
	 * Base stats: a fragile caster that hits harder than the shaman (damage 4 against 3), vanilla-scale because
	 * Prominence multiplies mob damage by the player's level.
	 */
	public static DefaultAttributeContainer.Builder createGoblinPyromancerAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 260.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 2.0D);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(1, new GoblinPyromancerSpellGoal(this));
		goalSelector.add(2, new KiteGoal<>(this, 1.0D, KEEP_DISTANCE));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.8D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(CASTING, CAST_NONE);
	}

	public int getCasting() {
		return dataTracker.get(CASTING);
	}

	public void setCasting(int casting) {
		dataTracker.set(CASTING, casting);
	}

	/** Spell damage before Prominence/DAS scaling. */
	public float spellDamage(float factor) {
		return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * factor;
	}

	/** It is a fire mage: fire and lava do not hurt it (its own pools and embers never do anyway). */
	@Override
	public boolean isFireImmune() {
		return true;
	}

	@Override
	public void tick() {
		super.tick();
		if (getWorld().isClient && isAlive()) {
			spawnHandFlames();
		}
	}

	/** Client: embers and smoke rising from the flame in each hand. */
	private void spawnHandFlames() {
		if (age % 3 != 0) {
			return;
		}
		float yaw = bodyYaw * MathHelper.RADIANS_PER_DEGREE;
		double side = 0.32D;
		double forward = 0.12D;
		double cos = MathHelper.cos(yaw);
		double sin = MathHelper.sin(yaw);
		for (int hand = -1; hand <= 1; hand += 2) {
			double x = getX() + cos * side * hand - sin * forward;
			double z = getZ() + sin * side * hand + cos * forward;
			double y = getY() + HAND_HEIGHT + 0.15D;
			getWorld().addParticle(ParticleTypes.FLAME, x, y, z, 0.0D, 0.02D, 0.0D);
			if (random.nextInt(3) == 0) {
				getWorld().addParticle(ParticleTypes.SMALL_FLAME, x, y + 0.1D, z,
					(random.nextDouble() - 0.5D) * 0.03D, 0.05D, (random.nextDouble() - 0.5D) * 0.03D);
			}
			if (random.nextInt(5) == 0) {
				getWorld().addParticle(ParticleTypes.SMOKE, x, y + 0.2D, z, 0.0D, 0.02D, 0.0D);
			}
		}
	}

	/** Throws a slow fireball at {@code target} (aimed at its body when the cast ends). */
	public void throwFireball(LivingEntity target) {
		PyromancerFireballEntity fireball = new PyromancerFireballEntity(getWorld(), this,
			spellDamage(FIREBALL_DAMAGE_FACTOR));
		Vec3d from = new Vec3d(getX(), getY() + HAND_HEIGHT, getZ());
		Vec3d dir = new Vec3d(target.getX(), target.getBodyY(0.5D), target.getZ()).subtract(from).normalize();
		fireball.setPosition(from.add(dir.multiply(0.6D)));
		fireball.setVelocity(dir.multiply(PyromancerFireballEntity.SPEED));
		getWorld().spawnEntity(fireball);
		playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 1.0F, 0.9F + random.nextFloat() * 0.2F);
	}

	/**
	 * Swats a target that got too close with a burning hand: pushes it away and sets it on fire. Plays the "attack"
	 * animation through the hand swing.
	 */
	@Override
	public void staffStrike(LivingEntity target) {
		swingHand(Hand.MAIN_HAND);
		RegistryKey<DamageType> type = ShamanCircleEntity.FLAMES_DAMAGE_TYPE;
		DamageSource source = new DamageSource(
			getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(type), this);
		if (ManaDamage.damage(target, source, spellDamage(STRIKE_DAMAGE_FACTOR), getManaShare())) {
			target.takeKnockback(STRIKE_KNOCKBACK, getX() - target.getX(), getZ() - target.getZ());
			target.setOnFireFor(STRIKE_FIRE_SECONDS);
		}
		playSound(SoundEvents.ITEM_FIRECHARGE_USE, 0.8F, 1.3F);
	}

	/** Chant at the start of a cast. */
	public void playCastSound() {
		playSound(SoundEvents.ENTITY_BLAZE_AMBIENT, 1.0F, 1.4F);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		super.registerControllers(controllers);
		controllers.add(new AnimationController<>(this, "cast", 2, state -> {
			RawAnimation animation = switch (getCasting()) {
				case CAST_FIREBALL -> CAST_FIREBALL_ANIM;
				case CAST_POOL -> CAST_POOL_ANIM;
				case CAST_EMBERS -> CAST_EMBERS_ANIM;
				default -> null;
			};
			if (animation != null) {
				return state.setAndContinue(animation);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}
}
