package gabriel.dgm.village.npc;

import gabriel.dgm.village.VillageManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.pathing.EntityNavigation;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * NPC of a village (phase 34). It belongs to a resident of a village ({@code VillageName} + {@code ResidentId} in the
 * NBT); the village recreates it when it disappears and removes copies that no longer match the resident.
 * <ul>
 *   <li>Always invulnerable, except to the void and /kill (then the village brings it back).</li>
 *   <li>Peaceful ({@link PathAwareEntity}, not hostile nor a merchant): no peaceful despawn, zombies ignore it.</li>
 *   <li>The design (texture, base model and accessories) is synced to the client.</li>
 *   <li>Its day is driven by tasks ({@link NpcTask}) that the village routine hands out ({@link VillagerTaskGoal}).</li>
 *   <li>Without a player near its village the village turns its AI off (it stands still, costs nothing).</li>
 * </ul>
 */
public class VillagerNpcEntity extends PathAwareEntity implements GeoEntity {
	public static final int ANIM_NONE = 0;
	public static final int ANIM_WAVE = 1;
	public static final int ANIM_SLEEP = 2;
	public static final int ANIM_SIT = 3;
	public static final int ANIM_PRAY = 4;
	public static final int ANIM_DRINK = 5;
	public static final int ANIM_TALK = 6;
	public static final int ANIM_CARRY = 7;
	public static final int ANIM_COOK = 8;
	public static final int ANIM_WORK = 9;
	private static final String[] ANIM_NAMES = {"idle", "wave", "sleep", "sit", "pray", "drink", "talk", "carry", "cook", "work"};

