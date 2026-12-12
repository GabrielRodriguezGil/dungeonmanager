package gabriel.dgm.items.gear;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.items.gear.stats.GearStats;
import gabriel.dgm.items.gear.weapons.DungeonShieldItem;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;

/**
 * Durability of the dungeon gear (fase 25d), measured in hits and kept by the mod, not by vanilla: the pieces are not
 * damageable for vanilla ({@code maxDamage} 0), so Mending, Unbreaking, the vanilla anvil and the repair mods of the
 * modpack cannot touch it. The maximum comes from the JSON ({@link GearStats#durability}); the stack keeps the wear
 * ({@link GearData#getWear}). Only the mana anvil repairs it.
 * <p>
 * Every hit a player really takes from an attacker wears each worn piece by 1, whatever its damage (the vanilla
 * rule, damage / 4 per piece, would break a piece in a few hits with the level multipliers of Prominence). A hit
 * counts when {@link #onAllowDamage} saw it (attacker, not blocked by a shield) and, by the end of the tick, the
 * player's {@code timeUntilRegen} went up, which vanilla only does when a new hit lands. Hits swallowed by the
 * invulnerability window or cancelled by other mods therefore do not wear the gear. Falls, fire or hunger have no
 * attacker and do not count.
 * <p>
 * Weapons (fase 26) wear by 1 per hit dealt instead ({@link #onWeaponHit}); the dungeon shield (fase 39) by 1 per
 * hit it blocks ({@link #onShieldBlock}).
 * <p>
 * Below {@link #LOW_FRACTION} the player gets a warning once (until repaired); at 0 the piece breaks and is gone,
 * with its upgrade level.
 */
