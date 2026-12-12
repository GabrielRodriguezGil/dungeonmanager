package gabriel.dgm.mobs.chitine;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.DungeonMobEntity;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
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
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Bone dagger thrown by the {@link ChitineEntity} ({@code dungeonmanager:chitine_dagger}): straight, without gravity,
 * slower than a bolt. Like the goblin projectiles it ignores the vanilla arrow damage, flies through the mod's mobs,
 * cannot be picked up and vanishes on impact or after {@link #LIFETIME}. A raised shield blocks it.
 */
public class ChitineDaggerEntity extends PersistentProjectileEntity implements GeoEntity {
	public static final RegistryKey<DamageType> DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "chitine_dagger"));
	private static final int LIFETIME = 40;
	private static final String DAMAGE_NBT_KEY = "ChitineDaggerDamage";
	private static final String MANA_NBT_KEY = "ChitineDaggerManaShare";
	private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	/** Damage of the hit (before the target's defences and the difficulty scaling). */
	private float fixedDamage = 1.0F;
	private float manaShare;

	public ChitineDaggerEntity(EntityType<? extends ChitineDaggerEntity> type, World world) {
		super(type, world);
		setNoGravity(true);
	}

	public ChitineDaggerEntity(World world, ChitineEntity owner, float fixedDamage) {
		super(ModMobs.CHITINE_DAGGER, owner, world);
		this.fixedDamage = fixedDamage;
		this.manaShare = owner.getManaShare();
		this.pickupType = PickupPermission.DISALLOWED;
		setNoGravity(true);
	}

	@Override
	public void tick() {
		super.tick();
		if (!getWorld().isClient && age > LIFETIME) {
			discard();
		}
	}

	@Override
	protected boolean canHit(Entity entity) {
		return !(entity instanceof DungeonMobEntity) && super.canHit(entity);
	}

	@Override
	protected void onEntityHit(EntityHitResult entityHitResult) {
		if (getWorld().isClient) {
			return;
		}
		Entity owner = getOwner();
		DamageSource source = new DamageSource(getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE)
			.entryOf(DAMAGE_TYPE), this, owner == null ? this : owner);
		if (ManaDamage.damage(entityHitResult.getEntity(), source, fixedDamage, manaShare)) {
			playSound(SoundEvents.ITEM_TRIDENT_HIT, 0.8F, 1.6F);
		}
		discard();
	}

	@Override
	protected void onBlockHit(BlockHitResult blockHitResult) {
		if (!getWorld().isClient) {
			playSound(SoundEvents.ITEM_TRIDENT_HIT_GROUND, 0.6F, 1.7F);
			discard();
		}
	}

	/** Never picked up (see the constructor). */
	@Override
	protected ItemStack asItemStack() {
		return new ItemStack(Items.ARROW);
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putFloat(DAMAGE_NBT_KEY, fixedDamage);
		nbt.putFloat(MANA_NBT_KEY, manaShare);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		fixedDamage = nbt.getFloat(DAMAGE_NBT_KEY);
		manaShare = nbt.getFloat(MANA_NBT_KEY);
		pickupType = PickupPermission.DISALLOWED;
		setNoGravity(true);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(SPIN)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}
}
