package gabriel.dgm.mobs;

import java.util.EnumSet;
import java.util.List;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Phase 1 attacks of the {@link GoblinDevourerEntity} (fase 30a; once mutated it keeps using them until fase 30b).
 * One attack at a time, each with its own cooldown and a short gap after any of them. In order of preference:
 * <ol>
 *   <li><b>Claw swipe</b> when its target is in reach: {@link #SWIPE_WINDUP} ticks (0.4 s) of warning, then the hit
 *       if the target did not step back.</li>
 *   <li><b>Tremor</b> when a player is within {@link GoblinDevourerEntity#TREMOR_TRIGGER_DISTANCE} blocks: a red
 *       circle around it and the impact {@link GoblinDevourerEntity#TREMOR_WARMUP} ticks later (1.2 s).</li>
 *   <li><b>Wandering skulls</b> while it has skulls on its back.</li>
 *   <li><b>Multiple eruption</b> and <b>brambles</b>.</li>
 * </ol>
 * It cannot be interrupted once started. Ranged attacks need a visible player in range.
 */
public class GoblinDevourerAttackGoal extends Goal {
	private static final int SWIPE_WINDUP = 8;
	private static final int THROW_RELEASE = 12;
	/** Ticks after any attack before the next one can start. */
	private static final int GAP_TICKS = 20;

	/** One attack: state (animation), how long the boss is busy, cooldown and delay of the first one of a fight. */
	private enum Attack {
		SWIPE(GoblinDevourerEntity.State.SWIPE, 14, 30, 0),
		TREMOR(GoblinDevourerEntity.State.SLAM, 34, 280, 100),
		SKULLS(GoblinDevourerEntity.State.THROW, 20, 300, 160),
		ERUPTION(GoblinDevourerEntity.State.ERUPTION, 30, 200, 40),
		BRAMBLES(GoblinDevourerEntity.State.BRAMBLES, 30, 240, 120);

		final GoblinDevourerEntity.State state;
		final int duration;
		final int cooldown;
		final int firstDelay;

		Attack(GoblinDevourerEntity.State state, int duration, int cooldown, int firstDelay) {
			this.state = state;
			this.duration = duration;
			this.cooldown = cooldown;
			this.firstDelay = firstDelay;
		}
	}

	private final GoblinDevourerEntity actor;
	private final int[] readyAge = new int[Attack.values().length];
	private boolean inFight;
	private int nextAttackAge;
	private Attack attack;
	private List<PlayerEntity> players;
	private Vec3d aim;
	private int ticks;

	public GoblinDevourerAttackGoal(GoblinDevourerEntity actor) {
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
			for (Attack a : Attack.values()) {
				readyAge[a.ordinal()] = actor.age + a.firstDelay;
			}
		}
		if (actor.age < nextAttackAge || !actor.isOnGround() || actor.getState() != GoblinDevourerEntity.State.NONE) {
			return false;
		}
		attack = choose(target);
		return attack != null;
	}

	private Attack choose(LivingEntity target) {
		if (isReady(Attack.SWIPE) && actor.edgeDistanceTo(target) <= GoblinDevourerEntity.SWIPE_REACH
				&& Math.abs(target.getY() - actor.getY()) < 2.0D && actor.getVisibilityCache().canSee(target)) {
			return Attack.SWIPE;
		}
		players = actor.findPlayers(GoblinDevourerEntity.ATTACK_RANGE);
		if (players.isEmpty()) {
			return null;
		}
		if (isReady(Attack.TREMOR)
				&& actor.edgeDistanceTo(players.get(0)) <= GoblinDevourerEntity.TREMOR_TRIGGER_DISTANCE) {
			return Attack.TREMOR;
		}
		if (isReady(Attack.SKULLS) && actor.availableSkulls() > 0) {
			return Attack.SKULLS;
		}
		if (isReady(Attack.ERUPTION)) {
			return Attack.ERUPTION;
		}
		return isReady(Attack.BRAMBLES) ? Attack.BRAMBLES : null;
	}

	private boolean isReady(Attack a) {
		return actor.age >= readyAge[a.ordinal()];
	}

	@Override
	public boolean shouldContinue() {
		return actor.isAlive() && ticks < attack.duration;
	}

	@Override
	public boolean canStop() {
		return false;
	}

	@Override
	public void start() {
		ticks = 0;
		actor.getNavigation().stop();
		actor.setState(attack.state);
		LivingEntity target = actor.getTarget();
		aim = target != null ? target.getPos() : actor.getPos().add(actor.getRotationVector());
		switch (attack) {
			case SWIPE -> actor.playSwipeWarning();
			case TREMOR -> actor.markTremor();
			case SKULLS -> actor.playCastSound();
			case ERUPTION -> {
				actor.playCastSound();
				actor.castEruptions(players);
			}
			case BRAMBLES -> {
				// The row goes towards the farthest player: brambles punish whoever stays at range.
				aim = players.get(players.size() - 1).getPos();
				actor.playCastSound();
				actor.castBrambles(aim);
			}
		}
	}

	@Override
	public void stop() {
		if (actor.getState() == attack.state) {
			actor.setState(GoblinDevourerEntity.State.NONE);
		}
		readyAge[attack.ordinal()] = actor.age + attack.cooldown;
		nextAttackAge = actor.age + GAP_TICKS;
		players = null;
	}

	@Override
	public boolean shouldRunEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		actor.getNavigation().stop();
		LivingEntity target = actor.getTarget();
		if (attack == Attack.SWIPE && target != null && ticks < SWIPE_WINDUP) {
			actor.getLookControl().lookAt(target, 30.0F, 30.0F);
			actor.setBodyYaw(actor.getHeadYaw());
		} else {
			actor.getLookControl().lookAt(aim.x, aim.y + 1.0D, aim.z, 30.0F, 30.0F);
		}
		ticks++;
		if (attack == Attack.SWIPE && ticks == SWIPE_WINDUP && target != null) {
			actor.swipe(target);
		} else if (attack == Attack.TREMOR && ticks == GoblinDevourerEntity.TREMOR_WARMUP) {
			actor.tremorImpact();
		} else if (attack == Attack.SKULLS && ticks == THROW_RELEASE && players != null) {
			actor.throwSkulls(players);
		}
	}
}