public final class GearDurability {
	/** Under this fraction left the piece warns its wearer. */
	public static final double LOW_FRACTION = 0.10D;
	private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET};

	/** Players hit this tick by something that may wear their armor (decided at the end of the tick). */
	private static final Set<UUID> pendingHits = new HashSet<>();
	/** {@code timeUntilRegen} of each player at the end of the previous tick. */
	private static final Map<UUID, Integer> lastRegenTimer = new HashMap<>();
	/** Server tick of each player's last weapon wear: at most 1 per tick, even if one swing hits several targets. */
	private static final Map<UUID, Integer> lastWeaponWear = new HashMap<>();
	/** Server tick of each player's last shield wear (fase 39): at most 1 per tick. */
	private static final Map<UUID, Integer> lastShieldWear = new HashMap<>();

	private GearDurability() {
	}

	// ------------------------------------------------------------------------------------------------ values
	/** Hits the piece takes before breaking, or 0 if it does not wear out (no data or no durability). */
	public static int max(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0;
		}
		GearStats gear = GearRegistry.stats(stack.getItem());
		return gear == null ? 0 : gear.durability();
	}

	public static boolean hasDurability(ItemStack stack) {
		return max(stack) > 0;
	}

	/** Hits left (the full maximum for a new piece). */
	public static int remaining(ItemStack stack) {
		int max = max(stack);
		return Math.max(0, max - Math.min(max, GearData.getWear(stack)));
	}

	/** Fraction left, 0..1 (1 when the piece does not wear out). */
	public static double fraction(ItemStack stack) {
		int max = max(stack);
		return max <= 0 ? 1.0D : (double) remaining(stack) / max;
	}

	/** Fraction worn, 0..1 (what a repair has to put back). */
	public static double wornFraction(ItemStack stack) {
		return 1.0D - fraction(stack);
	}

	public static boolean isWorn(ItemStack stack) {
		return hasDurability(stack) && remaining(stack) < max(stack);
	}

	/** Colour of the durability: green, yellow under half, red under {@link #LOW_FRACTION}. */
	public static Formatting color(ItemStack stack) {
		double left = fraction(stack);
		return left < LOW_FRACTION ? Formatting.RED : left < 0.5D ? Formatting.YELLOW : Formatting.GREEN;
	}

	/** Width of the item bar, 0..13, as vanilla. */
	public static int barStep(ItemStack stack) {
		return (int) Math.round(13.0D * fraction(stack));
	}

	/** Colour of the item bar, green to red, as vanilla. */
	public static int barColor(ItemStack stack) {
		float f = (float) fraction(stack);
		return MathHelper.hsvToRgb(f / 3.0F, 1.0F, 1.0F);
	}

	/** Hits a failed upgrade takes from the piece (fase 33): {@code percent} % of its maximum, rounded up; 0 without durability. */
	public static int upgradeLoss(ItemStack stack, double percent) {
		int max = max(stack);
		return max <= 0 || percent <= 0.0D ? 0 : (int) Math.ceil(max * percent / 100.0D - 1.0E-9D);
	}

	/** Whether the piece keeps at least 1 hit after losing {@link #upgradeLoss}: a failed upgrade never breaks it. */
	public static boolean canLoseOnUpgrade(ItemStack stack, double percent) {
		int loss = upgradeLoss(stack, percent);
		return loss <= 0 || remaining(stack) > loss;
	}

	/** Takes the loss of a failed upgrade, leaving at least 1 hit (never breaks the piece). */
	public static void loseOnUpgrade(ItemStack stack, double percent) {
		int loss = upgradeLoss(stack, percent);
		if (loss > 0) {
			GearData.setWear(stack, Math.min(max(stack) - 1, GearData.getWear(stack) + loss));
		}
	}

	/** Full again (the mana anvil). */
	public static void repair(ItemStack stack) {
		GearData.setWear(stack, 0);
	}

	// ------------------------------------------------------------------------------------------------ wearing
	/**
	 * Wears the piece in this slot by {@code amount} hits: warns its wearer when it drops under {@link #LOW_FRACTION}
	 * and destroys it at 0 (vanilla break sound and particles). Does nothing to items without durability.
	 */
	public static void wear(ServerPlayerEntity player, EquipmentSlot slot, ItemStack stack, int amount) {
		int max = max(stack);
		if (max <= 0 || amount <= 0) {
			return;
		}
		double before = fraction(stack);
		int wear = Math.min(max, GearData.getWear(stack) + amount);
		if (wear >= max) {
			Text name = stack.getName();
			player.sendEquipmentBreakStatus(slot);
			stack.decrement(1);
			player.sendMessage(Text.translatable("gear.dungeonmanager.durability_broken", name)
				.formatted(Formatting.RED), true);
			return;
		}
		GearData.setWear(stack, wear);
		if (before >= LOW_FRACTION && fraction(stack) < LOW_FRACTION) {
			player.sendMessage(Text.translatable("gear.dungeonmanager.durability_low", stack.getName())
				.formatted(Formatting.GOLD), true);
			player.playSound(SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.5F, 0.8F);
		}
	}

	// ------------------------------------------------------------------------------------------------ hits
	/**
	 * A melee hit of a dungeon weapon landed ({@link gabriel.dgm.items.gear.weapons.DungeonWeaponItem#postHit}): wears it by 1, once per tick at most
	 * (Better Combat calls the attack once per target of the same swing). Only the stack in the main hand wears.
	 */
	public static void onWeaponHit(ServerPlayerEntity player, ItemStack stack) {
		if (player.getMainHandStack() != stack || !hasDurability(stack)) {
			return;
		}
		int tick = player.getServer() == null ? 0 : player.getServer().getTicks();
		Integer previous = lastWeaponWear.put(player.getUuid(), tick);
		if (previous != null && previous == tick) {
			return;
		}
		wear(player, EquipmentSlot.MAINHAND, stack, 1);
	}

	/**
	 * A ranged weapon of the mod shot one arrow ({@link gabriel.dgm.items.gear.weapons.DungeonBowItem#onStoppedUsing}, fase 28) or a staff cast one
	 * spell ({@link gabriel.dgm.items.gear.weapons.DungeonStaffItem#use}, fase 29): wears it by 1. The
	 * bow wears whether the arrow hits or not, and in either hand.
	 */
	public static void onRangedShot(ServerPlayerEntity player, ItemStack stack) {
		if (!hasDurability(stack)) {
			return;
		}
		EquipmentSlot slot = player.getOffHandStack() == stack ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
		wear(player, slot, stack, 1);
	}

	/**
	 * {@code ServerLivingEntityEvents.ALLOW_DAMAGE}: notes a hit that may wear the armor, or wears the dungeon shield
	 * that blocks it (fase 39). Never cancels it.
	 */
	public static boolean onAllowDamage(LivingEntity entity, DamageSource source, float amount) {
		if (entity instanceof ServerPlayerEntity player && amount > 0.0F) {
			if (player.blockedByShield(source)) {
				onShieldBlock(player);
			} else if (source.getAttacker() != null) {
				pendingHits.add(player.getUuid());
			}
		}
		return true;
	}

	/**
	 * A hit stopped by the shield the player is raising: a dungeon shield ({@link DungeonShieldItem}) wears by 1, at
	 * most once per tick (a volley of arrows counts once). Vanilla never damages it: it only wears the vanilla shield.
	 */
	private static void onShieldBlock(ServerPlayerEntity player) {
		ItemStack stack = player.getActiveItem();
		if (!(stack.getItem() instanceof DungeonShieldItem) || !hasDurability(stack)) {
			return;
		}
		int tick = player.getServer() == null ? 0 : player.getServer().getTicks();
		Integer previous = lastShieldWear.put(player.getUuid(), tick);
		if (previous != null && previous == tick) {
			return;
		}
		EquipmentSlot slot = player.getActiveHand() == Hand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
		wear(player, slot, stack, 1);
	}

	/** End of the server tick: wears the armor of every player whose noted hit really landed. */
	public static void onServerTick(MinecraftServer server) {
		Set<UUID> online = new HashSet<>();
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			UUID uuid = player.getUuid();
			online.add(uuid);
			int timer = player.timeUntilRegen;
			Integer previous = lastRegenTimer.put(uuid, timer);
			if (pendingHits.contains(uuid) && previous != null && timer > previous && player.isAlive()) {
				wearArmor(player);
			}
		}
		pendingHits.clear();
		if (server.getTicks() % 200 == 0) {
			lastRegenTimer.keySet().retainAll(online);
			lastWeaponWear.keySet().retainAll(online);
			lastShieldWear.keySet().retainAll(online);
		}
	}

	private static void wearArmor(ServerPlayerEntity player) {
		for (EquipmentSlot slot : ARMOR_SLOTS) {
			ItemStack stack = player.getEquippedStack(slot);
			if (hasDurability(stack)) {
				wear(player, slot, stack, 1);
			}
		}
	}
}
