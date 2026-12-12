package gabriel.dgm.mobs.livestock;

import gabriel.dgm.items.farm.FarmItems;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.recipe.Ingredient;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Mossmaw (fase 40): stone hippo with a mossy back where small fangcaps grow. Slow and hardy; the animal that gives
 * the most meat. Bred with fangcaps.
 */
public class MossmawEntity extends LivestockEntity {
	public MossmawEntity(EntityType<? extends MossmawEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createMossmawAttributes() {
		return MobEntity.createMobAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.18)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.4);
	}

	@Override
	protected Ingredient breedingFood() {
		return Ingredient.ofItems(FarmItems.FANGCAP);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_SNIFFER_IDLE;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_SNIFFER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_SNIFFER_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.ENTITY_SNIFFER_STEP, 0.15F, 1.0F);
	}
}
