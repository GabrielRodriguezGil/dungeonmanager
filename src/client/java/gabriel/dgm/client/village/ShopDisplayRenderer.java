package gabriel.dgm.client.village;

import java.util.Map;
import java.util.WeakHashMap;

import gabriel.dgm.village.shop.ShopDisplayBlock;
import gabriel.dgm.village.shop.ShopDisplayBlockEntity;
import gabriel.dgm.village.shop.ShopKind;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;

/**
 * Draws what a shop display has in stock (phase 34c): armour worn by an invisible armour stand on the mannequin,
 * weapons lying across the sword rack, ranged weapons hanging on the wall rack, food and bottles on the shelves.
 */
public class ShopDisplayRenderer implements BlockEntityRenderer<ShopDisplayBlockEntity> {
	private static final Map<ShopDisplayBlockEntity, ArmorStandEntity> STANDS = new WeakHashMap<>();

	public ShopDisplayRenderer(BlockEntityRendererFactory.Context context) {
	}

	@Override
	public void render(ShopDisplayBlockEntity be, float tickDelta, MatrixStack m, VertexConsumerProvider consumers, int light, int overlay) {
		Direction facing = be.getCachedState().contains(ShopDisplayBlock.FACING) ? be.getCachedState().get(ShopDisplayBlock.FACING) : Direction.NORTH;
		float deg = switch (facing) {
			case EAST -> 90.0F;
			case SOUTH -> 180.0F;
			case WEST -> 270.0F;
			default -> 0.0F;
		};
		m.push();
		m.translate(0.5D, 0.0D, 0.5D);
		m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-deg));
		m.translate(-0.5D, 0.0D, -0.5D);
		ShopDisplayBlockEntity.Offer[] offers = be.offers();
		ShopKind kind = be.kind();
		if (kind == ShopKind.MANNEQUIN) {
			renderMannequin(be, offers, tickDelta, m, consumers, light);
		} else {
			for (int i = 0; i < offers.length; i++) {
				if (offers[i].isSet() && offers[i].stock > 0) {
					renderItem(kind, i, offers[i].item, be, m, consumers, light);
				}
			}
		}
		m.pop();
	}

	private void renderMannequin(ShopDisplayBlockEntity be, ShopDisplayBlockEntity.Offer[] offers, float tickDelta, MatrixStack m,
			VertexConsumerProvider consumers, int light) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world == null) {
			return;
		}
		ArmorStandEntity stand = STANDS.computeIfAbsent(be, k -> {
			ArmorStandEntity s = new ArmorStandEntity(client.world, 0.0D, 0.0D, 0.0D);
			s.setInvisible(true);
			return s;
		});
		boolean any = false;
		for (int i = 0; i < 4 && i < offers.length; i++) {
			ItemStack stack = offers[i].isSet() && offers[i].stock > 0 ? offers[i].item : ItemStack.EMPTY;
			stand.equipStack(ShopKind.ARMOR_SLOTS[i], stack);
			any |= !stack.isEmpty();
		}
		if (!any) {
			return;
		}
		// Fields set directly: ArmorStandEntity.setBodyYaw leaves bodyYaw untouched, and lerping prevBodyYaw (180) to
		// bodyYaw (0) with the frame's tickDelta made the armour swing round.
		stand.setYaw(180.0F);
		stand.prevYaw = 180.0F;
		stand.bodyYaw = 180.0F;
		stand.prevBodyYaw = 180.0F;
		stand.headYaw = 180.0F;
		stand.prevHeadYaw = 180.0F;
		stand.setPitch(0.0F);
		stand.prevPitch = 0.0F;
		m.push();
		m.translate(0.5D, 0.125D, 0.5D);
		client.getEntityRenderDispatcher().render(stand, 0.0D, 0.0D, 0.0D, 0.0F, tickDelta, m, consumers, light);
		m.pop();
	}

	private void renderItem(ShopKind kind, int i, ItemStack stack, ShopDisplayBlockEntity be, MatrixStack m, VertexConsumerProvider consumers, int light) {
		m.push();
		switch (kind) {
			case SWORD_RACK -> {
				m.translate(0.5D, (4.0D + i * 4.5D) / 16.0D, 0.5D);
				m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-45.0F));
				m.scale(0.75F, 0.75F, 0.75F);
			}
			case WALL_RACK -> {
				m.translate((3.0D + i * 5.0D) / 16.0D, 0.5D, 13.0D / 16.0D);
				m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45.0F));
				m.scale(0.6F, 0.6F, 0.6F);
			}
			default -> {
				int col = i % 3;
				int row = i / 3;
				m.translate((3.0D + col * 5.0D) / 16.0D, (13.5D - row * 5.0D) / 16.0D, 9.0D / 16.0D);
				m.scale(0.32F, 0.32F, 0.32F);
			}
		}
		m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));
		MinecraftClient.getInstance().getItemRenderer().renderItem(stack, ModelTransformationMode.FIXED, light, OverlayTexture.DEFAULT_UV,
			m, consumers, be.getWorld(), (int) be.getPos().asLong() + i);
		m.pop();
	}
}
