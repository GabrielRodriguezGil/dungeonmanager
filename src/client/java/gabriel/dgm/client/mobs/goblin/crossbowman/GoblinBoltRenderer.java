package gabriel.dgm.client.mobs.goblin.crossbowman;

import gabriel.dgm.DungeonManager;
import gabriel.dgm.mobs.goblin.crossbowman.GoblinBoltEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ProjectileEntityRenderer;
import net.minecraft.util.Identifier;

/** Draws the goblin bolt with the arrow shape and its own texture (textures/entity/goblin_bolt.png). */
public class GoblinBoltRenderer extends ProjectileEntityRenderer<GoblinBoltEntity> {
	private static final Identifier TEXTURE = new Identifier(DungeonManager.MOD_ID, "textures/entity/goblin_bolt.png");

	public GoblinBoltRenderer(EntityRendererFactory.Context context) {
		super(context);
	}

	@Override
	public Identifier getTexture(GoblinBoltEntity entity) {
		return TEXTURE;
	}
}
