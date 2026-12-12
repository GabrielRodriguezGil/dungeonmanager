package gabriel.dgm.client.gear;

import java.util.function.Consumer;
import java.util.function.Function;

import gabriel.dgm.items.gear.GearItems;
import gabriel.dgm.items.gear.weapons.DungeonBowItem;
import gabriel.dgm.items.gear.weapons.DungeonShieldItem;
import gabriel.dgm.items.gear.weapons.DungeonStaffItem;
import gabriel.dgm.items.gear.weapons.DungeonWeaponItem;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.object.builder.v1.client.model.FabricModelPredicateProviderRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.BuiltinModelItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.animatable.client.RenderProvider;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * A dungeon weapon (fase 26). In the hands it is the GeckoLib model ({@code geo/item/<id>.geo.json}, texture with
 * {@code _glowmask} and {@code animations/item/<id>.animation.json}); in the inventory, on the ground and in item
 * frames it is the 32×32 pixel-art icon ({@code models/item/<id>_icon.json}), as every other item of the mod.
 * <p>
 * The item model ({@code models/item/<id>.json}) is {@code builtin/entity} with identity transforms for the GUI,
 * ground and frame, so the icon model applies its own ({@code item/generated}) transforms.
 * <p>
 * Generic so that the bows (fase 28, {@link DungeonBowRenderer}), the staffs (fase 29) and the shields (fase 39) share
 * the icon and the registration.
 */
public class DungeonWeaponRenderer<T extends Item & GeoAnimatable> extends GeoItemRenderer<T> {
	private final Identifier iconModel;

	public DungeonWeaponRenderer(Identifier itemId) {
		super(new DefaultedItemGeoModel<>(itemId));
		this.iconModel = iconModel(itemId);
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	private static Identifier iconModel(Identifier itemId) {
		return new Identifier(itemId.getNamespace(), "item/" + itemId.getPath() + "_icon");
	}

	@Override
	public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
			VertexConsumerProvider vertexConsumers, int light, int overlay) {
		if (mode == ModelTransformationMode.GUI || mode == ModelTransformationMode.GROUND
				|| mode == ModelTransformationMode.FIXED) {
			MinecraftClient client = MinecraftClient.getInstance();
			BakedModel icon = client.getBakedModelManager().getModel(iconModel);
			if (icon != null && icon != client.getBakedModelManager().getMissingModel()) {
				matrices.push();
				// The item renderer already moved by -0.5 for the builtin model; renderItem does it again.
				matrices.translate(0.5F, 0.5F, 0.5F);
				client.getItemRenderer().renderItem(stack, mode, false, matrices, vertexConsumers, light, overlay, icon);
				matrices.pop();
				return;
			}
		}
		super.render(stack, mode, matrices, vertexConsumers, light, overlay);
	}

	/** Registers the client side of {@link DungeonWeaponItem}: the icon models and a render provider per weapon. */
	public static void register() {
		ModelLoadingPlugin.register(context -> {
			for (Item item : GearItems.all()) {
				if (item instanceof DungeonWeaponItem || item instanceof DungeonBowItem
						|| item instanceof DungeonStaffItem || item instanceof DungeonShieldItem) {
					context.addModels(iconModel(Registries.ITEM.getId(item)));
				}
			}
		});
		DungeonWeaponItem.RENDERER_FACTORY = (item, consumer) -> provide(item, consumer,
			id -> new DungeonWeaponRenderer<DungeonWeaponItem>(id));
		DungeonBowItem.RENDERER_FACTORY = (item, consumer) -> provide(item, consumer, DungeonBowRenderer::new);
		DungeonStaffItem.RENDERER_FACTORY = (item, consumer) -> provide(item, consumer,
			id -> new DungeonWeaponRenderer<DungeonStaffItem>(id));
		DungeonShieldItem.RENDERER_FACTORY = (item, consumer) -> provide(item, consumer,
			id -> new DungeonWeaponRenderer<DungeonShieldItem>(id));
		// The vanilla "blocking" predicate only exists for the vanilla shield: the shields of the mod switch to their
		// _blocking item model (other hand transforms) while raised, as the vanilla one does (fase 39).
		for (Item item : GearItems.all()) {
			if (item instanceof DungeonShieldItem) {
				FabricModelPredicateProviderRegistry.register(item, new Identifier("blocking"),
					(stack, world, entity, seed) -> entity != null && entity.isUsingItem()
						&& entity.getActiveItem() == stack ? 1.0F : 0.0F);
			}
		}
	}

	private static void provide(Item item, Consumer<Object> consumer,
			Function<Identifier, BuiltinModelItemRenderer> factory) {
		Identifier id = Registries.ITEM.getId(item);
		consumer.accept(new RenderProvider() {
			private BuiltinModelItemRenderer renderer;

			@Override
			public BuiltinModelItemRenderer getCustomRenderer() {
				if (renderer == null) {
					renderer = factory.apply(id);
				}
				return renderer;
			}
		});
	}
}
