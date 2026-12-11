package gabriel.dgm.mobs.goblin.archer;

import gabriel.dgm.mobs.goblin.GoblinEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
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
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundEvents;
import net.minecraft.world.World;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Ranged goblin: keeps its distance, strafes like a skeleton and backs off when the target gets close.
 * <p>
 * It holds no item: the bow is part of the GeckoLib model and the AI is our own {@link GoblinRangedAttackGoal}, so
 * mods that rescale bow shots by mobs do not apply. The {@code attack_damage} attribute is the damage of each
 * {@link GoblinArrowEntity}, so the "Damage" stat of a spawn tunes it.
 */
public class GoblinArcherEntity extends GoblinEntity {
	private static final float ARROW_SPEED = 1.6F;
	/** Ticks between shots, after the 1 s it takes to draw the bow. */
	private static final int SHOT_COOLDOWN = 20;
	private static final float ATTACK_RANGE = 15.0F;
	/** Plays while the bow is drawn and holds its last frame. */
	private static final RawAnimation DRAW = RawAnimation.begin().thenPlayAndHold("attack");
	private static final TrackedData<Boolean> DRAWING =
		DataTracker.registerData(GoblinArcherEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

	public GoblinArcherEntity(EntityType<? extends GoblinArcherEntity> type, World world) {
		super(type, world);
	}

	/**
	 * Base stats for level 50-65 players. Damage is vanilla-scale (like a skeleton) because Prominence already
	 * multiplies mob damage by the player's level (x8 at level 50); health is raised because that scaling does not
	 * apply to the damage players deal.
	 */
	public static DefaultAttributeContainer.Builder createGoblinArcherAttributes() {
		return HostileEntity.createHostileAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 250.0D)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 2.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0D)
			.add(EntityAttributes.GENERIC_ARMOR, 2.0D);
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(DRAWING, false);
	}

	public boolean isDrawing() {
		return dataTracker.get(DRAWING);
	}

	public void setDrawing(boolean drawing) {
		dataTracker.set(DRAWING, drawing);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(2, new GoblinRangedAttackGoal(this, 1.0D, SHOT_COOLDOWN, ATTACK_RANGE));
		goalSelector.add(5, new WanderAroundFarGoal(this, 0.8D));
		goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
		goalSelector.add(7, new LookAroundGoal(this));
		targetSelector.add(1, new RevengeGoal(this));
		targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	/** Shoots one arrow at the target. Each hit deals exactly attack_damage (see GoblinArrowEntity). */
	public void shootAt(LivingEntity target) {
		double damage = getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
		GoblinArrowEntity arrow = new GoblinArrowEntity(getWorld(), this, damage);
		double dx = target.getX() - getX();
		double dy = target.getBodyY(1.0D / 3.0D) - arrow.getY();
		double dz = target.getZ() - getZ();
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		arrow.setVelocity(dx, dy + horizontal * 0.2D, dz, ARROW_SPEED, 14 - getWorld().getDifficulty().getId() * 4);
		playSound(SoundEvents.ENTITY_SKELETON_SHOOT, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));
		getWorld().spawnEntity(arrow);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		// Archers spawned by an older version held an invisible vanilla bow: take it out of the hand (never dropped).
		equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 4, state ->
			state.setAndContinue(state.isMoving() ? WALK : IDLE)));
		controllers.add(new AnimationController<>(this, "attack", 2, state -> {
			if (isDrawing()) {
				return state.setAndContinue(DRAW);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}
}
