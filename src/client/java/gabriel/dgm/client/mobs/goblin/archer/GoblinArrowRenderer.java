package gabriel.dgm.client.mobs.goblin.archer;

import gabriel.dgm.mobs.goblin.archer.GoblinArrowEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ProjectileEntityRenderer;
import net.minecraft.util.Identifier;

/** Draws the goblin arrow with the vanilla arrow texture. */
public class GoblinArrowRenderer extends ProjectileEntityRenderer<GoblinArrowEntity> {
	private static final Identifier TEXTURE = new Identifier("textures/entity/projectiles/arrow.png");

	public GoblinArrowRenderer(EntityRendererFactory.Context context) {
		super(context);
	}

	@Override
	public Identifier getTexture(GoblinArrowEntity entity) {
		return TEXTURE;
	}
}
