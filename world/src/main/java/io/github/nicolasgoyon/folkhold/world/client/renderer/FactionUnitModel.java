package io.github.nicolasgoyon.folkhold.world.client.renderer;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.base.GeoRenderState;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import javax.annotation.Nullable;
import net.minecraft.resources.Identifier;

/**
 * GeckoLib model of the faction units. One humanoid model and one animation file for all unit types:
 * {@code geckolib/models/entity/faction_unit.geo.json} and
 * {@code geckolib/animations/entity/faction_unit.animation.json}.
 *
 * <p>The texture is one of the 9 vanilla player skins, selected from the id of the unit. The model has the
 * same UV layout as the vanilla player model.
 */
public class FactionUnitModel<T extends FactionUnit> extends DefaultedEntityGeoModel<T> {
    private static final DataTicket<Identifier> SKIN =
            DataTicket.create(FolkholdWorld.MOD_ID + "_unit_skin", Identifier.class);

    private static final Identifier[] SKINS = {
            skin("steve"), skin("alex"), skin("ari"), skin("efe"), skin("kai"),
            skin("makena"), skin("noor"), skin("sunny"), skin("zuri"),
    };

    public FactionUnitModel() {
        super(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "faction_unit"));
    }

    private static Identifier skin(String name) {
        return Identifier.withDefaultNamespace("textures/entity/player/wide/" + name + ".png");
    }

    @Override
    public void addAdditionalStateData(T unit, @Nullable Object relatedObject, GeoRenderState renderState) {
        renderState.addGeckolibData(SKIN, SKINS[Math.floorMod(unit.getUUID().hashCode(), SKINS.length)]);
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        return renderState.getOrDefaultGeckolibData(SKIN, SKINS[0]);
    }
}
