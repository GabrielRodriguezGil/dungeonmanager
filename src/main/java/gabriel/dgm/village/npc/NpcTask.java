package gabriel.dgm.village.npc;

import java.util.function.Consumer;

import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

/**
 * One thing an NPC does: walk to a place (optional) and then act there for a while with an animation. Tasks are not
 * saved: after a restart the routine hands out new ones. Callbacks run on the server thread.
 */
public final class NpcTask {
	public enum Kind { WANDER, VISIT, WORK, SLEEP, PRAY, SIT, HOME, TALK, SHOP, TAVERN, MASS, LEAVE, ARRIVE }

	private final Kind kind;
	private final BlockPos target;
	private double tolerance = 1.6D;
	private int anim = VillagerNpcEntity.ANIM_NONE;
	private int actTicks = 100;
	private boolean snap;
	private double speed = 0.55D;
	private int reachTimeout = 20 * 40;
	private Consumer<VillagerNpcEntity> onArrive = npc -> {};
	private Consumer<VillagerNpcEntity> onDone = npc -> {};
	private Consumer<VillagerNpcEntity> onCancel = npc -> {};
	private Entity lookAt;
	private BlockPos lookAtPos;
	private ItemStack held = ItemStack.EMPTY;
	private boolean acting;
	private boolean ended;
	/** Ticks spent acting; tasks with a negative act time last until replaced. */
	int actedTicks;
	int walkTicks;

	public NpcTask(Kind kind, BlockPos target) {
		this.kind = kind;
		this.target = target == null ? null : target.toImmutable();
	}

	public NpcTask tolerance(double tolerance) {
		this.tolerance = tolerance;
		return this;
	}

	public NpcTask anim(int anim) {
		this.anim = anim;
		return this;
	}

	/** Ticks spent at the target; negative = until another task replaces it. */
	public NpcTask act(int ticks) {
		this.actTicks = ticks;
		return this;
	}

	/** Teleports to the exact block centre on arrival (seats, beds, the bar). */
	public NpcTask snap() {
		this.snap = true;
		return this;
	}

	public NpcTask speed(double speed) {
		this.speed = speed;
		return this;
	}

	public NpcTask reachTimeout(int ticks) {
		this.reachTimeout = ticks;
		return this;
	}

	public NpcTask onArrive(Consumer<VillagerNpcEntity> callback) {
		this.onArrive = callback;
		return this;
	}

	public NpcTask onDone(Consumer<VillagerNpcEntity> callback) {
		this.onDone = callback;
		return this;
	}

	public NpcTask onCancel(Consumer<VillagerNpcEntity> callback) {
		this.onCancel = callback;
		return this;
	}

	/** While acting, keeps looking at this entity (talk partner, the priest...). */
	public NpcTask lookAt(Entity entity) {
		this.lookAt = entity;
		return this;
	}

	/** While acting, keeps looking at this block (the altar, the bar). */
	public NpcTask lookAt(BlockPos pos) {
		this.lookAtPos = pos == null ? null : pos.toImmutable();
		return this;
	}

	/** Item held in the right hand while acting (fishing rod, hoe, mug). */
	public NpcTask held(ItemStack stack) {
		this.held = stack;
		return this;
	}

	public Entity lookTarget() {
		return lookAt;
	}

	public BlockPos lookPos() {
		return lookAtPos;
	}

	public ItemStack heldItem() {
		return held;
	}

	public Kind kind() {
		return kind;
	}

	public BlockPos target() {
		return target;
	}

	public double tolerance() {
		return tolerance;
	}

	public int anim() {
		return anim;
	}

	public int actTicks() {
		return actTicks;
	}

	public boolean snaps() {
		return snap;
	}

	public double speed() {
		return speed;
	}

	public int reachTimeout() {
		return reachTimeout;
	}

	public boolean isActing() {
		return acting;
	}

	public boolean isEnded() {
		return ended;
	}

	void arrive(VillagerNpcEntity npc) {
		acting = true;
		onArrive.accept(npc);
	}

	void done(VillagerNpcEntity npc) {
		if (!ended) {
			ended = true;
			onDone.accept(npc);
		}
	}

	void cancel(VillagerNpcEntity npc) {
		if (!ended) {
			ended = true;
			onCancel.accept(npc);
		}
	}
}
