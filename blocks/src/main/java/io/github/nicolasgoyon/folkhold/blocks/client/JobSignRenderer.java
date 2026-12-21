package io.github.nicolasgoyon.folkhold.blocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
public class JobSignRenderer implements BlockEntityRenderer<JobSignBlockEntity, JobSignRenderer.State> {
    /** The size of the icon, as a part of the height of the shield. */
    private static final float ICON_SIZE = 0.6F;
    /** The scale of the icon on the Z axis: the icon is flat. */
    private static final float ICON_DEPTH_SCALE = 0.01F;
    /** The gap between the face of the shield and the icon, in blocks. */
    private static final float GAP = 1.0F / 128.0F;
    /** The distance in blocks from the block of the sign to the far end of a large sign. */
    private static final double RENDER_REACH = 3.0;

    private final ItemModelResolver itemModelResolver;
    @Nullable
    private QuadCollection shieldModel;
    private float[] shieldBox = new float[] {0, 0, 0, 1, 1, 1};

    public JobSignRenderer(BlockEntityRendererProvider.Context context) {
        itemModelResolver = context.itemModelResolver();
    }

    /** The box of a large sign: the icon can be out of the block of the sign. */
    @Override
    public AABB getRenderBoundingBox(JobSignBlockEntity sign) {
        return new AABB(sign.getBlockPos()).inflate(RENDER_REACH);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(JobSignBlockEntity sign, State state, float partialTicks, Vec3 cameraPosition,
            @Nullable ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(sign, state, partialTicks, cameraPosition, breakProgress);
        state.faces.clear();
        ItemStack icon = sign.iconStack();
        BlockState blockState = sign.getBlockState();
        if (icon.isEmpty() || !blockState.hasProperty(BuildingSignBlock.FORM)) {
            return;
        }
        Identifier emblem = sign.emblem().orElse(SignEmblems.GENERIC);
        if (!emblem.equals(SignEmblems.GENERIC) && SignEmblems.emblem(emblem).isPresent()) {
            return;
        }
        Optional<QuadCollection> shield = SignEmblems.emblem(SignEmblems.GENERIC);
        if (shield.isPresent() && shield.get() != shieldModel) {
            shieldModel = shield.get();
            shieldBox = SignEmblems.bounds(shieldModel);
        }
        SignForm form = blockState.getValue(BuildingSignBlock.FORM);
        Direction facing = blockState.getValue(BuildingSignBlock.FACING);
        Matrix4f placement = SignEmblems.placement(shieldBox, form, facing,
                blockState.getValue(BuildingSignBlock.SIZE));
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
            ItemStackRenderState item = new ItemStackRenderState();
            itemModelResolver.updateForTopItem(item, icon, ItemDisplayContext.FIXED, sign.getLevel(), null, seed);
            state.faces.add(new Face(item, new Vector3f(point.x + normal.x * GAP, point.y, point.z + normal.z * GAP),
                    (float) Math.atan2(-normal.x, -normal.z), size));
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        for (Face face : state.faces) {
            if (face.item().isEmpty()) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(face.point().x, face.point().y, face.point().z);
            poseStack.mulPose(Axis.YP.rotation(face.angle()));
            poseStack.scale(face.size(), face.size(), ICON_DEPTH_SCALE);
            face.item().submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    /** The render state of a job sign: the icon item on each face of the shield. */
    public static class State extends BlockEntityRenderState {
        final List<Face> faces = new ArrayList<>(2);
    }

    /**
     * The icon item on one face of the shield.
     *
     * @param item  the item to show
     * @param point the middle of the icon, in blocks
     * @param angle the turn of the icon around the Y axis, in radians
     * @param size  the size of the icon, in blocks
     */
    record Face(ItemStackRenderState item, Vector3f point, float angle, float size) {
    }
}
