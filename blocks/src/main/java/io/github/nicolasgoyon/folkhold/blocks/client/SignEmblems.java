package io.github.nicolasgoyon.folkhold.blocks.client;

import io.github.nicolasgoyon.folkhold.blocks.FolkholdBlocks;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignGeometry;
import io.github.nicolasgoyon.folkhold.blocks.block.SignSize;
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
 * smaller. Then the emblem grows with the size of the sign ({@link SignSize}).
 */
public final class SignEmblems {
    /** The emblem of a job sign with no emblem model: a blank shield with the icon item on it. */
    public static final ResourceLocation GENERIC = ResourceLocation.fromNamespaceAndPath(FolkholdBlocks.MOD_ID, "generic");
    /** The lantern of a large sign: the model {@code folkhold_blocks:block/sign_lantern}. */
    public static final ModelResourceLocation LANTERN = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(FolkholdBlocks.MOD_ID, "block/sign_lantern"));
    private static final String FOLDER = "emblem";
    /**
     * The size of the end mark of a job sign on a wall (see {@link #endMark}), from the size of the emblem under the
     * arm. The signs of the size {@link SignSize#LARGE} and the building signs have no end mark.
     */
    public static final float END_MARK_SCALE = 0.5F;
    /** The space between the emblem under the arm and its end mark, in blocks. */
    private static final float END_MARK_GAP = 0.5F / 16.0F;

    private SignEmblems() {
    }

    /** The model location of an emblem: the standalone model {@code <namespace>:emblem/<path>}. */
    public static ModelResourceLocation location(ResourceLocation emblem) {
        return ModelResourceLocation.standalone(emblem.withPrefix(FOLDER + "/"));
    }

    /** Loads each model of the folder {@code models/emblem}, and the lantern of the large signs. */
    static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(LANTERN);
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
                models.put(key, new SignEmblemModel(frame, emblem, id -> Optional.ofNullable(models.get(location(id))),
                        Optional.ofNullable(models.get(LANTERN))));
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
     * The matrix that moves an emblem model under the arm of a frame, in blocks. The emblem grows with the frame (see
     * {@link SignGeometry#frame}).
     *
     * @param box    the box of the emblem model (see {@link #bounds})
     * @param form   the form of the frame
     * @param facing the facing of the sign
     * @param size   the size of the sign
     * @return the matrix
     */
    public static Matrix4f placement(float[] box, SignForm form, Direction facing, SignSize size) {
        Anchor anchor = Anchor.of(form);
        float width = box[3] - box[0];
        float height = box[4] - box[1];
        float scale = Math.min(1.0F, Math.min(anchor.maxWidth() / width, anchor.maxHeight() / height));
        Matrix4f matrix = SignGeometry.frame(form, facing, size);
        matrix.translate(anchor.x(), anchor.top(), anchor.z());
        if (form == SignForm.WALL) {
            matrix.rotateY((float) Math.toRadians(90.0));
        }
        matrix.scale(scale);
        matrix.translate(-(box[0] + box[3]) / 2.0F, -box[4], -(box[2] + box[5]) / 2.0F);
        return matrix;
    }

    /**
     * The matrix that moves the end mark of a job sign on a wall (see {@link #END_MARK_SCALE}), in blocks. The end mark is a
     * small copy of the emblem at the outer end of the emblem under the arm, at the middle of its height. Its front
     * faces the facing of the sign. A view along the wall sees the emblem under the arm. A view from straight in front
     * of the wall sees the end mark.
     *
     * @param box    the box of the emblem model (see {@link #bounds})
     * @param facing the facing of the sign
     * @param size   the size of the sign
     * @return the matrix
     */
    public static Matrix4f endMark(float[] box, Direction facing, SignSize size) {
        Anchor anchor = Anchor.WALL;
        float width = box[3] - box[0];
        float height = box[4] - box[1];
        float depth = box[5] - box[2];
        float scale = Math.min(1.0F, Math.min(anchor.maxWidth() / width, anchor.maxHeight() / height));
        float mark = scale * END_MARK_SCALE;
        Matrix4f matrix = SignGeometry.frame(SignForm.WALL, facing, size);
        matrix.translate(anchor.x(), anchor.top() - height * (scale - mark) / 2.0F,
                anchor.z() - width * scale / 2.0F - depth * mark / 2.0F - END_MARK_GAP);
        matrix.scale(mark);
        matrix.translate(-(box[0] + box[3]) / 2.0F, -box[4], -(box[2] + box[5]) / 2.0F);
        return matrix;
    }

    /** The middle of the front face of the box of an emblem after the placement, in blocks. */
    public static Vector3f center(float[] box, SignForm form, Direction facing, SignSize size) {
        return placement(box, form, facing, size).transformPosition(new Vector3f((box[0] + box[3]) / 2.0F,
                (box[1] + box[4]) / 2.0F, box[2]));
    }

    /**
     * The matrix that moves the lantern model of a large sign (see {@link #LANTERN}) to its place, in blocks. The
     * lantern model hangs from the middle of the top of its block. The lantern keeps its size. It hangs between the
     * emblem and the wall (wall form), from a nail on the back of the post (post form), from the beam next to the
     * emblem (hanging form), or from a hook on the wall next to the board (board form).
     *
     * @param form   the form of the frame
     * @param facing the facing of the sign
     * @return the matrix
     */
    public static Matrix4f lantern(SignForm form, Direction facing) {
        float scale = SignSize.LARGE.scale();
        Vector3f hook = switch (form) {
            case WALL -> new Vector3f(8.0F, 16.0F - 4.0F * scale, 12.5F);
            case POST -> new Vector3f(-4.0F, 20.0F * scale, 8.0F);
            case HANGING -> new Vector3f(8.0F - 8.0F * scale - 4.0F, 16.0F, 8.0F);
            case BOARD -> new Vector3f(8.0F + 8.0F * scale + 3.0F, 16.0F * scale - 2.0F, 12.0F);
        };
        Matrix4f matrix = SignGeometry.frame(form, facing, SignSize.SMALL);
        matrix.translate(hook.div(16.0F).sub(0.5F, 1.0F, 0.5F));
        return matrix;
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
        private static final Anchor POST = pixels(10, 18, 8, 16, 16);
        private static final Anchor WALL = pixels(8, 12, 5, 20, 20);
        private static final Anchor HANGING = pixels(8, 13, 8, 16, 16);
        private static final Anchor BOARD = pixels(8, 14, 13, 12, 12);

        static Anchor of(SignForm form) {
            return switch (form) {
                case POST -> POST;
                case WALL -> WALL;
                case HANGING -> HANGING;
                case BOARD -> BOARD;
            };
        }

        private static Anchor pixels(float x, float top, float z, float maxWidth, float maxHeight) {
            return new Anchor(x / 16.0F, top / 16.0F, z / 16.0F, maxWidth / 16.0F, maxHeight / 16.0F);
        }
    }
}
