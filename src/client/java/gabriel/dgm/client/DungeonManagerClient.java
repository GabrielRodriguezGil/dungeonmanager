package gabriel.dgm.client;

import org.lwjgl.glfw.GLFW;

import gabriel.dgm.blocks.AnvilCosts;
import gabriel.dgm.blocks.ModBlocks;
import gabriel.dgm.blocks.farm.FarmBlocks;
import gabriel.dgm.client.mobs.livestock.LivestockRenderer;
import gabriel.dgm.client.gear.DungeonArmorRenderer;
import gabriel.dgm.client.gear.DungeonWeaponRenderer;
import gabriel.dgm.client.gear.ManaOrbRenderer;
import gabriel.dgm.client.gear.TauntClient;
import gabriel.dgm.client.mobs.combat.TauntMarkRenderer;
import gabriel.dgm.client.mobs.chitine.ChitineDaggerRenderer;
import gabriel.dgm.client.mobs.chitine.ChitineRenderer;
import gabriel.dgm.client.mobs.goblin.GoblinRenderer;
import gabriel.dgm.client.mobs.goblin.archer.GoblinArcherRenderer;
import gabriel.dgm.client.mobs.goblin.archer.GoblinArrowRenderer;
import gabriel.dgm.client.mobs.goblin.berserker.BerserkerAxeRenderer;
import gabriel.dgm.client.mobs.goblin.berserker.GoblinBerserkerRenderer;
import gabriel.dgm.client.mobs.goblin.crossbowman.GoblinBoltRenderer;
import gabriel.dgm.client.mobs.goblin.crossbowman.GoblinCrossbowmanRenderer;
import gabriel.dgm.client.mobs.goblin.devourer.CrystalPillarRenderer;
import gabriel.dgm.client.mobs.goblin.devourer.DevourerCrystalRenderer;
import gabriel.dgm.client.mobs.goblin.devourer.GoblinDevourerRenderer;
import gabriel.dgm.client.mobs.goblin.devourer.WanderingSkullRenderer;
import gabriel.dgm.client.mobs.goblin.greatgoblin.GreatGoblinRenderer;
import gabriel.dgm.client.mobs.goblin.greatminer.GreatGoblinMinerRenderer;
import gabriel.dgm.client.mobs.goblin.miner.GoblinMinerRenderer;
import gabriel.dgm.client.mobs.goblin.pyromancer.GoblinPyromancerRenderer;
import gabriel.dgm.client.mobs.goblin.pyromancer.PyromancerFireballRenderer;
import gabriel.dgm.client.mobs.goblin.shaman.GoblinShamanRenderer;
import gabriel.dgm.client.mobs.goblin.shaman.ShamanCircleRenderer;
import gabriel.dgm.client.mobs.goblin.shaman.ShamanRootRenderer;
import gabriel.dgm.client.mobs.goblin.wolfrider.GoblinWolfRiderRenderer;
import gabriel.dgm.client.mobs.luminar.acolyte.LightBoltRenderer;
import gabriel.dgm.client.mobs.luminar.acolyte.LuminarAcolyteRenderer;
import gabriel.dgm.items.gear.stats.GearRegistry;
import gabriel.dgm.mobs.ModMobs;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

public class DungeonManagerClient implements ClientModInitializer {
	private static KeyBinding dungeonScreenKey;

