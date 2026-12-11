package gabriel.dgm.items.manacore;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.ModItems;
import gabriel.dgm.mobs.DungeonMobEntity;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.context.LootContext;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.function.ConditionalLootFunction;
import net.minecraft.loot.function.LootFunctionType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Loot function {@code dungeonmanager:mana_core_grade}: turns any mana core into the core of the same size whose
 * grade matches the floor where the killed mob spawned ({@code DungeonFloor} in its NBT, see
 * {@link DungeonMobEntity#getDungeonFloor()}). Without an entity, or a mob without a floor, it gives Murky.
 * <p>
 * Used in the entity loot tables, so the size of each mob's core can be changed with a datapack:
 * <pre>{"type": "minecraft:item", "name": "dungeonmanager:mana_core_tiny_murky",
 *  "functions": [{"function": "dungeonmanager:mana_core_grade"}]}</pre>
 */
public class ManaCoreLootFunction extends ConditionalLootFunction {
	public static final LootFunctionType TYPE = Registry.register(
		Registries.LOOT_FUNCTION_TYPE,
		new Identifier(DungeonManager.MOD_ID, "mana_core_grade"),
		new LootFunctionType(new Serializer()));

	protected ManaCoreLootFunction(LootCondition[] conditions) {
		super(conditions);
	}

	@Override
	public LootFunctionType getType() {
		return TYPE;
	}

	@Override
	protected ItemStack process(ItemStack stack, LootContext context) {
		if (!(stack.getItem() instanceof ManaCoreItem core)) {
			return stack;
		}
		Entity entity = context.get(LootContextParameters.THIS_ENTITY);
		int floor = entity instanceof DungeonMobEntity mob ? mob.getDungeonFloor() : 0;
		return new ItemStack(ModItems.manaCore(core.getSize(), ManaCoreGrade.forFloor(floor)), stack.getCount());
	}

	/** Forces the class to load, which registers the function type. */
	public static void register() {
	}

	public static class Serializer extends ConditionalLootFunction.Serializer<ManaCoreLootFunction> {
		@Override
		public ManaCoreLootFunction fromJson(JsonObject json, JsonDeserializationContext context,
				LootCondition[] conditions) {
			return new ManaCoreLootFunction(conditions);
		}
	}
}
