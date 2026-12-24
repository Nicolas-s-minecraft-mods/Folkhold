package io.github.nicolasgoyon.folkhold.world.client.renderer;

import com.geckolib.cache.model.GeoBone;
import com.geckolib.constant.DefaultAnimations;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.builtin.BlockAndItemGeoLayer;
import com.geckolib.renderer.layer.builtin.ItemArmorGeoLayer;
import com.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders a faction unit with GeckoLib: animated humanoid model, vanilla armor and held items.
 *
 * <p>The cubes of the armor bones only give the size of the armor parts: they are not rendered. GeckoLib scales each
 * armor part by the size of the bone cube divided by the size of the vanilla part, so each bone cube has the size of
 * the vanilla part (head 8 × 8 × 8, body 8 × 12 × 4, arms and legs 4 × 12 × 4). The waist bone is not used: GeckoLib
 * renders the leggings on the leg bones only.
 */
public class FactionUnitRenderer<T extends FactionUnit> extends GeoEntityRenderer<T, LivingEntityRenderState> {
    private static final String HEAD = "head";
    private static final List<String> ARMOR_BONES = List.of("armorHead", "armorBody", "armorWaist", "armorRightArm",
            "armorLeftArm", "armorRightLeg", "armorLeftLeg", "armorRightBoot", "armorLeftBoot");
    private static final List<ItemArmorGeoLayer.RenderData> ARMOR = List.of(
            ItemArmorGeoLayer.RenderData.head("armorHead"),
            ItemArmorGeoLayer.RenderData.body("armorBody"),
            ItemArmorGeoLayer.RenderData.rightArm("armorRightArm"),
            ItemArmorGeoLayer.RenderData.leftArm("armorLeftArm"),
            ItemArmorGeoLayer.RenderData.rightLeg("armorRightLeg"),
            ItemArmorGeoLayer.RenderData.leftLeg("armorLeftLeg"),
            ItemArmorGeoLayer.RenderData.rightFoot("armorRightBoot"),
            ItemArmorGeoLayer.RenderData.leftFoot("armorLeftBoot"));
    private static final String RIGHT_ITEM = "rightItem";
    private static final String LEFT_ITEM = "leftItem";

    public FactionUnitRenderer(EntityRendererProvider.Context context) {
        super(context, new FactionUnitModel<>());
        this.shadowRadius = 0.5F;
        withRenderLayer(new UnitArmorLayer<>(this, context));
        withRenderLayer(new UnitItemLayer<>(this, context));
    }

    /** The head bone follows the look direction. The armor bone cubes are not rendered. */
    @Override
    public void adjustModelBonesForRender(RenderPassInfo<LivingEntityRenderState> renderPassInfo,
            BoneSnapshots snapshots) {
        DefaultAnimations.hardcodedHeadRotation(renderPassInfo, snapshots, HEAD);
        for (String name : ARMOR_BONES) {
            snapshots.ifPresent(name, bone -> bone.skipRender(true));
        }
    }

    /**
     * Vanilla armor on the armor bones. GeckoLib also renders a head item that is not armor (for example the banner
     * of a captain) on the head armor bone.
     */
    private static final class UnitArmorLayer<T extends FactionUnit>
            extends ItemArmorGeoLayer<T, Void, LivingEntityRenderState> {
        UnitArmorLayer(FactionUnitRenderer<T> renderer, EntityRendererProvider.Context context) {
            super(renderer, context);
        }

        @Override
        protected List<ItemArmorGeoLayer.RenderData> getRelevantBones(
                RenderPassInfo<LivingEntityRenderState> renderPassInfo) {
            return ARMOR;
        }
    }

    /**
     * Main hand item in the right hand and off hand item (shield) in the left hand.
     *
     * <p>The item bones are at the vanilla hand positions (10 pixels below the shoulder, 2 pixels to the front).
     */
    private static final class UnitItemLayer<T extends FactionUnit>
            extends BlockAndItemGeoLayer<T, Void, LivingEntityRenderState> {
        UnitItemLayer(FactionUnitRenderer<T> renderer, EntityRendererProvider.Context context) {
            super(context, renderer);
        }

        @Override
        protected List<BlockAndItemGeoLayer.RenderData> getRelevantBones(T unit, @Nullable Void relatedObject,
                LivingEntityRenderState renderState, float partialTick) {
            List<BlockAndItemGeoLayer.RenderData> contents = new ArrayList<>(2);
            add(contents, RIGHT_ITEM, unit.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, unit);
            add(contents, LEFT_ITEM, unit.getOffhandItem(), ItemDisplayContext.THIRD_PERSON_LEFT_HAND, unit);
            return contents;
        }

        private void add(List<BlockAndItemGeoLayer.RenderData> contents, String bone, ItemStack stack,
                ItemDisplayContext context, T unit) {
            if (!stack.isEmpty()) {
                contents.add(BlockAndItemGeoLayer.RenderData.item(bone, context,
                        RenderUtil.createRenderStateForItem(stack, itemModelResolver, context, unit)));
            }
        }

        @Override
        public void addRenderData(T unit, @Nullable Void relatedObject, LivingEntityRenderState renderState,
                float partialTick) {
            List<BlockAndItemGeoLayer.RenderData> contents = getRelevantBones(unit, null, renderState, partialTick);
            if (!contents.isEmpty()) {
                renderState.addGeckolibData(CONTENTS, contents);
            }
        }

        @Override
        protected void submitItemStackRender(PoseStack poseStack, GeoBone bone, ItemStackRenderState stackState,
                ItemDisplayContext displayContext, LivingEntityRenderState renderState,
                SubmitNodeCollector renderTasks, int packedLight) {
            // Vanilla item in hand layer: the item points to the front of the hand.
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            super.submitItemStackRender(poseStack, bone, stackState, displayContext, renderState, renderTasks,
                    packedLight);
            poseStack.popPose();
        }
    }
}