	private static final TrackedData<String> DESIGN = DataTracker.registerData(VillagerNpcEntity.class, TrackedDataHandlerRegistry.STRING);
	private static final TrackedData<Integer> ANIM = DataTracker.registerData(VillagerNpcEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final TrackedData<ItemStack> BUBBLE = DataTracker.registerData(VillagerNpcEntity.class, TrackedDataHandlerRegistry.ITEM_STACK);
	private static final TrackedData<ItemStack> HELD = DataTracker.registerData(VillagerNpcEntity.class, TrackedDataHandlerRegistry.ITEM_STACK);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private String villageName = "";
	private String residentId = "";
	/** Ticks left of a temporary animation (wave, drink…); 0 = the task decides. */
	private int animTicks;
	private final NpcDoors doors = new NpcDoors(this);
	private NpcTask task;
	/** Set while it is an adventurer arriving or leaving: it may walk outside the village box. */
	private boolean allowedOutside;
	private int greetCooldown;

	public VillagerNpcEntity(EntityType<? extends PathAwareEntity> type, World world) {
		super(type, world);
		setPersistent();
		setCanPickUpLoot(false);
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return MobEntity.createMobAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0D)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.5D)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48.0D);
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(DESIGN, "");
		dataTracker.startTracking(ANIM, ANIM_NONE);
		dataTracker.startTracking(BUBBLE, ItemStack.EMPTY);
		dataTracker.startTracking(HELD, ItemStack.EMPTY);
	}

	@Override
	protected void initGoals() {
		goalSelector.add(0, new SwimGoal(this));
		goalSelector.add(2, new VillagerTaskGoal(this));
		goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
	}

	@Override
	protected EntityNavigation createNavigation(World world) {
		return new VillageAreaNavigation(this, world);
	}

	// ------------------------------------------------------------------ identity

	public void setResident(String village, String resident, String design) {
		this.villageName = village;
		this.residentId = resident;
		dataTracker.set(DESIGN, design);
	}

	public String getVillageName() {
		return villageName;
	}

	public String getResidentId() {
		return residentId;
	}

	public String getDesign() {
		return dataTracker.get(DESIGN);
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putString("VillageName", villageName);
		nbt.putString("ResidentId", residentId);
		nbt.putString("Design", getDesign());
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		villageName = nbt.getString("VillageName");
		residentId = nbt.getString("ResidentId");
		dataTracker.set(DESIGN, nbt.getString("Design"));
	}

	// ------------------------------------------------------------------ tasks and animation state

	public NpcTask getTask() {
		return task;
	}

	/** Replaces the current task (the old one is told it was cancelled). */
	public void setTask(NpcTask newTask) {
		if (task != null && task != newTask) {
			task.cancel(this);
		}
		task = newTask;
		setHeld(ItemStack.EMPTY);
		if (newTask == null) {
			setAnim(ANIM_NONE);
		}
	}

	/** Drops the current task so the routine hands out a new one on the next tick (mass, rain, a priest's call). */
	public void interrupt() {
		setTask(null);
		getNavigation().stop();
	}

	/** Called by the goal when a task ends on its own. */
	void finishTask() {
		task = null;
		setHeld(ItemStack.EMPTY);
		setAnim(ANIM_NONE);
	}

	public void setAnim(int anim) {
		if (anim != ANIM_SLEEP && isSleeping()) {
			wakeUp();
		}
		dataTracker.set(ANIM, anim);
	}

	public int getAnim() {
		return dataTracker.get(ANIM);
	}

	/** Plays a short animation (wave, drink) for a few ticks, then the task's animation comes back. */
	public void playTemporary(int anim, int ticks) {
		if (task != null && task.anim() == ANIM_SLEEP) {
			return;
		}
		animTicks = ticks;
		dataTracker.set(ANIM, anim);
	}

	public ItemStack getBubble() {
		return dataTracker.get(BUBBLE);
	}

	public void setBubble(ItemStack stack) {
		dataTracker.set(BUBBLE, stack.copy());
	}

	public ItemStack getHeld() {
		return dataTracker.get(HELD);
	}

	public void setHeld(ItemStack stack) {
		dataTracker.set(HELD, stack.copy());
	}

	public boolean isAllowedOutside() {
		return allowedOutside;
	}

	public void setAllowedOutside(boolean allowedOutside) {
		this.allowedOutside = allowedOutside;
	}

	@Override
	public void tick() {
		super.tick();
		if (getWorld().isClient) {
			return;
		}
		if (animTicks > 0 && --animTicks == 0) {
			dataTracker.set(ANIM, task != null && task.isActing() ? task.anim() : ANIM_NONE);
		}
		if (greetCooldown > 0) {
			greetCooldown--;
		}
	}

	@Override
	protected void mobTick() {
		super.mobTick();
		if (getWorld() instanceof net.minecraft.server.world.ServerWorld world) {
			doors.tick(world);
		}
	}

	public NpcDoors doors() {
		return doors;
	}

	/** NPCs do not push each other in a doorway, so the one that waits never blocks the one that crosses. */
	@Override
	public void pushAwayFrom(Entity entity) {
		if (entity instanceof VillagerNpcEntity other && (doors.isCrossing() || other.doors.isCrossing())) {
			return;
		}
		super.pushAwayFrom(entity);
	}

	// ------------------------------------------------------------------ interaction

	@Override
	protected ActionResult interactMob(PlayerEntity player, Hand hand) {
		if (hand != Hand.MAIN_HAND) {
			return ActionResult.PASS;
		}
		if (!getWorld().isClient && player instanceof ServerPlayerEntity serverPlayer) {
			getLookControl().lookAt(player, 30.0F, 30.0F);
			if (greetCooldown == 0) {
				greetCooldown = 40;
				VillageManager.get().onNpcClicked(this, serverPlayer);
			}
		}
		// Always consumed: name tags, leads and other items never act on the NPC.
		return ActionResult.success(getWorld().isClient);
	}

	// ------------------------------------------------------------------ invulnerability

	private static boolean isUnstoppable(DamageSource source) {
		return source.isOf(DamageTypes.OUT_OF_WORLD) || source.isOf(DamageTypes.GENERIC_KILL);
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		return !isUnstoppable(source);
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		return isUnstoppable(source) && super.damage(source, amount);
	}

	@Override
	public boolean canHaveStatusEffect(StatusEffectInstance effect) {
		return false;
	}

	@Override
	public boolean canBeLeashedBy(PlayerEntity player) {
		return false;
	}

	@Override
	protected boolean canStartRiding(Entity entity) {
		return false;
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	@Override
	public boolean isPushedByFluids() {
		return false;
	}

	@Override
	public boolean canTarget(net.minecraft.entity.LivingEntity target) {
		return false;
	}

	@Override
	public int getXpToDrop() {
		return 0;
	}

	@Override
	protected void dropLoot(DamageSource source, boolean causedByPlayer) {
	}

	// ------------------------------------------------------------------ GeckoLib

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main", 4, state -> {
			int anim = getAnim();
			if (anim > ANIM_NONE && anim < ANIM_NAMES.length && !(state.isMoving() && anim != ANIM_CARRY)) {
				return state.setAndContinue(RawAnimation.begin().thenLoop(ANIM_NAMES[anim]));
			}
			if (state.isMoving()) {
				return state.setAndContinue(anim == ANIM_CARRY ? CARRY_WALK : WALK);
			}
			return state.setAndContinue(IDLE);
		}));
	}

	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
	private static final RawAnimation CARRY_WALK = RawAnimation.begin().thenLoop("carry_walk");

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	static PlayState unused() {
		return PlayState.CONTINUE;
	}
}
