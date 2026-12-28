package io.github.nicolasgoyon.folkhold.blocks.client;

import io.github.nicolasgoyon.folkhold.blocks.FolkholdBlocks;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignGeometry;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * The emblems of the signs on the client. Each file {@code assets/<namespace>/models/emblem/<path>.json} is the model
 * of the emblem {@code <namespace>:<path>}. A resource pack adds an emblem with no code.
 *
 * <p>The game moves the emblem model to the plaque of the sign ({@link #placement}). The emblem model is flat on the X-Y
 * plane, and its front is the north face. The middle of its box goes to the middle of the plaque. An emblem that is
 * larger than {@link #MAX_SIZE} gets smaller.
 */
public final class SignEmblems {
    /** The emblem of a job sign with no emblem model: a blank shield with the icon item on it. */
    public static final Identifier GENERIC = Identifier.fromNamespaceAndPath(FolkholdBlocks.MOD_ID, "generic");
    private static final String FOLDER = "emblem";
    /** The key of the standalone model of each emblem id. The model loading fills this map. */
    private static final Map<Identifier, StandaloneModelKey<QuadCollection>> EMBLEMS = new ConcurrentHashMap<>();
    /** The largest width and height of an emblem on a plaque, in blocks. */
    private static final float MAX_SIZE = 11.0F / 16.0F;

    private SignEmblems() {
    }

    private static StandaloneModelKey<QuadCollection> key(Identifier model) {
        return new StandaloneModelKey<>(model::toString);
    }

    /** The model of an emblem id: the standalone model {@code <namespace>:emblem/<path>}, if the model exists. */
    public static Optional<QuadCollection> emblem(Identifier emblem) {
        StandaloneModelKey<QuadCollection> key = EMBLEMS.get(emblem);
        return key == null ? Optional.empty()
                : Optional.ofNullable(Minecraft.getInstance().getModelManager().getStandaloneModel(key));
    }

    /** Loads each model of the folder {@code models/emblem}. */
    static void registerModels(ModelEvent.RegisterStandalone event) {
        EMBLEMS.clear();
        String prefix = "models/" + FOLDER + "/";
        Minecraft.getInstance().getResourceManager()
                .listResources("models/" + FOLDER, path -> path.getPath().endsWith(".json")).keySet()
                .forEach(file -> {
                    String path = file.getPath();
                    String name = path.substring(prefix.length(), path.length() - ".json".length());
                    Identifier emblem = Identifier.fromNamespaceAndPath(file.getNamespace(), name);
                    Identifier model = emblem.withPrefix(FOLDER + "/");
                    StandaloneModelKey<QuadCollection> key = key(model);
                    EMBLEMS.put(emblem, key);
                    event.register(key, SimpleUnbakedStandaloneModel.quadCollection(model));
                });
    }

    /**
     * Puts a {@link SignEmblemModel} in place of the model of each state of the signs with a frame: the job sign and
     * the building signs of the kinds with an emblem model.
     */
    static void wrapSignModels(ModelEvent.ModifyBakingResult event) {
        ModelBakery.BakingResult result = event.getBakingResult();
        Map<BlockState, BlockStateModel> models = result.blockStateModels();
        Function<Identifier, Optional<QuadCollection>> emblems = id -> Optional.ofNullable(EMBLEMS.get(id))
                .map(key -> result.standaloneModels().get(key));
        wrap(models, ModBlocks.JOB_SIGN.get(), null, emblems);
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            Identifier emblem = Identifier.fromNamespaceAndPath(FolkholdBlocks.MOD_ID, kind.serializedName());
            if (emblems.apply(emblem).isPresent()) {
                wrap(models, ModBlocks.buildingSign(kind), emblem, emblems);
            }
        }
    }

    private static void wrap(Map<BlockState, BlockStateModel> models, Block block, @Nullable Identifier emblem,
            Function<Identifier, Optional<QuadCollection>> emblems) {
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            BlockStateModel frame = models.get(state);
            if (frame != null) {
                models.put(state, new SignEmblemModel(frame, emblem, emblems));
            }
        }
    }

    /**
     * The box of the quads of an emblem model, in blocks: {min x, min y, min z, max x, max y, max z}.
     *
     * @param model the emblem model
     * @return the box, or a box of one block when the model has no quad
     */
    static float[] bounds(QuadCollection model) {
        float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE,
            -Float.MAX_VALUE};
        for (BakedQuad quad : model.getAll()) {
            for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
                Vector3fc position = quad.position(i);
                for (int axis = 0; axis < 3; axis++) {
                    float value = position.get(axis);
                    box[axis] = Math.min(box[axis], value);
                    box[axis + 3] = Math.max(box[axis + 3], value);
                }
            }
        }
        return box[0] > box[3] ? new float[] {0, 0, 0, 1, 1, 1} : box;
    }

    /**
     * The matrix that moves an emblem model to the plaque of a sign, in blocks.
     *
     * @param box    the box of the emblem model (see {@link #bounds})
     * @param form   the form of the sign
     * @param facing the facing of the sign
     * @return the matrix
     */
    public static Matrix4f placement(float[] box, SignForm form, Direction facing) {
        float scale = Math.min(1.0F, MAX_SIZE / Math.max(box[3] - box[0], box[4] - box[1]));
        Matrix4f matrix = SignGeometry.frame(facing);
        matrix.translate(plaque(form));
        if (form == SignForm.WALL) {
            matrix.rotateY((float) Math.toRadians(90.0));
        }
        matrix.scale(scale);
        matrix.translate(-(box[0] + box[3]) / 2.0F, -(box[1] + box[4]) / 2.0F, -(box[2] + box[5]) / 2.0F);
        return matrix;
    }

    /**
     * The middle of the plaque of a sign that faces north, in blocks. The frame models of
     * {@code tools/pixvox/sign_frames.py} have their plaques at these points: keep the two in agreement.
     */
    private static Vector3f plaque(SignForm form) {
        return switch (form) {
            case POST -> new Vector3f(8.0F, 13.0F, 8.0F).div(16.0F);
            case WALL, HANGING -> new Vector3f(8.0F, 7.0F, 8.0F).div(16.0F);
            case BOARD -> new Vector3f(8.0F, 7.0F, 14.5F).div(16.0F);
        };
    }
}
