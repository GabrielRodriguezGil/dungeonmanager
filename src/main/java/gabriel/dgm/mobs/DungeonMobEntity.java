package gabriel.dgm.mobs;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.HostileEntity;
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
 * </ul>
 */
public abstract class DungeonMobEntity extends HostileEntity implements GeoEntity {
	protected static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	protected static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
	protected static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("attack");

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);

	protected DungeonMobEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
		setPersistent();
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
