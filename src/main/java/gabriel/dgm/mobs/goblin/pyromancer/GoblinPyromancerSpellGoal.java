package gabriel.dgm.mobs.goblin.pyromancer;

import java.util.EnumSet;

import gabriel.dgm.mobs.goblin.shaman.ShamanCircleEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Spells of the {@link GoblinPyromancerEntity}, built like {@link gabriel.dgm.mobs.goblin.shaman.GoblinShamanSpellGoal}: with its target visible and
 * in range, the pyromancer stops and casts the first spell that is off cooldown, in this order:
 * <ol>
 *   <li><b>Ember rain</b> (rare): {@value #EMBER_COUNT} small orange circles around the target (the first one at its
 *       feet) that burst one after another.</li>
 *   <li><b>Flame pool</b>: an orange circle at the target's feet; after the charge the ground burns for a while.</li>
 *   <li><b>Fireball</b>: a slow fireball thrown at the target.</li>
 * </ol>
 */
public class GoblinPyromancerSpellGoal extends Goal {
	private static final double CAST_RANGE = 16.0D;
	private static final int EMBER_COUNT = 4;
	private static final float EMBER_RADIUS = 1.5F;
	/** Charge of the first ember; each next one bursts {@link #EMBER_STAGGER} ticks later. */
	private static final int EMBER_WARMUP = 14;
	private static final int EMBER_STAGGER = 6;
	/** The other embers land this far (min-max) from the target. */
	private static final double EMBER_MIN_OFFSET = 1.5D;
	private static final double EMBER_MAX_OFFSET = 3.0D;
	private static final float POOL_RADIUS = 2.5F;
	private static final int POOL_WARMUP = 16;
	/** Tick of the fireball cast when the fireball leaves the hand (matches cast_fireball). */
	private static final int FIREBALL_RELEASE_TICK = 8;

	private enum Spell {
		// animation, cast ticks, cooldown, first delay
		EMBERS(GoblinPyromancerEntity.CAST_EMBERS, 30, 300, 160),
		POOL(GoblinPyromancerEntity.CAST_POOL, 24, 200, 80),
		FIREBALL(GoblinPyromancerEntity.CAST_FIREBALL, 10, 80, 30);

		final int animation;
		/** Ticks the pyromancer stays still casting (matches its cast animation). */
		final int castTicks;
		final int cooldown;
		/** Delay of the first cast of a fight. */
		final int firstDelay;

		Spell(int animation, int castTicks, int cooldown, int firstDelay) {
			this.animation = animation;
			this.castTicks = castTicks;
			this.cooldown = cooldown;
			this.firstDelay = firstDelay;
		}
	}

	private final GoblinPyromancerEntity actor;
	private final int[] nextCastAge = new int[Spell.values().length];
	private boolean inFight;
	private Spell spell;
	private int ticks;
	private LivingEntity target;
	private Vec3d castPos;

	public GoblinPyromancerSpellGoal(GoblinPyromancerEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		LivingEntity current = actor.getTarget();
		if (current == null || !current.isAlive()) {
			inFight = false;
			return false;
		}
		if (!inFight) {
			inFight = true;
			for (Spell s : Spell.values()) {
				nextCastAge[s.ordinal()] = actor.age + s.firstDelay;
			}
		}
		if (!actor.isOnGround()
				|| actor.squaredDistanceTo(current) > CAST_RANGE * CAST_RANGE
				|| !actor.getVisibilityCache().canSee(current)) {
			return false;
		}
		for (Spell s : Spell.values()) {
			if (actor.age >= nextCastAge[s.ordinal()]) {
				spell = s;
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < spell.castTicks;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		target = actor.getTarget();
		ticks = 0;
		castPos = target != null ? target.getPos() : actor.getPos();
		actor.getNavigation().stop();
		actor.setCasting(spell.animation);
		actor.playCastSound();
		if (!(actor.getWorld() instanceof ServerWorld world)) {
			return;
		}
		switch (spell) {
			case POOL -> ShamanCircleEntity.cast(world, actor, castPos, ShamanCircleEntity.Kind.FLAME_POOL, POOL_RADIUS,
				POOL_WARMUP, actor.spellDamage(GoblinPyromancerEntity.POOL_DAMAGE_FACTOR));
			case EMBERS -> castEmbers(world);
			case FIREBALL -> {
				// Thrown at FIREBALL_RELEASE_TICK.
			}
		}
	}

	private void castEmbers(ServerWorld world) {
		float damage = actor.spellDamage(GoblinPyromancerEntity.EMBER_DAMAGE_FACTOR);
		double baseAngle = actor.getRandom().nextDouble() * Math.PI * 2.0D;
		for (int i = 0; i < EMBER_COUNT; i++) {
			Vec3d pos = castPos;
			if (i > 0) {
				double angle = baseAngle + (i - 1) * (Math.PI * 2.0D / (EMBER_COUNT - 1))
					+ (actor.getRandom().nextDouble() - 0.5D) * 0.6D;
				double offset = EMBER_MIN_OFFSET + actor.getRandom().nextDouble() * (EMBER_MAX_OFFSET - EMBER_MIN_OFFSET);
				pos = castPos.add(Math.cos(angle) * offset, 0.0D, Math.sin(angle) * offset);
			}
			ShamanCircleEntity.cast(world, actor, pos, ShamanCircleEntity.Kind.EMBER, EMBER_RADIUS,
				EMBER_WARMUP + i * EMBER_STAGGER, damage);
		}
	}

	@Override
	public void stop() {
		actor.setCasting(GoblinPyromancerEntity.CAST_NONE);
		nextCastAge[spell.ordinal()] = actor.age + spell.cooldown;
		target = null;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		if (spell == Spell.FIREBALL && target != null && target.isAlive()) {
			actor.getLookControl().lookAt(target, 30.0F, 30.0F);
			if (ticks == FIREBALL_RELEASE_TICK && !actor.getWorld().isClient) {
				actor.throwFireball(target);
			}
		} else {
			actor.getLookControl().lookAt(castPos.x, castPos.y, castPos.z, 30.0F, 30.0F);
		}
		ticks++;
	}
}
