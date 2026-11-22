package gabriel.dgm.mobs;

import gabriel.dgm.DungeonManager;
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
 * Bolt of the goblin crossbowman ({@code dungeonmanager:goblin_bolt}): fast, straight (no gravity) and armour
 * piercing. Like {@link GoblinArrowEntity} it ignores the vanilla arrow damage and flies through every Dungeon Manager
 * mob. Each hit is split in two (no mixins, only vanilla damage type tags):
 * <ul>
 *   <li>{@value #NORMAL_SHARE} of the damage as {@code dungeonmanager:goblin_crossbow_bolt}: a regular projectile
 *       hit (armour, Protection, Resistance and knockback apply).</li>
 *   <li>The rest as {@code dungeonmanager:goblin_crossbow_pierce}, tagged {@code bypasses_armor},
 *       {@code bypasses_effects} (skips Resistance and Protection), {@code bypasses_enchantments},
 *       {@code bypasses_cooldown} (not lost to the 10 invulnerability ticks of the first hit) and
 *       {@code no_knockback}.</li>
 * </ul>
 * A raised shield blocks the whole bolt. It does not stick: it breaks on blocks and vanishes after {@link #LIFETIME}.
 */
public class GoblinBoltEntity extends PersistentProjectileEntity {
	public static final RegistryKey<DamageType> DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_crossbow_bolt"));
	public static final RegistryKey<DamageType> PIERCE_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_crossbow_pierce"));
	/** Share of the damage dealt as a normal hit; the rest ignores armour, Protection and Resistance. */
	public static final float NORMAL_SHARE = 0.6F;
	/** Ticks before a bolt that hit nothing disappears (~3 s, far beyond the crossbowman's range). */
	private static final int LIFETIME = 60;
	private static final String DAMAGE_NBT_KEY = "GoblinBoltDamage";

	/** Total damage of a hit (before the target's defences and the difficulty scaling). */
	private double fixedDamage = 1.0D;

	public GoblinBoltEntity(EntityType<? extends GoblinBoltEntity> type, World world) {
		super(type, world);
		setNoGravity(true);
	}

	public GoblinBoltEntity(World world, LivingEntity owner, double fixedDamage) {
		super(ModMobs.GOBLIN_BOLT, owner, world);
		this.fixedDamage = fixedDamage;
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
		DamageSource normal = source(DAMAGE_TYPE);
		boolean shielded = target instanceof LivingEntity living && living.blockedByShield(normal);
		boolean hit = target.damage(normal, (float) fixedDamage * NORMAL_SHARE);
		if (!shielded) {
			hit |= target.damage(source(PIERCE_DAMAGE_TYPE), (float) fixedDamage * (1.0F - NORMAL_SHARE));
		}
		if (hit) {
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
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		if (nbt.contains(DAMAGE_NBT_KEY)) {
			fixedDamage = nbt.getDouble(DAMAGE_NBT_KEY);
		}
		pickupType = PickupPermission.DISALLOWED;
		setNoGravity(true);
	}
}
