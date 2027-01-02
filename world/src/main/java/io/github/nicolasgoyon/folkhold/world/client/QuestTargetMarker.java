package io.github.nicolasgoyon.folkhold.world.client;

import com.google.common.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

/**
 * A gold marker above the merchant of an escort of the player, so the player finds the caravan to protect. The
 * marker moves up and down a little, and shows through the blocks.
 */
public final class QuestTargetMarker {
    private static final Component MARK = Component.literal("▼");
    private static final int COLOR = 0xFFFFD37F;
    private static final float SCALE = 0.05F;
    /** The height of the marker above the head, in blocks: above the name of the merchant. */
    private static final double ABOVE_HEAD = 0.95;
    /** True in the render state of an entity that is the target of an escort of the player. */
    private static final ContextKey<Boolean> TARGET = new ContextKey<>(
            Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "quest_target"));

    private QuestTargetMarker() {
    }

    /** Marks the render state of the targets of the escorts of the player. */
    public static void onRegisterRenderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(new TypeToken<LivingEntityRenderer<?, ?, ?>>() {},
                (LivingEntity entity, LivingEntityRenderState state) -> state.setRenderData(TARGET,
                        ClientQuestLog.isTarget(entity.getId()) ? Boolean.TRUE : null));
    }

    public static void onRenderLiving(RenderLivingEvent.Post<?, ?, ?> event) {
        LivingEntityRenderState state = event.getRenderState();
        if (!Boolean.TRUE.equals(state.getRenderData(TARGET))) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        PoseStack pose = event.getPoseStack();
        float bob = Mth.sin(state.ageInTicks / 6.0F) * 0.08F;
        pose.pushPose();
        pose.translate(0.0, state.boundingBoxHeight + ABOVE_HEAD + bob, 0.0);
        pose.mulPose(minecraft.gameRenderer.getMainCamera().rotation());
        pose.scale(SCALE, -SCALE, SCALE);
        event.getSubmitNodeCollector().submitText(pose, -font.width(MARK) / 2.0F, 0.0F, MARK.getVisualOrderText(),
                false, Font.DisplayMode.SEE_THROUGH, LightCoordsUtil.FULL_BRIGHT, COLOR, 0, 0);
        pose.popPose();
    }
}
