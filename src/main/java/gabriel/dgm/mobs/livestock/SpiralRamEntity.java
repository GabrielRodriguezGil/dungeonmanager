package gabriel.dgm.mobs.livestock;

import gabriel.dgm.items.farm.FarmItems;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.Shearable;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.recipe.Ingredient;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;

/**
 * Spiral ram (fase 40): sheep-goat with thick cream wool, a black face, amber eyes and bone horns curled in a spiral
 * (the Spiral that goes down). Sheared with shears (or a dispenser) for 1–3 spiral wool; the wool grows back in
 * 5–10 minutes (there is no grass to graze in the cave). Bred with pale wheat.
 */
public class SpiralRamEntity extends LivestockEntity implements Shearable {
	private static final TrackedData<Boolean> SHEARED = DataTracker.registerData(SpiralRamEntity.class,
		TrackedDataHandlerRegistry.BOOLEAN);
	private static final String SHEARED_NBT = "Sheared";
	private static final String REGROW_NBT = "WoolRegrowTime";
	private int woolRegrowTime;

	public SpiralRamEntity(EntityType<? extends SpiralRamEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createSpiralRamAttributes() {
		return MobEntity.createMobAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 10.0)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.23);
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		this.dataTracker.startTracking(SHEARED, false);
	}

	public boolean isSheared() {
		return this.dataTracker.get(SHEARED);
	}

	private void setSheared(boolean sheared) {
		this.dataTracker.set(SHEARED, sheared);
	}

	@Override
	protected Ingredient breedingFood() {
		return Ingredient.ofItems(FarmItems.PALE_WHEAT);
	}

	@Override
	public ActionResult interactMob(PlayerEntity player, Hand hand) {
		ItemStack stack = player.getStackInHand(hand);
		if (stack.isOf(Items.SHEARS)) {
			if (!getWorld().isClient && isShearable()) {
				sheared(SoundCategory.PLAYERS);
				emitGameEvent(GameEvent.SHEAR, player);
				stack.damage(1, player, p -> p.sendToolBreakStatus(hand));
				return ActionResult.SUCCESS;
			}
			return ActionResult.CONSUME;
		}
		return super.interactMob(player, hand);
	}

	@Override
	public void sheared(SoundCategory shearedSoundCategory) {
		getWorld().playSoundFromEntity(null, this, SoundEvents.ENTITY_SHEEP_SHEAR, shearedSoundCategory, 1.0F, 1.0F);
		setSheared(true);
		this.woolRegrowTime = 6000 + this.random.nextInt(6000);
		int count = 1 + this.random.nextInt(3);
		for (int i = 0; i < count; i++) {
			ItemEntity item = dropItem(FarmItems.SPIRAL_WOOL, 1);
			if (item != null) {
				item.setVelocity(item.getVelocity().add(
					(this.random.nextFloat() - this.random.nextFloat()) * 0.1F,
					this.random.nextFloat() * 0.05F,
					(this.random.nextFloat() - this.random.nextFloat()) * 0.1F));
			}
		}
	}

	@Override
	public boolean isShearable() {
		return isAlive() && !isSheared() && !isBaby();
	}

	@Override
	public void tickMovement() {
		super.tickMovement();
		if (!getWorld().isClient && isSheared() && --this.woolRegrowTime <= 0) {
			setSheared(false);
		}
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean(SHEARED_NBT, isSheared());
		nbt.putInt(REGROW_NBT, this.woolRegrowTime);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		setSheared(nbt.getBoolean(SHEARED_NBT));
		this.woolRegrowTime = nbt.getInt(REGROW_NBT);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_GOAT_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_GOAT_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_GOAT_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_SHEEP_STEP, 0.15F, 1.0F);
	}
}
