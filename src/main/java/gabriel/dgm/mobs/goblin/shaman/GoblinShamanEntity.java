package gabriel.dgm.mobs.goblin.shaman;

import gabriel.dgm.mobs.ai.KiteGoal;
import gabriel.dgm.mobs.ai.StaffStriker;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.goblin.GoblinEntity;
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
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Earth mage goblin. It keeps its distance ({@link KiteGoal}) and casts spells marked by a magic circle
 * on the ground under its target ({@link GoblinShamanSpellGoal}, {@link ShamanCircleEntity}): players who step out
 * of the circle in time take nothing. Its spells are an earth eruption and roots that hold the player in place
 * ({@link ShamanRootEntity}).
 * <p>
 * Spell damage is {@code attack_damage} x the spell's factor, so the "Damage" stat of a spawn tunes it. Only players
 * are hurt, never the mod's own mobs.
 */
public class GoblinShamanEntity extends GoblinEntity implements StaffStriker {
	/** Eruption damage = attack_damage x this factor. */
	public static final float ERUPTION_DAMAGE_FACTOR = 1.0F;
	/** Roots damage = attack_damage x this factor (their real threat is holding the player for the eruption). */
	public static final float ROOTS_DAMAGE_FACTOR = 0.3F;
	/** Staff strike damage = attack_damage x this factor (it is only meant to push a cornering player away). */
	private static final float STRIKE_DAMAGE_FACTOR = 0.5F;
	private static final float STRIKE_KNOCKBACK = 0.8F;
	private static final float KEEP_DISTANCE = 12.0F;
	private static final RawAnimation CAST_CIRCLE = RawAnimation.begin().thenPlay("cast_circle");
	private static final RawAnimation CAST_ROOTS = RawAnimation.begin().thenPlay("cast_roots");
	/** What the shaman is casting right now (drives the "cast" animation controller). */
	private static final TrackedData<Integer> CASTING =
		DataTracker.registerData(GoblinShamanEntity.class, TrackedDataHandlerRegistry.INTEGER);
	public static final int CAST_NONE = 0;
	public static final int CAST_CIRCLE_ID = 1;
	public static final int CAST_ROOTS_ID = 2;

	public GoblinShamanEntity(EntityType<? extends GoblinShamanEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 10;
	}

	/**
	 * Base stats for level 50-65 players: a fragile caster that falls to 1-2 hits of ~170. Damage is vanilla-scale
	 * because Prominence multiplies mob damage by the player's level (an eruption is ~100 before armor at level 50
	 * on hard).
	 */
	public static DefaultAttributeContainer.Builder createGoblinShamanAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 220.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 2.0D);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(1, new GoblinShamanSpellGoal(this));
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

	/**
	 * Swats a target that got too close with the staff and pushes it away, back to casting distance. Plays the
	 * "attack" animation through the hand swing.
	 */
	@Override
	public void staffStrike(LivingEntity target) {
		swingHand(Hand.MAIN_HAND);
		if (ManaDamage.damage(target, getDamageSources().mobAttack(this), spellDamage(STRIKE_DAMAGE_FACTOR),
				getManaShare())) {
			target.takeKnockback(STRIKE_KNOCKBACK, getX() - target.getX(), getZ() - target.getZ());
			applyDamageEffects(this, target);
		}
		playSound(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.8F);
	}

	/** Chant at the start of a cast. */
	public void playCastSound() {
		playSound(SoundEvents.ENTITY_EVOKER_CAST_SPELL, 1.0F, 1.3F);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		super.registerControllers(controllers);
		controllers.add(new AnimationController<>(this, "cast", 2, state -> {
			int casting = getCasting();
			if (casting == CAST_CIRCLE_ID) {
				return state.setAndContinue(CAST_CIRCLE);
			}
			if (casting == CAST_ROOTS_ID) {
				return state.setAndContinue(CAST_ROOTS);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}
}
