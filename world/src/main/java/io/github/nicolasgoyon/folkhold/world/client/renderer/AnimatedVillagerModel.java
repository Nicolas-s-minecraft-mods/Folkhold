package io.github.nicolasgoyon.folkhold.world.client.renderer;

import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.base.GeoRenderState;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.AnimatedVillagers;
import net.minecraft.resources.Identifier;

/**
 * GeckoLib model of the animated villagers (see {@link AnimatedVillagers}):
 * {@code geckolib/models/entity/animated_villager.geo.json} and
 * {@code geckolib/animations/entity/animated_villager.animation.json}.
 *
 * <p>The model has the UV layout of the vanilla villager model, so the vanilla textures fit it: the skin, the texture
 * of the villager type and the texture of the profession. The arms are separate. Each arm has a sleeve (the texture
 * area of the crossed arms) and a hand (the texture area of the hands of the crossed arms).
 */
public class AnimatedVillagerModel extends DefaultedEntityGeoModel<AnimatedVillagers> {
    /** The skin of the villagers, under the type and the profession. */
    static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");

    public AnimatedVillagerModel() {
        super(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "animated_villager"));
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        return SKIN;
    }
}
