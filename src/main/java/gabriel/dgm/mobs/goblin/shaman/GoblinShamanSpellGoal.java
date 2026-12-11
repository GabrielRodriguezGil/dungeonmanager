package gabriel.dgm.mobs.goblin.shaman;

import java.util.EnumSet;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Spells of the {@link GoblinShamanEntity}. When its target is visible and in range and a spell is off cooldown, the
 * shaman stops, draws a {@link ShamanCircleEntity} under the target's feet (where the target is at that moment, so
 * it can be dodged) and plays its cast animation until the circle resolves.
 * <p>
 * Roots go first when they are ready and the target can be rooted ({@link ShamanRootEntity#canRoot}); otherwise
 * the eruption. Each spell has its own cooldown.
 */
public class GoblinShamanSpellGoal extends Goal {
	private static final double CAST_RANGE = 16.0D;

	/** One spell: circle size, warning time, how long the shaman stays casting and its cooldowns. */
	private enum Spell {
		ERUPTION(ShamanCircleEntity.Kind.ERUPTION, GoblinShamanEntity.CAST_CIRCLE_ID,
			GoblinShamanEntity.ERUPTION_DAMAGE_FACTOR, 2.5F, 16, 30, 120, 30),
		ROOTS(ShamanCircleEntity.Kind.ROOTS, GoblinShamanEntity.CAST_ROOTS_ID,
			GoblinShamanEntity.ROOTS_DAMAGE_FACTOR, 1.2F, 11, 20, 240, 80);

		final ShamanCircleEntity.Kind kind;
		final int animation;
		final float damageFactor;
		final float radius;
		/** Ticks the circle charges before its spell resolves. */
		final int warmup;
		/** Ticks the shaman stays still casting (matches its cast animation). */
		final int castTicks;
		final int cooldown;
		/** Delay of the first cast of a fight. */
		final int firstDelay;

		Spell(ShamanCircleEntity.Kind kind, int animation, float damageFactor, float radius, int warmup,
				int castTicks, int cooldown, int firstDelay) {
			this.kind = kind;
			this.animation = animation;
			this.damageFactor = damageFactor;
			this.radius = radius;
			this.warmup = warmup;
			this.castTicks = castTicks;
			this.cooldown = cooldown;
			this.firstDelay = firstDelay;
		}
	}

	private final GoblinShamanEntity actor;
	private final int[] nextCastAge = new int[Spell.values().length];
	private boolean inFight;
	private Spell spell;
	private int ticks;
	private Vec3d castPos;

	public GoblinShamanSpellGoal(GoblinShamanEntity actor) {
		this.actor = actor;
		setControls(EnumSet.of(Control.MOVE, Control.LOOK));
	}

	@Override
	public boolean canStart() {
		LivingEntity target = actor.getTarget();
		if (target == null || !target.isAlive()) {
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
				|| actor.squaredDistanceTo(target) > CAST_RANGE * CAST_RANGE
				|| !actor.getVisibilityCache().canSee(target)) {
			return false;
		}
		spell = chooseSpell(target);
		return spell != null;
	}

	private Spell chooseSpell(LivingEntity target) {
		if (isReady(Spell.ROOTS) && ShamanRootEntity.canRoot(target)) {
			return Spell.ROOTS;
		}
		return isReady(Spell.ERUPTION) ? Spell.ERUPTION : null;
	}

	private boolean isReady(Spell s) {
		return actor.age >= nextCastAge[s.ordinal()];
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
		LivingEntity target = actor.getTarget();
		ticks = 0;
		castPos = target != null ? target.getPos() : actor.getPos();
		actor.getNavigation().stop();
		actor.setCasting(spell.animation);
		actor.playCastSound();
		if (actor.getWorld() instanceof ServerWorld world) {
			ShamanCircleEntity.cast(world, actor, castPos, spell.kind, spell.radius, spell.warmup,
				actor.spellDamage(spell.damageFactor));
		}
	}

	@Override
	public void stop() {
		actor.setCasting(GoblinShamanEntity.CAST_NONE);
		nextCastAge[spell.ordinal()] = actor.age + spell.cooldown;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		actor.getLookControl().lookAt(castPos.x, castPos.y, castPos.z, 30.0F, 30.0F);
		ticks++;
	}
}
