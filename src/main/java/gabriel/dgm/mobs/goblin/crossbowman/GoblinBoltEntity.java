package gabriel.dgm.mobs.goblin.crossbowman;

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
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;

/**
 * Bolt of the goblin crossbowman ({@code dungeonmanager:goblin_bolt}): fast and straight (no gravity). Like
 * {@link gabriel.dgm.mobs.goblin.archer.GoblinArrowEntity} it ignores the vanilla arrow damage and flies through every Dungeon Manager mob. Each hit
 * is one {@code dungeonmanager:goblin_crossbow_bolt} hit plus the crossbowman's mana damage ({@link ManaDamage}, 40 %
 * by default; until phase 24b it was a separate part that also ignored armour). A raised shield blocks the whole bolt.
 * It does not stick: it breaks on blocks and vanishes after {@link #LIFETIME}.
 */
public class GoblinBoltEntity extends PersistentProjectileEntity {
	public static final RegistryKey<DamageType> DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_crossbow_bolt"));
	/** Ticks before a bolt that hit nothing disappears (~3 s, far beyond the crossbowman's range). */
	private static final int LIFETIME = 60;
	private static final String DAMAGE_NBT_KEY = "GoblinBoltDamage";
	private static final String MANA_NBT_KEY = "GoblinBoltManaShare";

	/** Total damage of a hit (before the target's defences and the difficulty scaling). */
	private double fixedDamage = 1.0D;
	/** Mana share (0–1) of the shooter when it was fired; negative = read it from the owner (old saves). */
	private float manaShare = -1.0F;

	public GoblinBoltEntity(EntityType<? extends GoblinBoltEntity> type, World world) {
		super(type, world);
		setNoGravity(true);
	}

	public GoblinBoltEntity(World world, LivingEntity owner, double fixedDamage) {
		super(ModMobs.GOBLIN_BOLT, owner, world);
		this.fixedDamage = fixedDamage;
		this.manaShare = ManaDamage.shareOf(owner);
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
		Entity target = entityHitResult.getEntity();
		if (ManaDamage.damage(target, source(DAMAGE_TYPE), (float) fixedDamage, manaShare())) {
			playSound(SoundEvents.ENTITY_ARROW_HIT, 1.0F, 0.9F / (random.nextFloat() * 0.2F + 0.9F));
		}
		discard();
	}

	@Override
	protected void onBlockHit(BlockHitResult blockHitResult) {
		if (!getWorld().isClient) {
			playSound(SoundEvents.ENTITY_ARROW_HIT, 1.0F, 1.4F / (random.nextFloat() * 0.2F + 0.9F));
			discard();
		}
	}

	private DamageSource source(RegistryKey<DamageType> type) {
		Entity owner = getOwner();
		return new DamageSource(getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(type),
			this, owner == null ? this : owner);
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
		setNoGravity(true);
	}

	/** Mana share of this projectile's hits ({@link ManaDamage}). */
	private float manaShare() {
		return manaShare >= 0.0F ? manaShare : ManaDamage.shareOf(getOwner());
	}
}
