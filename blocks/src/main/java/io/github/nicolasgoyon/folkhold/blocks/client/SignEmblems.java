package io.github.nicolasgoyon.folkhold.blocks.client;

import io.github.nicolasgoyon.folkhold.blocks.FolkholdBlocks;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The emblems of the signs on the client. Each file {@code assets/<namespace>/models/emblem/<path>.json} is the model
 * of the emblem {@code <namespace>:<path>}. A resource pack adds an emblem with no code.
 *
 * <p>The game moves the emblem model under the arm of the frame of the sign ({@link #placement}). The emblem model is
 * flat on the X-Y plane, and its front is the north face. Its size can change: the top of its box goes to the ring of
 * the frame, and the middle of its box goes under the ring. An emblem that is larger than the space of the form gets
 * smaller.
 */
public final class SignEmblems {
    /** The emblem of a job sign with no emblem model: a blank shield with the icon item on it. */
    public static final ResourceLocation GENERIC = ResourceLocation.fromNamespaceAndPath(FolkholdBlocks.MOD_ID, "generic");
    private static final String FOLDER = "emblem";

    private SignEmblems() {
    }

    /** The model location of an emblem: the standalone model {@code <namespace>:emblem/<path>}. */
    public static ModelResourceLocation location(ResourceLocation emblem) {
        return ModelResourceLocation.standalone(emblem.withPrefix(FOLDER + "/"));
    }

    /** Loads each model of the folder {@code models/emblem}. */
    static void registerModels(ModelEvent.RegisterAdditional event) {
        String prefix = "models/" + FOLDER + "/";
        Minecraft.getInstance().getResourceManager()
                .listResources("models/" + FOLDER, path -> path.getPath().endsWith(".json")).keySet()
                .forEach(file -> {
                    String path = file.getPath();
                    String name = path.substring(prefix.length(), path.length() - ".json".length());
                    event.register(location(ResourceLocation.fromNamespaceAndPath(file.getNamespace(), name)));
                });
    }

    /**
     * Puts a {@link SignEmblemModel} in place of the model of each state of the signs with a frame: the job sign and
     * the building signs of the kinds with an emblem model.
     */
    static void wrapSignModels(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        wrap(models, ModBlocks.JOB_SIGN.get(), null);
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            ResourceLocation emblem = ResourceLocation.fromNamespaceAndPath(FolkholdBlocks.MOD_ID, kind.serializedName());
            if (models.containsKey(location(emblem))) {
                wrap(models, ModBlocks.buildingSign(kind), emblem);
            }
        }
    }

    private static void wrap(Map<ModelResourceLocation, BakedModel> models, Block block, @Nullable ResourceLocation emblem) {
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            ModelResourceLocation key = BlockModelShaper.stateToModelLocation(state);
            BakedModel frame = models.get(key);
            if (frame != null) {
                models.put(key, new SignEmblemModel(frame, emblem, id -> Optional.ofNullable(models.get(location(id)))));
            }
        }
    }

    /**
     * The box of the quads of an emblem model, in blocks: {min x, min y, min z, max x, max y, max z}.
     *
     * @param model the emblem model
     * @return the box, or a box of one block when the model has no quad
     */
    static float[] bounds(BakedModel model) {
        float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE,
            -Float.MAX_VALUE};
        RandomSource random = RandomSource.create(0);
        for (BakedQuad quad : quads(model, random)) {
            int[] vertices = quad.getVertices();
            for (int i = 0; i < 4; i++) {
                int offset = i * IQuadTransformer.STRIDE + IQuadTransformer.POSITION;
                for (int axis = 0; axis < 3; axis++) {
                    float value = Float.intBitsToFloat(vertices[offset + axis]);
                    box[axis] = Math.min(box[axis], value);
                    box[axis + 3] = Math.max(box[axis + 3], value);
                }
            }
        }
        return box[0] > box[3] ? new float[] {0, 0, 0, 1, 1, 1} : box;
    }

    /** All the quads of a model: the quads of each side and the quads with no side. */
    static List<BakedQuad> quads(BakedModel model, RandomSource random) {
        List<BakedQuad> quads = new ArrayList<>(model.getQuads(null, null, random, ModelData.EMPTY, null));
        for (Direction side : Direction.values()) {
            quads.addAll(model.getQuads(null, side, random, ModelData.EMPTY, null));
        }
        return quads;
    }

    /**
     * The matrix that moves an emblem model under the arm of a frame, in blocks.
     *
     * @param box    the box of the emblem model (see {@link #bounds})
     * @param form   the form of the frame
     * @param facing the facing of the sign
     * @return the matrix
     */
    public static Matrix4f placement(float[] box, SignForm form, Direction facing) {
        Anchor anchor = Anchor.of(form);
        float width = box[3] - box[0];
        float height = box[4] - box[1];
        float scale = Math.min(1.0F, Math.min(anchor.maxWidth() / width, anchor.maxHeight() / height));
        Matrix4f matrix = new Matrix4f();
        // The facing turns the sign around the middle of the block, as the "y" rotation of a block state.
        matrix.translate(0.5F, 0.0F, 0.5F);
        matrix.rotateY((float) Math.toRadians(-((facing.toYRot() + 180.0F) % 360.0F)));
        matrix.translate(-0.5F, 0.0F, -0.5F);
        matrix.translate(anchor.x(), anchor.top(), anchor.z());
        if (form == SignForm.WALL) {
            matrix.rotateY((float) Math.toRadians(90.0));
        }
        matrix.scale(scale);
        matrix.translate(-(box[0] + box[3]) / 2.0F, -box[4], -(box[2] + box[5]) / 2.0F);
        return matrix;
    }

    /** The middle of the front face of the box of an emblem after the placement, in blocks. */
    public static Vector3f center(float[] box, SignForm form, Direction facing) {
        return placement(box, form, facing).transformPosition(new Vector3f((box[0] + box[3]) / 2.0F,
                (box[1] + box[4]) / 2.0F, box[2]));
    }

    /**
     * The point under the ring of a form, and the space of the emblem, in blocks. The frame models of
     * {@code tools/pixvox/sign_frames.py} have their rings at these points: keep the two in agreement.
     *
     * @param x         the middle of the emblem on the X axis, when the sign faces north
     * @param top       the top of the emblem
     * @param z         the middle of the emblem on the Z axis, when the sign faces north
     * @param maxWidth  the largest width of the emblem
     * @param maxHeight the largest height of the emblem
     */
    record Anchor(float x, float top, float z, float maxWidth, float maxHeight) {
        private static final Anchor POST = pixels(9, 18, 8, 14, 16);
        private static final Anchor WALL = pixels(8, 12, 5, 18, 20);
        private static final Anchor HANGING = pixels(8, 13, 8, 16, 16);

        static Anchor of(SignForm form) {
            return switch (form) {
                case POST -> POST;
                case WALL -> WALL;
                case HANGING -> HANGING;
            };
        }

        private static Anchor pixels(float x, float top, float z, float maxWidth, float maxHeight) {
            return new Anchor(x / 16.0F, top / 16.0F, z / 16.0F, maxWidth / 16.0F, maxHeight / 16.0F);
        }
    }
}
