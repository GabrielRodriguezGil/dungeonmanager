package gabriel.dgm.blocks;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;

/**
 * Infusion recipe of the mana forge, from {@code data/<ns>/mana_forge/*.json}:
 * <pre>{"result": "dungeonmanager:tank_t1_helmet", "duration": 100, "coins": 160000,
 *  "ingredients": [{"item": "dungeonmanager:goblin_ear", "count": 40}, ...]}</pre>
 *
 * @param duration ticks the infusion lasts (the animation plays meanwhile)
 * @param coins    coin value charged from the player's inventory when the infusion starts (0 = none; optional)
 */
public record ForgeRecipe(Identifier id, Identifier result, int duration, long coins, List<Ingredient> ingredients) {
	public static final int MAX_INGREDIENTS = 10;
	public static final int MAX_COUNT = 100_000;

	public record Ingredient(Identifier item, int count) {
	}

	public ForgeRecipe {
		ingredients = List.copyOf(ingredients);
	}

	/** How many of this item the recipe needs (0 if it is not an ingredient). */
	public int required(Identifier item) {
		int total = 0;
		for (Ingredient ingredient : ingredients) {
			if (ingredient.item().equals(item)) {
				total += ingredient.count();
			}
		}
		return total;
	}

	public void write(PacketByteBuf buf) {
		buf.writeIdentifier(id);
		buf.writeIdentifier(result);
		buf.writeVarInt(duration);
		buf.writeVarLong(coins);
		buf.writeVarInt(ingredients.size());
		for (Ingredient ingredient : ingredients) {
			buf.writeIdentifier(ingredient.item());
			buf.writeVarInt(ingredient.count());
		}
	}

	public static ForgeRecipe read(PacketByteBuf buf) {
		Identifier id = buf.readIdentifier();
		Identifier result = buf.readIdentifier();
		int duration = buf.readVarInt();
		long coins = Math.max(0L, buf.readVarLong());
		int count = Math.min(buf.readVarInt(), MAX_INGREDIENTS);
		List<Ingredient> ingredients = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			ingredients.add(new Ingredient(buf.readIdentifier(), buf.readVarInt()));
		}
		return new ForgeRecipe(id, result, duration, coins, ingredients);
	}
}
