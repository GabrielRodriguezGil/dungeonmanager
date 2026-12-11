package gabriel.dgm.mobs.goblin.devourer;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Attacks of the {@link GoblinDevourerEntity}. One attack at a time, each with its own cooldown and a short gap after
 * any of them; the cooldowns of a phase start over (with their first delays) when it mutates.
 * <p>
 * <b>Phase 1</b> (fase 30a), in order of preference:
 * <ol>
 *   <li><b>Claw swipe</b> when its target is in reach: {@link #SWIPE_WINDUP} ticks (0.4 s) of warning, then the hit
 *       if the target did not step back.</li>
 *   <li><b>Tremor</b> when a player is within {@link GoblinDevourerEntity#TREMOR_TRIGGER_DISTANCE} blocks: a red
 *       circle around it and the impact {@link GoblinDevourerEntity#TREMOR_WARMUP} ticks later (0.8 s).</li>
 *   <li><b>Wandering skulls</b> while it has skulls on its back.</li>
 *   <li><b>Multiple eruption</b> and <b>brambles</b>.</li>
 * </ol>
 * <b>Phase 2</b> (fase 30b), in order of preference:
 * <ol>
 *   <li><b>Crystal pillars</b> when a new set is due: it drives its staff into the ground and they rise.</li>
 *   <li><b>Crystal hook</b> (hotfix 1.49.0) when a player stands far from it: {@link #HOOK_THROW} ticks of warning,
 *       then the hook flies to them, drags them in and it strikes at {@link #HOOK_STRIKE}. It cannot miss.</li>
 *   <li><b>Crystal claw</b> when its target is in reach: {@link #CLAW_WINDUP} ticks (0.5 s) of warning.</li>
 *   <li><b>Mana beam</b>: marks the 90 degree fan in front of it for {@link GoblinDevourerEntity#BEAM_WARMUP} ticks
 *       and sweeps it from one edge to the other in {@link GoblinDevourerEntity#BEAM_SWEEP_TICKS} ticks.</li>
 *   <li><b>Crystal row</b> towards the farthest player.</li>
 * </ol>
 * It cannot be interrupted once started. Ranged attacks need a visible player in range.
 */
public class GoblinDevourerAttackGoal extends Goal {
	private static final int SWIPE_WINDUP = 8;
	private static final int THROW_RELEASE = 12;
	private static final int CLAW_WINDUP = 10;
	/** Tick of the "slam" animation at which the staff hits the ground and the pillars rise. */
	private static final int SUMMON_IMPACT = 24;
	/** The beam is only cast with a player within its length (plus a little). */
	private static final double BEAM_TRIGGER_DISTANCE = GoblinDevourerEntity.BEAM_LENGTH + 2.0D;
	/** Crystal hook: throw, latch (end of the flight), last tick of the drag and strike (matches "hook"). */
	private static final int HOOK_THROW = 12;
	private static final int HOOK_LATCH = 16;
	private static final int HOOK_STRIKE = 29;
	/** Ticks after any attack before the next one can start. */
	private static final int GAP_TICKS = 20;

	/**
	 * One attack: state (animation), how long the boss is busy, cooldown and delay of the first one of a fight (or of
	 * phase 2).
	 */
	private enum Attack {
		SWIPE(GoblinDevourerEntity.State.SWIPE, 14, 30, 0),
		TREMOR(GoblinDevourerEntity.State.SLAM, 26, 280, 100),
		SKULLS(GoblinDevourerEntity.State.THROW, 20, 300, 160),
		ERUPTION(GoblinDevourerEntity.State.ERUPTION, 30, 200, 40),
		BRAMBLES(GoblinDevourerEntity.State.BRAMBLES, 30, 240, 120),
		CLAW(GoblinDevourerEntity.State.CLAW, 16, 40, 0),
		BEAM(GoblinDevourerEntity.State.BEAM, GoblinDevourerEntity.BEAM_WARMUP + GoblinDevourerEntity.BEAM_SWEEP_TICKS
			+ 10, 240, 100),
		CRYSTAL_ROW(GoblinDevourerEntity.State.CRYSTAL_LINE, 30, 200, 60),
		PILLARS(GoblinDevourerEntity.State.SUMMON, 34, 0, 0),
		HOOK(GoblinDevourerEntity.State.HOOK, 40, 280, 120);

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
	/** Phase the cooldowns were last started for. */
	private boolean phaseTwo;
	private int nextAttackAge;
	private Attack attack;
	private List<PlayerEntity> players;
	private Vec3d aim;
	private int ticks;
	/** Mana beam: centre of the fan, sweep direction (+1 / -1) and the players already hit. */
	private float beamYaw;
	private int beamDirection;
	private final Set<UUID> beamHits = new HashSet<>();
	/** Crystal hook: the hooked player and the hook head. */
	private PlayerEntity hookTarget;
	private DevourerCrystalEntity hook;
	private boolean hookStruck;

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
		if (!inFight || phaseTwo != actor.isMutated()) {
			inFight = true;
			phaseTwo = actor.isMutated();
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
		if (actor.isMutated()) {
			return choosePhaseTwo(target);
		}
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

	private Attack choosePhaseTwo(LivingEntity target) {
		if (actor.isPillarSetDue()) {
			return Attack.PILLARS;
		}
		if (isReady(Attack.HOOK)) {
			hookTarget = actor.findHookTarget();
			if (hookTarget != null) {
				return Attack.HOOK;
			}
		}
		if (isReady(Attack.CLAW) && actor.edgeDistanceTo(target) <= GoblinDevourerEntity.CRYSTAL_CLAW_REACH
				&& Math.abs(target.getY() - actor.getY()) < 2.5D && actor.getVisibilityCache().canSee(target)) {
			return Attack.CLAW;
		}
		players = actor.findPlayers(GoblinDevourerEntity.ATTACK_RANGE);
		if (players.isEmpty()) {
			return null;
		}
		if (isReady(Attack.BEAM) && actor.distanceTo(players.get(0)) <= BEAM_TRIGGER_DISTANCE) {
			return Attack.BEAM;
		}
		return isReady(Attack.CRYSTAL_ROW) ? Attack.CRYSTAL_ROW : null;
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
			case CLAW -> actor.playClawWarning();
			case BEAM -> {
				// Aimed at its target if it can see it, else at the closest player.
				Vec3d at = target != null && actor.getVisibilityCache().canSee(target) ? target.getPos()
					: players.get(0).getPos();
				beamYaw = actor.yawTowards(at);
				beamDirection = actor.getRandom().nextBoolean() ? 1 : -1;
				beamHits.clear();
				actor.faceYaw(beamYaw);
				actor.playBeamWarning();
			}
			case CRYSTAL_ROW -> {
				aim = players.get(players.size() - 1).getPos();
				actor.playCastSound();
				actor.castCrystalRow(aim);
			}
			case PILLARS -> actor.playCastSound();
			case HOOK -> {
				hook = null;
				hookStruck = false;
				aim = hookTarget.getPos();
				actor.faceYaw(actor.yawTowards(aim));
				actor.hookWarning(hookTarget, true);
			}
		}
	}

	@Override
	public void stop() {
		if (actor.getState() == attack.state) {
			actor.setState(GoblinDevourerEntity.State.NONE);
		}
		if (hook != null) {
			hook.discard();
			hook = null;
		}
		hookTarget = null;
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
		if (attack == Attack.BEAM) {
			tickBeam();
			return;
		}
		if (attack == Attack.HOOK) {
			tickHook();
			return;
		}
		boolean windup = (attack == Attack.SWIPE && ticks < SWIPE_WINDUP)
			|| (attack == Attack.CLAW && ticks < CLAW_WINDUP);
		if (windup && target != null) {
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
		} else if (attack == Attack.CLAW && ticks == CLAW_WINDUP && target != null) {
			actor.crystalClaw(target);
		} else if (attack == Attack.PILLARS && ticks == SUMMON_IMPACT) {
			actor.summonPillars();
		}
	}

	/** Crystal hook: warning, flight, drag and strike. Once thrown it always reaches its player. */
	private void tickHook() {
		ticks++;
		if (hookTarget == null || !hookTarget.isAlive() || hookTarget.isRemoved()) {
			if (hook != null) {
				hook.discard();
				hook = null;
			}
			return;
		}
		actor.faceYaw(actor.yawTowards(hookTarget.getPos()));
		actor.getLookControl().lookAt(hookTarget, 30.0F, 30.0F);
		if (ticks < HOOK_THROW) {
			if (ticks % 3 == 0) {
				actor.hookWarning(hookTarget, false);
			}
		} else if (ticks == HOOK_THROW) {
			hook = actor.throwHook(hookTarget);
		} else if (ticks < HOOK_LATCH) {
			if (hook != null) {
				actor.flyHook(hook, hookTarget, (ticks - HOOK_THROW) / (float) (HOOK_LATCH - HOOK_THROW));
			}
		} else if (ticks == HOOK_LATCH) {
			actor.hookLatch(hookTarget);
			actor.pullHooked(hook, hookTarget);
		} else if (ticks < HOOK_STRIKE) {
			actor.pullHooked(hook, hookTarget);
		} else if (!hookStruck) {
			hookStruck = true;
			if (hook != null) {
				hook.discard();
				hook = null;
			}
			actor.hookStrike(hookTarget);
		}
	}

	/** Mana beam: the warning, then the sweep from one edge of the fan to the other, turning the boss with it. */
	private void tickBeam() {
		int warmup = GoblinDevourerEntity.BEAM_WARMUP;
		int sweep = GoblinDevourerEntity.BEAM_SWEEP_TICKS;
		float half = GoblinDevourerEntity.BEAM_HALF_ANGLE;
		float startYaw = beamYaw - beamDirection * half;
		if (ticks < warmup) {
			actor.faceYaw(beamYaw);
			if (ticks % 4 == 0) {
				actor.drawBeamWarning(beamYaw, startYaw);
			}
		} else if (ticks < warmup + sweep) {
			float progress = (ticks - warmup) / (float) (sweep - 1);
			float yaw = startYaw + beamDirection * 2.0F * half * progress;
			actor.faceYaw(yaw);
			actor.fireBeam(yaw, beamHits);
		}
		ticks++;
	}
}
