package gabriel.dgm.items.gear.stats;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Server side, every tick: heals every living player by {@link ModAttributes#HEALTH_REGEN} / 20 (so the attribute
 * is health per second). Once per second it also adds or removes the full-set bonuses ({@link GearSet}) as temporary
 * attribute modifiers (not saved; recomputed after a relog).
 */
public final class HealthRegenHandler {
	private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET};

	private HealthRegenHandler() {
	}

	public static void onServerTick(MinecraftServer server) {
		boolean checkSets = server.getTicks() % 20 == 0;
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			if (checkSets) {
				updateSetBonuses(player);
			}
			if (!player.isAlive() || player.getHealth() >= player.getMaxHealth()) {
				continue;
			}
			EntityAttributeInstance regen = player.getAttributeInstance(ModAttributes.HEALTH_REGEN);
			double perSecond = regen == null ? 0.0D : regen.getValue();
			if (perSecond > 0.0D) {
				player.heal((float) (perSecond / 20.0D));
			}
		}
	}

	private static void updateSetBonuses(ServerPlayerEntity player) {
		for (GearSet set : GearRegistry.sets()) {
			boolean complete = wearsAll(player, set);
			UUID uuid = bonusUuid(set.id());
			for (Map.Entry<String, Double> bonus : set.bonus().entrySet()) {
				EntityAttribute attribute = GearStats.attribute(bonus.getKey());
				EntityAttributeInstance instance = attribute == null ? null : player.getAttributeInstance(attribute);
				if (instance == null) {
					continue;
				}
				EntityAttributeModifier current = instance.getModifier(uuid);
				if (complete) {
					if (current == null || current.getValue() != bonus.getValue()) {
						instance.removeModifier(uuid);
						instance.addTemporaryModifier(new EntityAttributeModifier(uuid, "Dungeon gear set " + set.id(),
							bonus.getValue(), GearStats.operation(bonus.getKey())));
					}
				} else if (current != null) {
					instance.removeModifier(uuid);
				}
			}
		}
	}

	private static boolean wearsAll(ServerPlayerEntity player, GearSet set) {
		int worn = 0;
		for (EquipmentSlot slot : ARMOR_SLOTS) {
			ItemStack stack = player.getEquippedStack(slot);
			if (!stack.isEmpty() && set.pieces().contains(Registries.ITEM.getId(stack.getItem()))) {
				worn++;
			}
		}
		return worn >= set.pieces().size();
	}

	private static UUID bonusUuid(Identifier setId) {
		return UUID.nameUUIDFromBytes(("dungeonmanager:gear_set/" + setId).getBytes(StandardCharsets.UTF_8));
	}
}
