package gabriel.dgm.client.gear;

import java.util.function.Consumer;

import org.jetbrains.annotations.NotNull;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.items.gear.armor.DungeonArmorItem;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.animatable.client.RenderProvider;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Worn dungeon armor, drawn by GeckoLib: geo/item/armor/&lt;material&gt;.geo.json,
 * textures/item/armor/&lt;material&gt;.png (+ _glowmask for the mana) and animations/item/armor/&lt;material&gt;.animation.json.
 * One model per set (all four pieces); GeckoLib shows only the bones of the equipped slot.
 */
public class DungeonArmorRenderer extends GeoArmorRenderer<DungeonArmorItem> {
	public DungeonArmorRenderer(String material) {
		super(new DefaultedItemGeoModel<>(new Identifier(DungeonManager.MOD_ID, "armor/" + material)));
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	/** Registers the client side of {@link DungeonArmorItem}: a render provider per piece. */
	public static void register() {
		DungeonArmorItem.RENDERER_FACTORY = DungeonArmorRenderer::provide;
	}

	private static void provide(DungeonArmorItem item, Consumer<Object> consumer) {
		String material = item.getDungeonMaterial().name();
		consumer.accept(new RenderProvider() {
			private GeoArmorRenderer<?> renderer;

			@Override
			public @NotNull BipedEntityModel<LivingEntity> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
					EquipmentSlot slot, BipedEntityModel<LivingEntity> original) {
				if (renderer == null) {
					renderer = new DungeonArmorRenderer(material);
				}
				renderer.prepForRender(entity, stack, slot, original);
				return renderer;
			}
		});
	}
}
