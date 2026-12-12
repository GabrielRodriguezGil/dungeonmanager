package gabriel.dgm.mobs.goblin.shaman;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.effects.ModEffects;
import gabriel.dgm.mobs.goblin.devourer.GoblinDevourerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Roots that burst out of a goblin shaman's root circle ({@link ShamanCircleEntity}) and close around whoever is
 * still standing there: a bit of damage and {@link ModEffects#ROOTED} for {@link #ROOT_TICKS} ticks. After being
 * freed a player cannot be rooted again for {@link #IMMUNITY_TICKS} ticks, so several shamans cannot chain it.
 * <p>
 * Purely a visual + one hit: no collision, not summonable, never saved. Animated with GeckoLib ({@code emerge}).
 */
public class ShamanRootEntity extends Entity implements GeoEntity {
	public static final RegistryKey<DamageType> ROOTS_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_shaman_roots"));
	/** How long the roots hold a player (1.5 s). */
	public static final int ROOT_TICKS = 30;
	/** Ticks after being freed during which a player cannot be rooted again. */
	public static final int IMMUNITY_TICKS = 60;
	/** Tick (after appearing) at which the roots close; matches the "emerge" animation. */
	private static final int GRAB_TICK = 4;
	private static final int LIFETIME = 40;
	private static final double HEIGHT = 2.0D;
	private static final RawAnimation EMERGE = RawAnimation.begin().thenPlay("emerge");
	/** Player UUID -> world time until which it cannot be rooted. Server only, never saved. */
	private static final Map<UUID, Long> IMMUNE_UNTIL = new HashMap<>();

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	private LivingEntity owner;
	private float damage;
	private double radius = 1.2D;
	/** Damage type of the grab; null = {@link #ROOTS_DAMAGE_TYPE}. */
	private RegistryKey<DamageType> damageType;

	public ShamanRootEntity(EntityType<? extends ShamanRootEntity> type, World world) {
		super(type, world);
		this.noClip = true;
		setNoGravity(true);
	}

	/** Spawns the roots at the centre of {@code circle}. Server only. */
	public static void emerge(ServerWorld world, ShamanCircleEntity circle, LivingEntity owner, float damage,
			double radius) {
		emerge(world, circle, owner, damage, radius, null);
	}

	/** Same, with the damage type of the grab ({@code null} = the goblin shaman's roots). Server only. */
	public static void emerge(ServerWorld world, ShamanCircleEntity circle, LivingEntity owner, float damage,
			double radius, RegistryKey<DamageType> damageType) {
		ShamanRootEntity root = new ShamanRootEntity(ModMobs.SHAMAN_ROOT, world);
		root.refreshPositionAndAngles(circle.getX(), circle.getY(), circle.getZ(),
			world.random.nextFloat() * 360.0F, 0.0F);
		root.owner = owner;
		root.damage = damage;
		root.radius = radius;
		root.damageType = damageType;
		world.spawnEntity(root);
	}

	/** True if {@code target} can be rooted now (it is not still rooted or immune). Server only. */
	public static boolean canRoot(LivingEntity target) {
		if (target.hasStatusEffect(ModEffects.ROOTED)) {
			return false;
		}
		Long until = IMMUNE_UNTIL.get(target.getUuid());
		return until == null || target.getWorld().getTime() >= until;
	}

	/**
	 * Starts the immunity of a target held for {@code rootTicks}. Also used by the other mobs that root (the chitine's
	 * silk), so different mobs cannot chain it either. Server only.
	 */
	public static void markRooted(LivingEntity target, int rootTicks) {
		long now = target.getWorld().getTime();
		IMMUNE_UNTIL.values().removeIf(until -> until <= now);
		IMMUNE_UNTIL.put(target.getUuid(), now + rootTicks + IMMUNITY_TICKS);
	}

	@Override
	public void tick() {
		super.tick();
		if (getWorld().isClient) {
			return;
		}
		if (age == GRAB_TICK) {
			grab((ServerWorld) getWorld());
		} else if (age >= LIFETIME) {
			discard();
		}
	}

	private void grab(ServerWorld world) {
		Entity attacker = owner != null ? owner : this;
		DamageSource source = new DamageSource(
			world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(
				damageType != null ? damageType : ROOTS_DAMAGE_TYPE), this, attacker);
		Box area = new Box(getX() - radius, getY() - 0.5D, getZ() - radius,
			getX() + radius, getY() + HEIGHT, getZ() + radius);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			if (dx * dx + dz * dz > radius * radius) {
				continue;
			}
			if (canRoot(player)) {
				player.addStatusEffect(new StatusEffectInstance(ModEffects.ROOTED, ROOT_TICKS, 0, false, false, true),
					attacker);
				markRooted(player, ROOT_TICKS);
			}
			// The brambles of the Goblin Devourer are a row of roots 1.5 blocks apart: a player standing between two
			// of them would be hit twice by one attack (and wear the armor twice). One hit per player and row.
			if (owner instanceof GoblinDevourerEntity devourer && !devourer.claimBrambleHit(player)) {
				continue;
			}
			ManaDamage.damage(player, source, damage, ManaDamage.shareOf(owner));
		}
	}

	@Override
	protected void initDataTracker() {
	}

	@Override
	public boolean shouldSave() {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {
		// Never saved (see shouldSave).
	}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {
		// Never saved (see shouldSave).
	}

	@Override
	public Packet<ClientPlayPacketListener> createSpawnPacket() {
		return new EntitySpawnS2CPacket(this);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "emerge", 0, state -> state.setAndContinue(EMERGE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}
}