	@Override
	public void onInitializeClient() {
		DungeonClientNetworking.registerReceivers();
		gabriel.dgm.client.village.VillageClient.init();
		SpawnHighlightRenderer.register();
		EntityRendererRegistry.register(ModMobs.GOBLIN, GoblinRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_ARCHER, GoblinArcherRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_ARROW, GoblinArrowRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_CROSSBOWMAN, GoblinCrossbowmanRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_BOLT, GoblinBoltRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_PYROMANCER, GoblinPyromancerRenderer::new);
		EntityRendererRegistry.register(ModMobs.PYROMANCER_FIREBALL, PyromancerFireballRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_WOLF_RIDER, GoblinWolfRiderRenderer::new);
		EntityRendererRegistry.register(ModMobs.GREAT_GOBLIN, GreatGoblinRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_BERSERKER, GoblinBerserkerRenderer::new);
		EntityRendererRegistry.register(ModMobs.BERSERKER_AXE, BerserkerAxeRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_DEVOURER, GoblinDevourerRenderer::new);
		EntityRendererRegistry.register(ModMobs.WANDERING_SKULL, WanderingSkullRenderer::new);
		EntityRendererRegistry.register(ModMobs.CRYSTAL_PILLAR, CrystalPillarRenderer::new);
		EntityRendererRegistry.register(ModMobs.DEVOURER_CRYSTAL, DevourerCrystalRenderer::new);
		EntityRendererRegistry.register(ModMobs.DEVOURER_HOOK, DevourerCrystalRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_MINER, GoblinMinerRenderer::new);
		EntityRendererRegistry.register(ModMobs.GREAT_GOBLIN_MINER, GreatGoblinMinerRenderer::new);
		EntityRendererRegistry.register(ModMobs.GOBLIN_SHAMAN, GoblinShamanRenderer::new);
		EntityRendererRegistry.register(ModMobs.SHAMAN_CIRCLE, ShamanCircleRenderer::new);
		EntityRendererRegistry.register(ModMobs.SHAMAN_ROOT, ShamanRootRenderer::new);
		EntityRendererRegistry.register(ModMobs.CHITINE, ChitineRenderer::new);
		EntityRendererRegistry.register(ModMobs.CHITINE_DAGGER, ChitineDaggerRenderer::new);
		EntityRendererRegistry.register(ModMobs.LUMINAR_ACOLYTE, LuminarAcolyteRenderer::new);
		EntityRendererRegistry.register(ModMobs.LIGHT_BOLT, LightBoltRenderer::new);
		EntityRendererRegistry.register(ModMobs.MANA_ORB, context -> new ManaOrbRenderer(context, "mana_orb"));
		EntityRendererRegistry.register(ModMobs.FROST_ORB, context -> new ManaOrbRenderer(context, "frost_orb"));
		EntityRendererRegistry.register(ModMobs.FIRE_ORB, context -> new ManaOrbRenderer(context, "fire_orb"));
		EntityRendererRegistry.register(ModMobs.SPIRAL_RAM, ctx -> new LivestockRenderer<>(ctx, "spiral_ram", 0.6F, false));
		EntityRendererRegistry.register(ModMobs.HORNED_AUROCHS, ctx -> new LivestockRenderer<>(ctx, "horned_aurochs", 0.8F, true));
		EntityRendererRegistry.register(ModMobs.MOSSMAW, ctx -> new LivestockRenderer<>(ctx, "mossmaw", 0.8F, false));
		EntityRendererRegistry.register(ModMobs.MANA_PEAFOWL, ctx -> new LivestockRenderer<>(ctx, "mana_peafowl", 0.5F, true));
		BlockEntityRendererFactories.register(ModBlocks.HOLOGRAM_CLOCK_ENTITY, HologramClockRenderer::new);
		BlockEntityRendererFactories.register(ModBlocks.MANA_FORGE_ENTITY, ManaForgeRenderer::new);
		HandledScreens.register(ModBlocks.MANA_FORGE_SCREEN, ManaForgeScreen::new);
		BlockEntityRendererFactories.register(ModBlocks.MANA_ANVIL_ENTITY, ManaAnvilRenderer::new);
		HandledScreens.register(ModBlocks.MANA_ANVIL_SCREEN, ManaAnvilScreen::new);
		DungeonArmorRenderer.register();
		DungeonWeaponRenderer.register();
		TauntClient.register();
		TauntMarkRenderer.register();
		ClientPlayNetworking.registerGlobalReceiver(GearRegistry.SYNC, (client, handler, buf, responseSender) -> {
			// Parsed on the network thread (the buffer is released afterwards); the copy is swapped atomically.
			GearRegistry.readSync(buf);
		});
		ClientPlayNetworking.registerGlobalReceiver(AnvilCosts.SYNC, (client, handler, buf, responseSender) ->
			AnvilCosts.readSync(buf));
		// Mana crystals are see-through ice-like crystals; their depleted stumps only need cut-out pixels.
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getTranslucent(),
			ModBlocks.MANA_CRYSTAL_SMALL, ModBlocks.MANA_CRYSTAL_MEDIUM, ModBlocks.MANA_CRYSTAL_LARGE,
			ModBlocks.DUNGEON_PORTAL);
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(),
			ModBlocks.DEPLETED_MANA_CRYSTAL_SMALL, ModBlocks.DEPLETED_MANA_CRYSTAL_MEDIUM,
			ModBlocks.DEPLETED_MANA_CRYSTAL_LARGE);
		// The barbed wire of the spiked barricade has see-through pixels.
		BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.SPIKED_BARRICADE, RenderLayer.getCutout());
		// Cave farm (fase 40): crops, saplings, berry clusters and strands are cut-out sprites; leaves like vanilla.
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(),
			FarmBlocks.BLIND_POTATO_CROP, FarmBlocks.FANGCAP_CROP, FarmBlocks.PALE_WHEAT_CROP, FarmBlocks.LANTERN_VINE_CROP,
			FarmBlocks.OSARIO_SAPLING, FarmBlocks.SOMBRERON_SPORE, FarmBlocks.LLORON_SAPLING, FarmBlocks.BONE_BERRY_POD,
			FarmBlocks.LLORON_VINE);
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutoutMipped(),
			FarmBlocks.OSARIO_LEAVES, FarmBlocks.LLORON_LEAVES);
		dungeonScreenKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			"key.dungeonmanager.open_gui",
			InputUtil.Type.KEYSYM,
			GLFW.GLFW_KEY_UNKNOWN, // unbound by default to avoid clashes in large modpacks; /dungeon opens the GUI

			"category.dungeonmanager"));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (dungeonScreenKey.wasPressed()) {
				if (client.player != null) {
					client.setScreen(new DungeonHubScreen());
				}
			}
		});
	}
}
