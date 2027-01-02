package io.github.nicolasgoyon.folkhold.world.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Crackiness;

/**
 * The cracks of a wounded faction golem: the vanilla crack textures of the iron golem, on the golem model. The game
 * provides the textures.
 */
public class GolemCracksLayer extends RenderLayer<FactionGolemRenderState, IronGolemModel> {
    private static final Map<Crackiness.Level, Identifier> TEXTURES = Map.of(
            Crackiness.Level.LOW, cracks("low"),
            Crackiness.Level.MEDIUM, cracks("medium"),
            Crackiness.Level.HIGH, cracks("high"));

    public GolemCracksLayer(RenderLayerParent<FactionGolemRenderState, IronGolemModel> renderer) {
        super(renderer);
    }

    private static Identifier cracks(String level) {
        return Identifier.withDefaultNamespace("textures/entity/iron_golem/iron_golem_crackiness_" + level
                + ".png");
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
            FactionGolemRenderState state, float yRot, float xRot) {
        if (state.isInvisible) {
            return;
        }
        Identifier texture = TEXTURES.get(state.crackiness);
        if (texture != null) {
            renderColoredCutoutModel(getParentModel(), texture, poseStack, submitNodeCollector, lightCoords, state,
                    -1, 1);
        }
    }
}
