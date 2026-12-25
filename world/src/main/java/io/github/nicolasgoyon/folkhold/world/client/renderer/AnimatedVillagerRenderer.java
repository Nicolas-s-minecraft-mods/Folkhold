package io.github.nicolasgoyon.folkhold.world.client.renderer;

import com.geckolib.cache.model.GeoBone;
import com.geckolib.constant.DefaultAnimations;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.GeoReplacedEntityRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.google.common.reflect.TypeToken;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.AnimatedVillagers;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.metadata.animation.VillagerMetadataSection;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Renders the animated villagers (see {@link AnimatedVillagers}) with the GeckoLib model of
 * {@link AnimatedVillagerModel}. The other villagers keep the vanilla renderer.
 *
 * <ul>
 *   <li>The vanilla villager renderer stays registered. When it extracts the render state of an animated villager,
 *       this renderer adds its own render state ({@link #onRegisterRenderStateModifiers}). Before the vanilla renderer
 *       draws the villager, the event {@link RenderLivingEvent.Pre} gives the GeckoLib render state to this renderer
 *       ({@link #onRenderLiving}). So the other villagers keep the vanilla renderer, and the renderers of the other
 *       mods.</li>
 *   <li>The model has the textures of the vanilla villager: the skin, the type (biome), the profession and the
 *       profession level. The hat of the type shows only when the profession has no hat, as in the vanilla
 *       layer.</li>
 *   <li>The hands keep the skin: the other textures do not cover them.</li>
 * </ul>
 */
public class AnimatedVillagerRenderer
        extends GeoReplacedEntityRenderer<AnimatedVillagers, Villager, LivingEntityRenderState> {
    private static final List<String> HANDS = List.of("rightHand", "leftHand");
    private static final String HEAD = "head";
    private static final ContextKey<LivingEntityRenderState> GEO_STATE =
            new ContextKey<>(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "animated_villager"));

    @Nullable
    private static AnimatedVillagerRenderer instance;

    public AnimatedVillagerRenderer(EntityRendererProvider.Context context) {
        super(context, new AnimatedVillagerModel(), AnimatedVillagers.get());
        withRenderLayer(new ClothesLayer(this));
    }

    /** Creates the renderer. The game calls it at each reload of the resources. */
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        instance = new AnimatedVillagerRenderer(event.getContext());
    }

    /** Adds the GeckoLib render state to the vanilla render state of an animated villager. */
    public static void onRegisterRenderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(new TypeToken<VillagerRenderer>() {},
                (Villager villager, VillagerRenderState state) -> {
                    AnimatedVillagerRenderer renderer = instance;
                    if (renderer != null && AnimatedVillagers.isAnimated(villager)) {
                        state.setRenderData(GEO_STATE, renderer.createRenderState(villager, state.partialTick));
                    }
                });
    }

    /** Draws an animated villager with this renderer, in place of the vanilla renderer. */
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?, ?> event) {
        AnimatedVillagerRenderer renderer = instance;
        LivingEntityRenderState geoState = event.getRenderState().getRenderData(GEO_STATE);
        if (renderer == null || geoState == null) {
            return;
        }
        event.setCanceled(true);
        renderer.submit(geoState, event.getPoseStack(), event.getSubmitNodeCollector(),
                Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState);
        postAfter(event);
    }

    /**
     * Sends the event after the rendering, as the vanilla renderer does: the other listeners (for example the marker
     * of a quest target) also work for an animated villager.
     */
    private static <T extends LivingEntity, S extends LivingEntityRenderState,
            M extends EntityModel<? super S>> void postAfter(
                    RenderLivingEvent.Pre<T, S, M> pre) {
        NeoForge.EVENT_BUS.post(new RenderLivingEvent.Post<>(pre.getRenderState(), pre.getRenderer(),
                pre.getPartialTick(), pre.getPoseStack(), pre.getSubmitNodeCollector()));
    }

    /** The head bone follows the look direction. */
    @Override
    public void adjustModelBonesForRender(RenderPassInfo<LivingEntityRenderState> renderPassInfo,
            BoneSnapshots snapshots) {
        DefaultAnimations.hardcodedHeadRotation(renderPassInfo, snapshots, HEAD);
        // The clothes layer hides these bones during its passes: they must have a snapshot.
        for (String name : HANDS) {
            snapshots.ifPresent(name, bone -> bone.skipRender(false));
        }
    }

    /** A texture of the villager textures, as in the vanilla layer. */
    private static Identifier texture(String folder, Identifier id) {
        return id.withPath(path -> "textures/entity/villager/" + folder + "/" + path + ".png");
    }

    @Nullable
    private static Identifier texture(String folder, Holder<?> holder) {
        return holder.unwrapKey().map(key -> texture(folder, key.identifier())).orElse(null);
    }

    /** The textures of the type, the profession and the profession level, in the order of the passes. */
    private record Clothes(Identifier type, boolean typeHead, List<Identifier> profession) {}

    /**
     * The type, the profession and the profession level textures, drawn on the model. The hands are hidden during
     * these passes, so they keep the skin.
     */
    private static final class ClothesLayer
            extends GeoRenderLayer<AnimatedVillagers, Villager, LivingEntityRenderState> {
        private static final DataTicket<Clothes> CLOTHES =
                DataTicket.create(FolkholdWorld.MOD_ID + "_villager_clothes", Clothes.class);
        private static final List<Identifier> LEVELS = List.of(
                Identifier.withDefaultNamespace("stone"), Identifier.withDefaultNamespace("iron"),
                Identifier.withDefaultNamespace("gold"), Identifier.withDefaultNamespace("emerald"),
                Identifier.withDefaultNamespace("diamond"));

        private final Map<Identifier, VillagerMetadataSection.Hat> hats = new HashMap<>();

        ClothesLayer(AnimatedVillagerRenderer renderer) {
            super(renderer);
        }

        @Override
        public void addRenderData(AnimatedVillagers animatable, @Nullable Villager villager,
                LivingEntityRenderState renderState, float partialTick) {
            if (villager == null) {
                return;
            }
            VillagerData data = villager.getVillagerData();
            Identifier type = texture("type", data.type());
            if (type == null) {
                return;
            }
            Holder<VillagerProfession> holder = data.profession();
            List<Identifier> profession = new ArrayList<>(2);
            VillagerMetadataSection.Hat professionHat = VillagerMetadataSection.Hat.NONE;
            Identifier professionTexture = texture("profession", holder);
            if (!holder.is(VillagerProfession.NONE) && professionTexture != null) {
                profession.add(professionTexture);
                professionHat = hat(professionTexture);
                if (!holder.is(VillagerProfession.NITWIT)) {
                    profession.add(texture("profession_level",
                            LEVELS.get(Mth.clamp(data.level(), 1, LEVELS.size()) - 1)));
                }
            }
            VillagerMetadataSection.Hat typeHat = hat(type);
            boolean typeHead = professionHat == VillagerMetadataSection.Hat.NONE
                    || (professionHat == VillagerMetadataSection.Hat.PARTIAL
                            && typeHat != VillagerMetadataSection.Hat.FULL);
            renderState.addGeckolibData(CLOTHES, new Clothes(type, typeHead, profession));
        }

        @Override
        public void submitRenderTask(RenderPassInfo<LivingEntityRenderState> renderPassInfo,
                SubmitNodeCollector renderTasks) {
            Clothes clothes = renderPassInfo.getGeckolibData(CLOTHES);
            if (clothes == null || !renderPassInfo.willRender()) {
                return;
            }
            draw(renderPassInfo, renderTasks, clothes.type(), 1, !clothes.typeHead());
            int order = 2;
            for (Identifier texture : clothes.profession()) {
                draw(renderPassInfo, renderTasks, texture, order++, false);
            }
        }

        /** Draws the model with a texture. The hands are hidden, and the head too if {@code hideHead}. */
        private static void draw(RenderPassInfo<LivingEntityRenderState> renderPassInfo,
                SubmitNodeCollector renderTasks, Identifier texture, int order, boolean hideHead) {
            int packedLight = renderPassInfo.packedLight();
            int packedOverlay = renderPassInfo.packedOverlay();
            int color = renderPassInfo.renderColor();
            renderTasks.order(order).submitCustomGeometry(renderPassInfo.poseStack(),
                    RenderTypes.entityCutout(texture), (pose, consumer) -> {
                        var poseStack = renderPassInfo.poseStack();
                        poseStack.pushPose();
                        poseStack.last().set(pose);
                        renderPassInfo.renderPosed(() -> {
                            List<GeoBone> hidden = new ArrayList<>(3);
                            for (String name : HANDS) {
                                renderPassInfo.model().getBone(name).ifPresent(hidden::add);
                            }
                            if (hideHead) {
                                renderPassInfo.model().getBone(HEAD).ifPresent(hidden::add);
                            }
                            setHidden(hidden, true);
                            try {
                                renderPassInfo.model().render(renderPassInfo, consumer, packedLight, packedOverlay,
                                        color);
                            } finally {
                                setHidden(hidden, false);
                            }
                        });
                        poseStack.popPose();
                    });
        }

        private static void setHidden(List<GeoBone> bones, boolean hidden) {
            for (GeoBone bone : bones) {
                if (bone.frameSnapshot != null) {
                    bone.frameSnapshot.skipRender(hidden).skipChildrenRender(hidden);
                }
            }
        }

        /** The hat of a texture, from its metadata, as in the vanilla layer. */
        private VillagerMetadataSection.Hat hat(Identifier texture) {
            return hats.computeIfAbsent(texture, id -> {
                Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(id);
                if (resource.isEmpty()) {
                    return VillagerMetadataSection.Hat.NONE;
                }
                try {
                    return resource.get().metadata().getSection(VillagerMetadataSection.TYPE)
                            .map(VillagerMetadataSection::hat).orElse(VillagerMetadataSection.Hat.NONE);
                } catch (IOException e) {
                    return VillagerMetadataSection.Hat.NONE;
                }
            });
        }
    }
}
