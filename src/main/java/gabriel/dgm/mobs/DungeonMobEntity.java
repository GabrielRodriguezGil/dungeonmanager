package gabriel.dgm.mobs;

import gabriel.dgm.model.SpawnStats;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Base class for every mob added by Dungeon Manager.
 * <ul>
 *   <li>Never despawns: dungeon mobs only disappear when they die (spawn tracking frees the spawn then).</li>
 *   <li>Never spawns naturally: no biome spawns are registered, they only come from dungeon spawns or spawn eggs.</li>
 *   <li>Animated with GeckoLib. Subclasses provide animations named {@code idle}, {@code walk} and {@code attack}
 *       in {@code assets/dungeonmanager/animations/entity/<name>.animation.json}.</li>
 *   <li>Accepts per-spawn stat overrides ({@link #applySpawnStats}), including a regeneration rate that is
 *       not a vanilla attribute and is stored in the entity NBT.</li>
 * </ul>
 */
public abstract class DungeonMobEntity extends HostileEntity implements GeoEntity {
	protected static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	protected static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
	protected static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("attack");
	private static final String REGEN_NBT_KEY = "DungeonRegen";

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
	/** Health regained per second (0 = none). */
	private float regenPerSecond;

	protected DungeonMobEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
		setPersistent();
	}

	/** Vanilla attribute behind a stat, or {@code null} for stats that are not attributes (regeneration). */
	public static EntityAttribute attributeFor(SpawnStats.Stat stat) {
		return switch (stat) {
			case MAX_HEALTH -> EntityAttributes.GENERIC_MAX_HEALTH;
			case ATTACK_DAMAGE -> EntityAttributes.GENERIC_ATTACK_DAMAGE;
			case MOVEMENT_SPEED -> EntityAttributes.GENERIC_MOVEMENT_SPEED;
			case FOLLOW_RANGE -> EntityAttributes.GENERIC_FOLLOW_RANGE;
			case ARMOR -> EntityAttributes.GENERIC_ARMOR;
			case ARMOR_TOUGHNESS -> EntityAttributes.GENERIC_ARMOR_TOUGHNESS;
			case KNOCKBACK_RESISTANCE -> EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE;
			case REGENERATION -> null;
		};
	}

	/**
	 * Applies a spawn's overrides on top of the base stats. Called once, before the mob is added to the world;
	 * attribute base values and the custom name are then persisted by vanilla NBT, regeneration by ours.
	 */
	public void applySpawnStats(SpawnStats stats) {
		if (stats == null) {
			return;
		}
		for (SpawnStats.Stat stat : SpawnStats.Stat.values()) {
			Double value = stats.get(stat);
			if (value == null) {
				continue;
			}
			EntityAttribute attribute = attributeFor(stat);
			if (attribute == null) {
				regenPerSecond = value.floatValue();
				continue;
			}
			EntityAttributeInstance instance = getAttributeInstance(attribute);
			if (instance != null) {
				instance.setBaseValue(value);
			}
		}
		String name = stats.getCustomName();
		if (name != null) {
			setCustomName(Text.literal(name));
		}
		setHealth(getMaxHealth());
	}

	public float getRegenPerSecond() {
		return regenPerSecond;
	}

	@Override
	public void tick() {
		super.tick();
		if (!getWorld().isClient && regenPerSecond > 0.0F && isAlive() && getHealth() < getMaxHealth()) {
			heal(regenPerSecond / 20.0F);
		}
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		if (regenPerSecond > 0.0F) {
			nbt.putFloat(REGEN_NBT_KEY, regenPerSecond);
		}
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		regenPerSecond = Math.max(0.0F, nbt.getFloat(REGEN_NBT_KEY));
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 4, state ->
			state.setAndContinue(state.isMoving() ? WALK : IDLE)));
		controllers.add(new AnimationController<>(this, "attack", 1, state -> {
			if (handSwinging) {
				return state.setAndContinue(ATTACK);
			}
			state.getController().forceAnimationReset();
			return PlayState.STOP;
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}
}
