package gabriel.dgm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import gabriel.dgm.items.gear.stats.ModAttributes;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Adds the mod's own player attributes (health regeneration per second; from fase 26b, the damage penalty against
 * dungeon mobs; from fase 28, the ranged damage of the mod's bows; from fase 29, the spell power of its staffs) to the
 * default attributes of the player.
 * Fabric 1.20.1 has no API to add an attribute to a vanilla entity type without replacing its whole attribute set,
 * so this is the minimal, append-only way (the same Zenith Attributes and Puffish Attributes use). It overwrites
 * nothing: it only adds attributes to the builder vanilla returns.
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerAttributesMixin {
	@Inject(method = "createPlayerAttributes", at = @At("RETURN"))
	private static void dungeonmanager$addAttributes(CallbackInfoReturnable<DefaultAttributeContainer.Builder> cir) {
		cir.getReturnValue().add(ModAttributes.HEALTH_REGEN).add(ModAttributes.DUNGEON_DAMAGE_PENALTY)
			.add(ModAttributes.RANGED_DAMAGE).add(ModAttributes.MAGIC_DAMAGE);
	}
}
