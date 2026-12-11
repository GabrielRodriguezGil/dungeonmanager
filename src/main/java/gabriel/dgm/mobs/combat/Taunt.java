package gabriel.dgm.mobs.combat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.weapons.DungeonShieldItem;
import gabriel.dgm.mobs.DungeonMobEntity;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

/**
 * Taunt of the tank (fase 39). With a dungeon shield ({@link DungeonShieldItem}) in the off hand, the player presses
 * the taunt key (client, no key by default): every mob of the mod ({@link DungeonMobEntity}, never vanilla nor other
 * mods' mobs) within {@link #RADIUS} blocks targets that player for {@link #DURATION_TICKS} ticks
 * ({@link DungeonMobEntity#taunt}). Since only the target changes, the basic attacks (melee, arrows, bolts…) and
 * whatever a mob casts at its target go to the tank; area abilities still hit everyone.
 * <p>
 * The server is the authority: it checks the player (alive, not a spectator), the shield and the cooldown
 * ({@link #COOLDOWN_TICKS}, kept here per player, not on the item: an item cooldown would also stop the shield from
 * blocking). The cooldown is sent back to the client for the HUD icon ({@link #COOLDOWN}). Nothing is saved.
 */
public final class Taunt {
	/** Client → server: the taunt key was pressed (empty packet). */
	public static final Identifier USE = new Identifier(DungeonManager.MOD_ID, "taunt");
	/** Server → client: ticks until the taunt is ready again (var int). */
	public static final Identifier COOLDOWN = new Identifier(DungeonManager.MOD_ID, "taunt_cooldown");
	/** How long a mob stays taunted: 10 s. */
	public static final int DURATION_TICKS = 200;
	/** Time between two taunts: 7 s, so a tank that taunts again in time keeps the mobs for good. */
	public static final int COOLDOWN_TICKS = 140;
	/** Reach of the taunt, in blocks from the player. */
	public static final double RADIUS = 8.0D;

	/** Server tick at which each player can taunt again. */
	private static final Map<UUID, Integer> readyAt = new HashMap<>();

	private Taunt() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(USE, (server, player, handler, buf, responseSender) ->
			server.execute(() -> tryTaunt(player)));
	}

	/** Whether a taunt by this player still holds: alive, in play (not spectator nor creative). */
	public static boolean canHoldTaunt(PlayerEntity player) {
		return player.isAlive() && !player.isSpectator() && !player.isCreative();
	}

	/** The taunt key was pressed: validates everything and, if it can, taunts the mobs around the player. */
	public static void tryTaunt(ServerPlayerEntity player) {
		MinecraftServer server = player.getServer();
		if (server == null || !player.isAlive() || player.isSpectator()) {
			return;
		}
		if (!(player.getOffHandStack().getItem() instanceof DungeonShieldItem)) {
			player.sendMessage(Text.translatable("message.dungeonmanager.taunt.no_shield").formatted(Formatting.RED), true);
			return;
		}
		int now = server.getTicks();
		int left = readyAt.getOrDefault(player.getUuid(), 0) - now;
		if (left > 0) {
			player.sendMessage(Text.translatable("message.dungeonmanager.taunt.cooldown",
				String.format(java.util.Locale.ROOT, "%.1f", left / 20.0D)).formatted(Formatting.GOLD), true);
			sendCooldown(player, left);
			return;
		}
		ServerWorld world = player.getServerWorld();
		Box area = player.getBoundingBox().expand(RADIUS);
		double radiusSq = RADIUS * RADIUS;
		List<DungeonMobEntity> mobs = world.getEntitiesByClass(DungeonMobEntity.class, area,
			mob -> mob.isAlive() && mob.squaredDistanceTo(player) <= radiusSq);
		for (DungeonMobEntity mob : mobs) {
			mob.taunt(player, DURATION_TICKS);
			world.spawnParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getBodyY(1.0D) + 0.4D, mob.getZ(), 3,
				0.3D, 0.2D, 0.3D, 0.0D);
		}
		readyAt.put(player.getUuid(), now + COOLDOWN_TICKS);
		sendCooldown(player, COOLDOWN_TICKS);
		effects(world, player);
		if (mobs.isEmpty()) {
			player.sendMessage(Text.translatable("message.dungeonmanager.taunt.none").formatted(Formatting.GRAY), true);
		}
	}

	/** A shield bash and a roar, and a ring of sparks on the edge of the area so the tank sees its reach. */
	private static void effects(ServerWorld world, ServerPlayerEntity player) {
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_SHIELD_BLOCK,
			SoundCategory.PLAYERS, 1.2F, 0.6F);
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_RAVAGER_ROAR,
			SoundCategory.PLAYERS, 0.7F, 1.4F);
		world.spawnParticles(ParticleTypes.SWEEP_ATTACK, player.getX(), player.getBodyY(0.5D), player.getZ(), 1,
			0.0D, 0.0D, 0.0D, 0.0D);
		int points = 64;
		for (int i = 0; i < points; i++) {
			double angle = Math.PI * 2.0D * i / points;
			double x = player.getX() + Math.cos(angle) * RADIUS;
			double z = player.getZ() + Math.sin(angle) * RADIUS;
			world.spawnParticles(ParticleTypes.CRIT, x, player.getY() + 0.2D, z, 1, 0.0D, 0.05D, 0.0D, 0.0D);
		}
	}

	private static void sendCooldown(ServerPlayerEntity player, int ticks) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeVarInt(Math.max(0, ticks));
		ServerPlayNetworking.send(player, COOLDOWN, buf);
	}

	/** End of the server tick: forgets cooldowns that are over (every 10 s). */
	public static void onServerTick(MinecraftServer server) {
		if (server.getTicks() % 200 == 0) {
			int now = server.getTicks();
			readyAt.values().removeIf(tick -> tick <= now);
		}
	}
}
