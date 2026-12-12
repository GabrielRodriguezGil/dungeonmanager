package gabriel.dgm.mobs.livestock;

import gabriel.dgm.items.farm.FarmItems;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.recipe.Ingredient;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;

/**
 * Mana peafowl (fase 40): fat turkey-like farm bird with a bronze plumage, blue head, red snood and a fan tail with
 * glowing mana "eyes". Lays a peafowl egg every 5–10 minutes, like a chicken (the egg is only for cooking). Bred with
 * pale grain.
 */
public class ManaPeafowlEntity extends LivestockEntity {
	private static final String EGG_TIME_NBT = "EggLayTime";
	private int eggLayTime;

	public ManaPeafowlEntity(EntityType<? extends ManaPeafowlEntity> type, World world) {
		super(type, world);
		this.eggLayTime = nextEggTime();
	}

	public static DefaultAttributeContainer.Builder createManaPeafowlAttributes() {
		return MobEntity.createMobAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 8.0)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25);
	}

	private int nextEggTime() {
		return 6000 + this.random.nextInt(6000);
	}

	@Override
	protected Ingredient breedingFood() {
		return Ingredient.ofItems(FarmItems.PALE_GRAIN);
	}

	@Override
	public void tickMovement() {
		super.tickMovement();
		if (!getWorld().isClient && isAlive() && !isBaby() && --this.eggLayTime <= 0) {
			playSound(SoundEvents.ENTITY_CHICKEN_EGG, 1.0F, (this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F);
			dropItem(FarmItems.PEAFOWL_EGG);
			emitGameEvent(GameEvent.ENTITY_PLACE);
			this.eggLayTime = nextEggTime();
		}
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putInt(EGG_TIME_NBT, this.eggLayTime);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		if (nbt.contains(EGG_TIME_NBT)) {
			this.eggLayTime = nbt.getInt(EGG_TIME_NBT);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_CHICKEN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_CHICKEN_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_CHICKEN_DEATH;
	}

	@Override
	public float getSoundPitch() {
		return super.getSoundPitch() * 0.75F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_CHICKEN_STEP, 0.15F, 0.8F);
	}
}
