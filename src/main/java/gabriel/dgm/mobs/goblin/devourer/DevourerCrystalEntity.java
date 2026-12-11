package gabriel.dgm.mobs.goblin.devourer;

import gabriel.dgm.mobs.ModMobs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Mana crystal of the {@link GoblinDevourerEntity}'s phase 2 (fase 30b), purely visual: the circles
 * ({@link gabriel.dgm.mobs.goblin.shaman.ShamanCircleEntity}) do the hits.
 * <ul>
 *   <li>{@link Mode#SPIKE}: bursts out of the ground when a circle of the crystal row resolves, and sinks back
 *       ({@code emerge}).</li>
 *   <li>{@link Mode#FALL}: falls from {@link #getFallHeight()} blocks above a ceiling-crystal circle and lands when
 *       the circle resolves ({@code fall}; the renderer lowers it, nothing moves on the server).</li>
 *   <li>{@link Mode#HOOK} (hotfix 1.49.0): the head of the crystal hook, an entity of its own type
 *       ({@code ModMobs.DEVOURER_HOOK}, synced every tick) that the boss moves and discards itself ({@code hook}).</li>
 * </ul>
 * No collision, not summonable, never saved.
 */
public class DevourerCrystalEntity extends Entity implements GeoEntity {
	public enum Mode {
		SPIKE, FALL, HOOK
	}

	/** Ticks a crystal takes to fall from the ceiling. */
	public static final int FALL_TICKS = 12;
	private static final int SPIKE_LIFETIME = 30;
	/** Safety net: a hook the boss lost track of disappears after this many ticks. */
	private static final int HOOK_LIFETIME = 60;
	private static final RawAnimation EMERGE = RawAnimation.begin().thenPlay("emerge");
	private static final RawAnimation FALL = RawAnimation.begin().thenLoop("fall");
	private static final RawAnimation HOOK = RawAnimation.begin().thenLoop("hook");

	private static final TrackedData<Byte> MODE =
		DataTracker.registerData(DevourerCrystalEntity.class, TrackedDataHandlerRegistry.BYTE);
	private static final TrackedData<Float> FALL_HEIGHT =
		DataTracker.registerData(DevourerCrystalEntity.class, TrackedDataHandlerRegistry.FLOAT);
	private static final TrackedData<Integer> FALL_DURATION =
		DataTracker.registerData(DevourerCrystalEntity.class, TrackedDataHandlerRegistry.INTEGER);

	private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);

	public DevourerCrystalEntity(EntityType<? extends DevourerCrystalEntity> type, World world) {
		super(type, world);
		this.noClip = true;
		setNoGravity(true);
	}

	/** A spike bursting out of the ground at {@code pos}. Server only. */
	public static void spike(ServerWorld world, Vec3d pos) {
		DevourerCrystalEntity crystal = new DevourerCrystalEntity(ModMobs.DEVOURER_CRYSTAL, world);
		crystal.refreshPositionAndAngles(pos.x, pos.y, pos.z, world.random.nextFloat() * 360.0F, 0.0F);
		crystal.dataTracker.set(MODE, (byte) Mode.SPIKE.ordinal());
		world.spawnEntity(crystal);
	}

	/** A crystal that lands on {@code ground} in {@code ticks} ticks, from {@code height} blocks above. Server only. */
	public static void fall(ServerWorld world, Vec3d ground, float height, int ticks) {
		DevourerCrystalEntity crystal = new DevourerCrystalEntity(ModMobs.DEVOURER_CRYSTAL, world);
		crystal.refreshPositionAndAngles(ground.x, ground.y, ground.z, world.random.nextFloat() * 360.0F, 0.0F);
		crystal.dataTracker.set(MODE, (byte) Mode.FALL.ordinal());
		crystal.dataTracker.set(FALL_HEIGHT, height);
		crystal.dataTracker.set(FALL_DURATION, Math.max(1, ticks));
		world.spawnEntity(crystal);
	}

	/** Head of the Goblin Devourer's crystal hook at {@code pos}, pointing along {@code yaw}. Server only. */
	public static DevourerCrystalEntity hook(ServerWorld world, Vec3d pos, float yaw) {
		DevourerCrystalEntity crystal = new DevourerCrystalEntity(ModMobs.DEVOURER_HOOK, world);
		crystal.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0.0F);
		crystal.dataTracker.set(MODE, (byte) Mode.HOOK.ordinal());
		world.spawnEntity(crystal);
		return crystal;
	}

	/** Moves the hook head (server; the type is synced every tick so it flies smoothly). */
	public void moveHook(Vec3d pos, float yaw) {
		refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0.0F);
	}

	@Override
	protected void initDataTracker() {
		dataTracker.startTracking(MODE, (byte) 0);
		dataTracker.startTracking(FALL_HEIGHT, 6.0F);
		dataTracker.startTracking(FALL_DURATION, FALL_TICKS);
	}

	public Mode getMode() {
		byte mode = dataTracker.get(MODE);
		return mode == Mode.FALL.ordinal() ? Mode.FALL : mode == Mode.HOOK.ordinal() ? Mode.HOOK : Mode.SPIKE;
	}

	public float getFallHeight() {
		return dataTracker.get(FALL_HEIGHT);
	}

	/** Client: how high above the ground the falling crystal is drawn (accelerating, 0 once landed). */
	public float getFallOffset(float tickDelta) {
		if (getMode() != Mode.FALL) {
			return 0.0F;
		}
		float progress = MathHelper.clamp((age + tickDelta) / dataTracker.get(FALL_DURATION), 0.0F, 1.0F);
		return getFallHeight() * (1.0F - progress * progress);
	}

	@Override
	public void tick() {
		super.tick();
		if (getWorld().isClient) {
			return;
		}
		int lifetime = switch (getMode()) {
			case FALL -> dataTracker.get(FALL_DURATION);
			case HOOK -> HOOK_LIFETIME;
			case SPIKE -> SPIKE_LIFETIME;
		};
		if (age >= lifetime) {
			discard();
		}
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
		controllers.add(new AnimationController<>(this, "main", 0,
			state -> state.setAndContinue(switch (getMode()) {
				case FALL -> FALL;
				case HOOK -> HOOK;
				case SPIKE -> EMERGE;
			})));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animationCache;
	}
}
