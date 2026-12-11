package gabriel.dgm.mobs.goblin.shaman;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.joml.Vector3f;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.ModMobs;
import gabriel.dgm.mobs.combat.ManaDamage;
import gabriel.dgm.mobs.goblin.devourer.DevourerCrystalEntity;
import gabriel.dgm.mobs.goblin.devourer.GoblinDevourerEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * Magic circle a goblin shaman draws on the ground under its target. It is a warning: it charges for
 * {@link #getWarmup()} ticks (spinning and glowing, see {@code ShamanCircleRenderer}) and then resolves its spell on
 * whoever is still inside. Players can always step out in time.
 * <p>
 * Not a living entity, no collision, not summonable and never saved: if its chunk unloads mid-cast it just
 * disappears. The server decides everything; the client only draws it and adds a few sparks.
 */
public class ShamanCircleEntity extends Entity {
	public static final RegistryKey<DamageType> ERUPTION_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_shaman_eruption"));
	/** Flame pool of the goblin pyromancer: the ground burns, hurting whoever stands inside every second. */
	public static final RegistryKey<DamageType> FLAMES_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_pyromancer_flames"));
	/** One ember of the goblin pyromancer's ember rain. */
	public static final RegistryKey<DamageType> EMBERS_DAMAGE_TYPE =
		RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(DungeonManager.MOD_ID, "goblin_pyromancer_embers"));
	/** Ticks a flame pool keeps burning after its charge. */
	public static final int BURN_TICKS = 80;
	/** Ticks between two hits of a burning flame pool. */
	private static final int BURN_INTERVAL = 20;
	/** Seconds a flame pool or an ember sets its victims on fire. */
	private static final int FIRE_SECONDS = 2;
	/** Ticks the circle stays after its spell, fading out. */
	public static final int FADE_TICKS = 10;
	/** Height of the cylinder above the circle where players are hit. */
	private static final double HIT_HEIGHT = 3.0D;
	/** Upward push of the eruption (scaled by the player's knockback resistance). */
	private static final double ERUPTION_LAUNCH = 0.9D;
	/** Mint green of the shaman's magic (RGB 0-1). */
	public static final Vector3f MINT = new Vector3f(0.50F, 1.0F, 0.83F);
	private static final DustParticleEffect MINT_DUST = new DustParticleEffect(MINT, 1.2F);
	/** Red of the warning circles (RGB 0-1). */
	public static final Vector3f WARNING_RED = new Vector3f(1.0F, 0.15F, 0.1F);
	private static final DustParticleEffect RED_DUST = new DustParticleEffect(WARNING_RED, 1.2F);
	/** Orange of the goblin pyromancer's fire (RGB 0-1). */
	public static final Vector3f FIRE_ORANGE = new Vector3f(1.0F, 0.45F, 0.08F);
	private static final DustParticleEffect ORANGE_DUST = new DustParticleEffect(FIRE_ORANGE, 1.2F);
	/** Cyan of the Goblin Devourer's mana crystals (RGB 0-1). */
	public static final Vector3f CRYSTAL_CYAN = new Vector3f(0.25F, 0.95F, 1.0F);
	private static final DustParticleEffect CYAN_DUST = new DustParticleEffect(CRYSTAL_CYAN, 1.2F);
	/** Upward push of a crystal of the crystal row (scaled by the player's knockback resistance). */
	private static final double CRYSTAL_ROW_LAUNCH = 1.0D;
	/** Highest a ceiling crystal falls from, and lowest (low ceilings). */
	private static final float MAX_FALL_HEIGHT = 8.0F;
	private static final float MIN_FALL_HEIGHT = 2.0F;
	/** Length of the falling crystal's model, so it starts with its top against the ceiling. */
	private static final double FALLING_CRYSTAL_LENGTH = 1.5D;

	private static final TrackedData<Byte> KIND =
		DataTracker.registerData(ShamanCircleEntity.class, TrackedDataHandlerRegistry.BYTE);
	private static final TrackedData<Float> RADIUS =
		DataTracker.registerData(ShamanCircleEntity.class, TrackedDataHandlerRegistry.FLOAT);
	private static final TrackedData<Integer> WARMUP =
		DataTracker.registerData(ShamanCircleEntity.class, TrackedDataHandlerRegistry.INTEGER);

	/** Spell a circle resolves. */
	public enum Kind {
		/** Earth eruption: damage and launch upwards. */
		ERUPTION,
		/** Roots burst out and hold whoever is inside ({@link ShamanRootEntity}). */
		ROOTS,
		/** Visual only, drawn red: marks where something will hit (e.g. the Goblin Berserker's leap). */
		WARNING,
		/** Pyromancer: the ground burns for {@link #BURN_TICKS}, hurting whoever is inside every second. */
		FLAME_POOL,
		/** Pyromancer: one ember of the ember rain falls and bursts. */
		EMBER,
		/** Goblin Devourer (fase 30b): a crystal spike bursts out, hurts and launches upwards. */
		CRYSTAL_ROW,
		/** Goblin Devourer (fase 30b), unstable: a crystal falls from the ceiling and shatters. */
		CRYSTAL_FALL;

		/** Fire circles are drawn orange. */
		public boolean isFire() {
			return this == FLAME_POOL || this == EMBER;
		}

		/** The Goblin Devourer's crystal circles are drawn cyan. */
		public boolean isCrystal() {
			return this == CRYSTAL_ROW || this == CRYSTAL_FALL;
		}
	}

	private UUID ownerUuid;
	private LivingEntity owner;
	private float damage;
	/**
	 * Damage type of an eruption or of the roots; null = the goblin shaman's own (fase 30a: the Goblin Devourer). The
	 * crystal circles always get one.
	 */
	private RegistryKey<DamageType> damageType;
	/** Ceiling crystal: blocks above the circle it falls from (server only, measured when cast). */
	private float fallHeight = MAX_FALL_HEIGHT;

	public ShamanCircleEntity(EntityType<? extends ShamanCircleEntity> type, World world) {
		super(type, world);
		this.noClip = true;
		setNoGravity(true);
	}

	/**
	 * Draws a circle on the ground under {@code target} (snapped down to the first solid surface within 4 blocks).
	 * {@code damage} is taken from the caster when the spell is cast. Server only.
	 */
	public static ShamanCircleEntity cast(ServerWorld world, LivingEntity caster, Vec3d target, Kind kind,
			float radius, int warmup, float damage) {
		return cast(world, caster, target, kind, radius, warmup, damage, null);
	}

	/**
	 * Same as {@link #cast(ServerWorld, LivingEntity, Vec3d, Kind, float, int, float)}, with the damage type of an
	 * {@code ERUPTION} or {@code ROOTS} circle ({@code null} = the goblin shaman's), so another caster gets its own
	 * death messages.
	 */
	public static ShamanCircleEntity cast(ServerWorld world, LivingEntity caster, Vec3d target, Kind kind,
			float radius, int warmup, float damage, RegistryKey<DamageType> damageType) {
		ShamanCircleEntity circle = new ShamanCircleEntity(ModMobs.SHAMAN_CIRCLE, world);
		Vec3d ground = findGround(world, target, circle);
		circle.refreshPositionAndAngles(ground.x, ground.y, ground.z, 0.0F, 0.0F);
		circle.dataTracker.set(KIND, (byte) kind.ordinal());
		circle.dataTracker.set(RADIUS, radius);
		circle.dataTracker.set(WARMUP, warmup);
		circle.owner = caster;
		circle.ownerUuid = caster.getUuid();
		circle.damage = damage;
		circle.damageType = damageType;
		if (kind == Kind.CRYSTAL_FALL) {
			circle.fallHeight = measureFallHeight(world, ground, circle);
		}
		world.spawnEntity(circle);
		if (kind != Kind.WARNING) {
			world.playSound(null, ground.x, ground.y, ground.z, SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK,
				SoundCategory.HOSTILE, 1.0F, 0.6F);
		}
		return circle;
	}

	private static Vec3d findGround(World world, Vec3d target, Entity entity) {
		Vec3d start = target.add(0.0D, 0.5D, 0.0D);
		BlockHitResult hit = world.raycast(new RaycastContext(start, target.add(0.0D, -4.0D, 0.0D),
			RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, entity));
		return hit.getType() == HitResult.Type.MISS ? target : hit.getPos();
	}

	/** Room above {@code ground} for a falling crystal: up to the ceiling, between the minimum and the maximum. */
	private static float measureFallHeight(World world, Vec3d ground, Entity entity) {
		Vec3d start = ground.add(0.0D, 0.5D, 0.0D);
		BlockHitResult hit = world.raycast(new RaycastContext(start, ground.add(0.0D, MAX_FALL_HEIGHT + 0.5D, 0.0D),
			RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, entity));
		double room = hit.getType() == HitResult.Type.MISS ? MAX_FALL_HEIGHT + FALLING_CRYSTAL_LENGTH
			: hit.getPos().y - ground.y;
		return (float) MathHelper.clamp(room - FALLING_CRYSTAL_LENGTH, MIN_FALL_HEIGHT, MAX_FALL_HEIGHT);
	}

	@Override
	protected void initDataTracker() {
		dataTracker.startTracking(KIND, (byte) 0);
		dataTracker.startTracking(RADIUS, 2.5F);
		dataTracker.startTracking(WARMUP, 24);
	}

	public Kind getKind() {
		Kind[] kinds = Kind.values();
		return kinds[MathHelper.clamp(dataTracker.get(KIND), 0, kinds.length - 1)];
	}

	public float getRadius() {
		return dataTracker.get(RADIUS);
	}

	/** Ticks from the moment the circle appears until its spell resolves. */
	public int getWarmup() {
		return dataTracker.get(WARMUP);
	}

	@Override
	public void tick() {
		super.tick();
		int warmup = getWarmup();
		if (getWorld().isClient) {
			if (age < warmup) {
				spawnChargeSparks();
			}
			return;
		}
		int burn = getKind() == Kind.FLAME_POOL ? BURN_TICKS : 0;
		if (getKind() == Kind.CRYSTAL_FALL) {
			int fall = Math.min(DevourerCrystalEntity.FALL_TICKS, warmup);
			if (age == warmup - fall) {
				DevourerCrystalEntity.fall((ServerWorld) getWorld(), getPos(), fallHeight, fall);
			}
		}
		if (age == warmup) {
			resolve((ServerWorld) getWorld());
		} else if (burn > 0 && age > warmup && age < warmup + burn) {
			burn((ServerWorld) getWorld(), age - warmup);
		} else if (age >= warmup + burn + FADE_TICKS) {
			discard();
		}
	}

	/** Client: sparks rising from the edge of the ring while it charges (embers also fall from above). */
	private void spawnChargeSparks() {
		float radius = getRadius();
		Kind kind = getKind();
		DustParticleEffect dust = kind == Kind.WARNING ? RED_DUST : kind.isFire() ? ORANGE_DUST
			: kind.isCrystal() ? CYAN_DUST : MINT_DUST;
		for (int i = 0; i < 2; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0D;
			double r = radius * (0.85D + random.nextDouble() * 0.15D);
			getWorld().addParticle(dust, getX() + Math.cos(angle) * r, getY() + 0.1D,
				getZ() + Math.sin(angle) * r, 0.0D, 0.0D, 0.0D);
		}
		if (kind == Kind.EMBER && age % 2 == 0) {
			double r = random.nextDouble() * radius * 0.6D;
			double angle = random.nextDouble() * Math.PI * 2.0D;
			getWorld().addParticle(ParticleTypes.FLAME, getX() + Math.cos(angle) * r, getY() + 3.5D,
				getZ() + Math.sin(angle) * r, 0.0D, -0.25D, 0.0D);
		}
	}

	private void resolve(ServerWorld world) {
		switch (getKind()) {
			case ERUPTION -> erupt(world);
			case ROOTS -> spawnRoots(world);
			case WARNING -> {
				// Visual only: whoever cast it resolves the hit.
			}
			case FLAME_POOL -> {
				world.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.HOSTILE,
					1.2F, 0.7F);
				burn(world, 0);
			}
			case EMBER -> burstEmber(world);
			case CRYSTAL_ROW -> crystalSpike(world);
			case CRYSTAL_FALL -> crystalImpact(world);
		}
	}

	/** Crystal row: a spike bursts out, hurts whoever is inside (once per row) and launches them upwards. */
	private void crystalSpike(ServerWorld world) {
		DevourerCrystalEntity.spike(world, getPos());
		LivingEntity attacker = getOwner(world);
		for (PlayerEntity player : playersInside(world)) {
			if (attacker instanceof GoblinDevourerEntity devourer && !devourer.claimCrystalRowHit(player)) {
				continue;
			}
			if (ManaDamage.damage(player, crystalSource(world, attacker), damage, ManaDamage.shareOf(attacker))) {
				double resistance = 1.0D - player.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
				if (resistance > 0.0D) {
					Vec3d velocity = player.getVelocity();
					player.setVelocity(velocity.x, Math.max(velocity.y, 0.0D) + CRYSTAL_ROW_LAUNCH * resistance,
						velocity.z);
					player.velocityModified = true;
				}
			}
		}
		float radius = getRadius();
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.getDefaultState()),
			getX(), getY() + 0.3D, getZ(), 20, radius * 0.4D, 0.2D, radius * 0.4D, 0.2D);
		world.spawnParticles(CYAN_DUST, getX(), getY() + 0.8D, getZ(), 15, radius * 0.4D, 0.6D, radius * 0.4D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_CLUSTER_PLACE, SoundCategory.HOSTILE,
			1.4F, 0.7F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_POINTED_DRIPSTONE_LAND, SoundCategory.HOSTILE,
			1.0F, 0.6F);
	}

	/** Ceiling crystal: shatters on the ground and hurts whoever is inside. */
	private void crystalImpact(ServerWorld world) {
		LivingEntity attacker = getOwner(world);
		for (PlayerEntity player : playersInside(world)) {
			ManaDamage.damage(player, crystalSource(world, attacker), damage, ManaDamage.shareOf(attacker));
		}
		float radius = getRadius();
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.getDefaultState()),
			getX(), getY() + 0.3D, getZ(), 40, radius * 0.4D, 0.3D, radius * 0.4D, 0.3D);
		world.spawnParticles(CYAN_DUST, getX(), getY() + 0.5D, getZ(), 25, radius * 0.5D, 0.4D, radius * 0.5D, 0.0D);
		world.spawnParticles(ParticleTypes.END_ROD, getX(), getY() + 0.4D, getZ(), 8, radius * 0.3D, 0.2D,
			radius * 0.3D, 0.1D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, SoundCategory.HOSTILE,
			1.6F, 0.6F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.HOSTILE, 1.0F, 0.7F);
	}

	private DamageSource crystalSource(ServerWorld world, LivingEntity attacker) {
		return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(
			damageType != null ? damageType : ERUPTION_DAMAGE_TYPE), this, attacker != null ? attacker : this);
	}

	/** Players (not creative or spectator) inside the circle's cylinder. */
	private List<PlayerEntity> playersInside(ServerWorld world) {
		float radius = getRadius();
		Box area = new Box(getX() - radius, getY() - 0.5D, getZ() - radius,
			getX() + radius, getY() + HIT_HEIGHT, getZ() + radius);
		List<PlayerEntity> inside = new ArrayList<>();
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			if (dx * dx + dz * dz <= radius * radius) {
				inside.add(player);
			}
		}
		return inside;
	}

	/** One tick of a burning flame pool ({@code tick} counts from the end of the charge). */
	private void burn(ServerWorld world, int tick) {
		float radius = getRadius();
		if (tick % 2 == 0) {
			for (int i = 0; i < 6; i++) {
				double angle = random.nextDouble() * Math.PI * 2.0D;
				double r = Math.sqrt(random.nextDouble()) * radius;
				world.spawnParticles(ParticleTypes.FLAME, getX() + Math.cos(angle) * r, getY() + 0.1D,
					getZ() + Math.sin(angle) * r, 0, 0.0D, 1.0D, 0.0D, 0.04D + random.nextDouble() * 0.04D);
			}
			world.spawnParticles(ParticleTypes.SMOKE, getX(), getY() + 0.4D, getZ(), 2,
				radius * 0.5D, 0.2D, radius * 0.5D, 0.01D);
		}
		if (tick % 20 == 10) {
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.HOSTILE,
				1.0F, 0.9F);
		}
		if (tick % BURN_INTERVAL == 0) {
			hitPlayersInside(world, FLAMES_DAMAGE_TYPE, damage, FIRE_SECONDS);
		}
	}

	/** One ember of the ember rain bursts: a single hit and a small blast of fire. */
	private void burstEmber(ServerWorld world) {
		float radius = getRadius();
		hitPlayersInside(world, EMBERS_DAMAGE_TYPE, damage, FIRE_SECONDS);
		world.spawnParticles(ParticleTypes.FLAME, getX(), getY() + 0.3D, getZ(), 30,
			radius * 0.4D, 0.3D, radius * 0.4D, 0.08D);
		world.spawnParticles(ParticleTypes.LAVA, getX(), getY() + 0.2D, getZ(), 6,
			radius * 0.3D, 0.1D, radius * 0.3D, 0.0D);
		world.spawnParticles(ORANGE_DUST, getX(), getY() + 0.5D, getZ(), 15,
			radius * 0.5D, 0.4D, radius * 0.5D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE,
			0.6F, 1.4F);
	}

	/** Damages every player inside the circle (players only, never the mod's mobs) and sets them on fire. */
	private void hitPlayersInside(ServerWorld world, RegistryKey<DamageType> type, float amount, int fireSeconds) {
		float radius = getRadius();
		LivingEntity attacker = getOwner(world);
		DamageSource source = new DamageSource(
			world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(type), this,
			attacker != null ? attacker : this);
		Box area = new Box(getX() - radius, getY() - 0.5D, getZ() - radius,
			getX() + radius, getY() + HIT_HEIGHT, getZ() + radius);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			if (dx * dx + dz * dz <= radius * radius && ManaDamage.damage(player, source, amount, ManaDamage.shareOf(attacker))) {
				player.setOnFireFor(fireSeconds);
			}
		}
	}

	/** Earth eruption: damages every player inside the circle and launches them upwards. */
	private void erupt(ServerWorld world) {
		float radius = getRadius();
		LivingEntity attacker = getOwner(world);
		DamageSource source = new DamageSource(
			world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(
				damageType != null ? damageType : ERUPTION_DAMAGE_TYPE), this,
			attacker != null ? attacker : this);
		Box area = new Box(getX() - radius, getY() - 0.5D, getZ() - radius,
			getX() + radius, getY() + HIT_HEIGHT, getZ() + radius);
		for (PlayerEntity player : world.getEntitiesByClass(PlayerEntity.class, area,
				EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR)) {
			double dx = player.getX() - getX();
			double dz = player.getZ() - getZ();
			if (dx * dx + dz * dz > radius * radius) {
				continue;
			}
			if (ManaDamage.damage(player, source, damage, ManaDamage.shareOf(attacker))) {
				double resistance = 1.0D - player.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
				if (resistance > 0.0D) {
					Vec3d velocity = player.getVelocity();
					player.setVelocity(velocity.x, Math.max(velocity.y, 0.0D) + ERUPTION_LAUNCH * resistance, velocity.z);
					player.velocityModified = true;
				}
			}
		}
		spawnEruptionEffects(world, radius);
	}

	/** Roots: the {@link ShamanRootEntity} does the hit; the circle adds the burst of earth and the sound. */
	private void spawnRoots(ServerWorld world) {
		float radius = getRadius();
		ShamanRootEntity.emerge(world, this, getOwner(world), damage, radius, damageType);
		BlockState ground = world.getBlockState(BlockPos.ofFloored(getX(), getY() - 0.01D, getZ()));
		if (ground.isAir()) {
			ground = Blocks.DIRT.getDefaultState();
		}
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), getX(), getY() + 0.1D, getZ(),
			30, radius * 0.5D, 0.1D, radius * 0.5D, 0.2D);
		world.spawnParticles(MINT_DUST, getX(), getY() + 0.6D, getZ(), 20, radius * 0.5D, 0.5D, radius * 0.5D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE,
			1.2F, 0.6F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_EVOKER_FANGS_ATTACK, SoundCategory.HOSTILE,
			1.0F, 0.7F);
	}

	private void spawnEruptionEffects(ServerWorld world, float radius) {
		BlockState ground = world.getBlockState(BlockPos.ofFloored(getX(), getY() - 0.01D, getZ()));
		if (ground.isAir()) {
			ground = Blocks.DIRT.getDefaultState();
		}
		BlockStateParticleEffect debris = new BlockStateParticleEffect(ParticleTypes.BLOCK, ground);
		// Debris thrown upwards from the whole circle (count 0 = the deltas are the velocity).
		for (int i = 0; i < 70; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0D;
			double r = Math.sqrt(random.nextDouble()) * radius;
			double x = getX() + Math.cos(angle) * r;
			double z = getZ() + Math.sin(angle) * r;
			world.spawnParticles(debris, x, getY() + 0.1D, z, 0,
				(random.nextDouble() - 0.5D) * 0.3D, 1.0D, (random.nextDouble() - 0.5D) * 0.3D,
				0.6D + random.nextDouble() * 0.5D);
		}
		// Mint column of magic and dust.
		for (int i = 0; i < 6; i++) {
			world.spawnParticles(MINT_DUST, getX(), getY() + 0.4D + i * 0.5D, getZ(), 12,
				radius * 0.45D, 0.2D, radius * 0.45D, 0.0D);
		}
		for (int i = 0; i < 16; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0D;
			double r = random.nextDouble() * radius;
			world.spawnParticles(ParticleTypes.CLOUD, getX() + Math.cos(angle) * r, getY() + 0.2D,
				getZ() + Math.sin(angle) * r, 0, 0.0D, 1.0D, 0.0D, 0.15D + random.nextDouble() * 0.15D);
		}
		world.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.5D, getZ(), 3,
			radius * 0.4D, 0.3D, radius * 0.4D, 0.0D);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE,
			1.0F, 0.6F);
		world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR,
			SoundCategory.HOSTILE, 0.8F, 0.5F);
	}

	private LivingEntity getOwner(ServerWorld world) {
		if ((owner == null || owner.isRemoved()) && ownerUuid != null
				&& world.getEntity(ownerUuid) instanceof LivingEntity living) {
			owner = living;
		}
		return owner;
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
}
