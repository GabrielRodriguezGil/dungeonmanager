package gabriel.dgm.mobs.goblin.archer;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;

/**
 * Arrow of the goblin archer ({@code dungeonmanager:goblin_arrow}). Its own entity type and damage type, on purpose:
 * <ul>
 *   <li>Large modpacks rescale vanilla mob arrows (Prominence II: <i>Projectile Damage</i>, Zenith, Spell Engine...).
 *       This arrow ignores the vanilla damage value entirely: {@link #onEntityHit} deals {@link #fixedDamage} itself
 *       through the {@code dungeonmanager:goblin_arrow} damage type and never runs the vanilla hit logic.</li>
 *   <li>It flies through every Dungeon Manager mob, so archers never hurt the goblins around them.</li>
 *   <li>It cannot be picked up and disappears on hit.</li>
 * </ul>
 */
public class GoblinArrowEntity extends PersistentProjectileEntity {
	public static final RegistryKey<DamageType> DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_arrow"));
	private static final String DAMAGE_NBT_KEY = "GoblinArrowDamage";
	private static final String MANA_NBT_KEY = "GoblinArrowManaShare";

	/** Damage dealt on impact (before the target's armor and the difficulty scaling). */
	private double fixedDamage = 1.0D;
	/** Mana share (0–1) of the shooter when it was fired; negative = read it from the owner (old saves). */
	private float manaShare = -1.0F;

	public GoblinArrowEntity(EntityType<? extends GoblinArrowEntity> type, World world) {
		super(type, world);
	}

	public GoblinArrowEntity(World world, LivingEntity owner, double fixedDamage) {
		super(ModMobs.GOBLIN_ARROW, owner, world);
		this.fixedDamage = fixedDamage;
		this.manaShare = ManaDamage.shareOf(owner);
		this.pickupType = PickupPermission.DISALLOWED;
	}

	@Override
	protected boolean canHit(Entity entity) {
		return !(entity instanceof DungeonMobEntity) && super.canHit(entity);
	}

	@Override
	protected void onEntityHit(EntityHitResult entityHitResult) {
		Entity target = entityHitResult.getEntity();
		Entity owner = getOwner();
		DamageSource source = new DamageSource(
			getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DAMAGE_TYPE),
			this, owner == null ? this : owner);
		if (ManaDamage.damage(target, source, (float) fixedDamage, manaShare())) {
			if (target instanceof LivingEntity living) {
				living.setStuckArrowCount(living.getStuckArrowCount() + 1);
			}
			playSound(SoundEvents.ENTITY_ARROW_HIT, 1.0F, 1.2F / (random.nextFloat() * 0.2F + 0.9F));
		}
		discard();
	}

	@Override
	protected ItemStack asItemStack() {
		return new ItemStack(Items.ARROW);
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putDouble(DAMAGE_NBT_KEY, fixedDamage);
		if (manaShare >= 0.0F) {
			nbt.putFloat(MANA_NBT_KEY, manaShare);
		}
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		if (nbt.contains(DAMAGE_NBT_KEY)) {
			fixedDamage = nbt.getDouble(DAMAGE_NBT_KEY);
		}
		manaShare = nbt.contains(MANA_NBT_KEY) ? nbt.getFloat(MANA_NBT_KEY) : -1.0F;
		pickupType = PickupPermission.DISALLOWED;
	}

	/** Mana share of this projectile's hits ({@link ManaDamage}). */
	private float manaShare() {
		return manaShare >= 0.0F ? manaShare : ManaDamage.shareOf(getOwner());
	}
}
