package io.github.nicolasgoyon.folkhold.blocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Shows the icon item of a job sign with no emblem model of its own, on the two faces of the generic emblem (a blank
 * shield, see {@link SignEmblems#GENERIC}). A job with an emblem model needs no icon: the emblem is in the chunk mesh
 * (see {@link SignEmblemModel}), and this renderer draws nothing.
 *
 * <p>The renderer makes the icon flat. Thus the 3D model of a block item, for example an anvil, stays on the face of
 * the shield.
 */
public class JobSignRenderer implements BlockEntityRenderer<JobSignBlockEntity> {
    /** The size of the icon, as a part of the height of the shield. */
    private static final float ICON_SIZE = 0.6F;
    /** The scale of the icon on the Z axis: the icon is flat. */
    private static final float ICON_DEPTH_SCALE = 0.01F;
    /** The gap between the face of the shield and the icon, in blocks. */
    private static final float GAP = 1.0F / 128.0F;
    /** The distance in blocks from the block of the sign to the far end of a large sign. */
    private static final double RENDER_REACH = 3.0;

    private final ItemRenderer itemRenderer;
    private BakedModel shieldModel;
    private float[] shieldBox;

    public JobSignRenderer(BlockEntityRendererProvider.Context context) {
        itemRenderer = context.getItemRenderer();
    }

    /** The box of a large sign: the icon can be out of the block of the sign. */
    @Override
    public AABB getRenderBoundingBox(JobSignBlockEntity sign) {
        return new AABB(sign.getBlockPos()).inflate(RENDER_REACH);
    }

    @Override
    public void render(JobSignBlockEntity sign, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
            int packedLight, int packedOverlay) {
        ItemStack icon = sign.iconStack();
        BlockState state = sign.getBlockState();
        if (icon.isEmpty() || !state.hasProperty(BuildingSignBlock.FORM)) {
            return;
        }
        ModelManager models = Minecraft.getInstance().getModelManager();
        ResourceLocation emblem = sign.emblem().orElse(SignEmblems.GENERIC);
        if (!emblem.equals(SignEmblems.GENERIC)
                && models.getModel(SignEmblems.location(emblem)) != models.getMissingModel()) {
            return;
        }
        BakedModel shield = models.getModel(SignEmblems.location(SignEmblems.GENERIC));
        if (shield != shieldModel) {
            shieldModel = shield;
            shieldBox = SignEmblems.bounds(shield);
        }
        SignForm form = state.getValue(BuildingSignBlock.FORM);
        Direction facing = state.getValue(BuildingSignBlock.FACING);
        Matrix4f placement = SignEmblems.placement(shieldBox, form, facing, state.getValue(BuildingSignBlock.SIZE));
        float scale = new Vector3f(1.0F, 0.0F, 0.0F).mulDirection(placement).length();
        float size = (shieldBox[4] - shieldBox[1]) * scale * ICON_SIZE;
        float middleX = (shieldBox[0] + shieldBox[3]) / 2.0F;
        float middleY = (shieldBox[1] + shieldBox[4]) / 2.0F;
        int seed = (int) sign.getBlockPos().asLong();
        // The front face (the north face of the emblem model), then the back face.
        for (int face = 0; face < 2; face++) {
            float z = face == 0 ? shieldBox[2] : shieldBox[5];
            Vector3f point = placement.transformPosition(new Vector3f(middleX, middleY, z));
            Vector3f normal = new Vector3f(0.0F, 0.0F, face == 0 ? -1.0F : 1.0F).mulDirection(placement).normalize();
            poseStack.pushPose();
            poseStack.translate(point.x + normal.x * GAP, point.y, point.z + normal.z * GAP);
            poseStack.mulPose(Axis.YP.rotation((float) Math.atan2(-normal.x, -normal.z)));
            poseStack.scale(size, size, ICON_DEPTH_SCALE);
            itemRenderer.renderStatic(icon, ItemDisplayContext.FIXED, packedLight, packedOverlay, poseStack, buffer,
                    sign.getLevel(), seed);
            poseStack.popPose();
        }
    }
}
