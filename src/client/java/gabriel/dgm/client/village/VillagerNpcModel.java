package gabriel.dgm.client.village;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.village.npc.NpcDesigns;
import gabriel.dgm.village.npc.VillagerNpcEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * Model of the village NPCs: the base model and the texture come from the design (geo/entity/npc/&lt;model&gt;,
 * textures/entity/npc/&lt;design&gt;), the animations are shared. Accessory bones the design does not list are hidden.
 */
public class VillagerNpcModel extends GeoModel<VillagerNpcEntity> {
	private static final Identifier ANIMATIONS = new Identifier(DungeonManager.MOD_ID, "animations/entity/npc/villager.animation.json");
	private static final Identifier FALLBACK_TEXTURE = new Identifier(DungeonManager.MOD_ID, "textures/entity/npc/peasant_m_01.png");
	private final Map<String, Identifier> models = new HashMap<>();
	private final Map<String, Identifier> textures = new HashMap<>();

	private static NpcDesigns.Design design(VillagerNpcEntity npc) {
		NpcDesigns.Design d = NpcDesigns.get(npc.getDesign());
		return d != null ? d : NpcDesigns.get("peasant_m_01");
	}

	@Override
	public Identifier getModelResource(VillagerNpcEntity npc) {
		NpcDesigns.Design d = design(npc);
		String model = d == null ? "male" : d.model;
		return models.computeIfAbsent(model, m -> new Identifier(DungeonManager.MOD_ID, "geo/entity/npc/" + m + ".geo.json"));
	}

	@Override
	public Identifier getTextureResource(VillagerNpcEntity npc) {
		NpcDesigns.Design d = design(npc);
		if (d == null) {
			return FALLBACK_TEXTURE;
		}
		return textures.computeIfAbsent(d.id, id -> new Identifier(DungeonManager.MOD_ID, "textures/entity/npc/" + id + ".png"));
	}

	@Override
	public Identifier getAnimationResource(VillagerNpcEntity npc) {
		return ANIMATIONS;
	}

	@Override
	public void setCustomAnimations(VillagerNpcEntity npc, long instanceId, AnimationState<VillagerNpcEntity> state) {
		NpcDesigns.Design d = design(npc);
		if (d != null) {
			List<String> accessories = NpcDesigns.accessories(d.model);
			for (String name : accessories) {
				CoreGeoBone bone = getAnimationProcessor().getBone(name);
				if (bone != null) {
					bone.setHidden(!d.accessories.contains(name));
				}
			}
		}
		CoreGeoBone head = getAnimationProcessor().getBone("head");
		if (head != null && npc.getAnim() != VillagerNpcEntity.ANIM_PRAY && !npc.isSleeping()) {
			EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
			head.setRotX(head.getRotX() + data.headPitch() * MathHelper.RADIANS_PER_DEGREE);
			head.setRotY(head.getRotY() + data.netHeadYaw() * MathHelper.RADIANS_PER_DEGREE);
		}
	}
}
