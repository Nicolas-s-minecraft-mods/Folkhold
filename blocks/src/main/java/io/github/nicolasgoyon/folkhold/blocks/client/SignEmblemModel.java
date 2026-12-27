package io.github.nicolasgoyon.folkhold.blocks.client;

import com.mojang.math.Transformation;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignGeometry;
import io.github.nicolasgoyon.folkhold.blocks.block.SignSize;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.QuadTransforms;
import org.joml.Matrix4f;

/**
 * The model of a sign with a frame: the frame model of the block state, with the quads of the emblem under the arm.
 * The quads go into the chunk mesh: the sign costs nothing at each frame.
 *
 * <p>The emblem of a building sign is the emblem of its kind. The emblem of a job sign comes from the model data of
 * its block entity ({@link JobSignBlockEntity#EMBLEM}). A job sign with no emblem model shows the
 * {@link SignEmblems#GENERIC} emblem. {@link JobSignRenderer} shows the icon item on it.
 *
 * <p>A job sign on a wall that is not large also has the end mark: a small copy of the emblem at the outer end of the
 * emblem, with its front toward the facing (see {@link SignEmblems#endMark}). A view from straight in front of the
 * workshop sees it. The building signs have no end mark.
 *
 * <p>The size of the sign ({@link BuildingSignBlock#SIZE}) scales the frame and the emblem (see
 * {@link SignGeometry#frame}). The faces of a sign larger than {@link SignSize#SMALL} have no cull face: the sign goes
 * out of its block. A large sign also has a lantern ({@link SignEmblems#LANTERN}).
 *
 * <p>The emblem quads have the light emission {@value #EMBLEM_LIGHT}: at night, the emblem stays as bright as an emblem
 * near a torch. The game uses the higher value of this light and of the light of the world.
 */
public class SignEmblemModel extends DelegateBlockStateModel {
    /** The light emission of the emblem quads. */
    static final int EMBLEM_LIGHT = 11;
    @Nullable
    private final Identifier fixedEmblem;
    private final Function<Identifier, Optional<QuadCollection>> emblems;
    private final Optional<QuadCollection> lantern;
    private final Map<Key, Optional<BlockStateModelPart>> placed = new ConcurrentHashMap<>();
    private final Map<BlockState, BlockStateModelPart> scaledFrames = new ConcurrentHashMap<>();

    /**
     * @param frame       the frame model of the block state
     * @param fixedEmblem the emblem of a building sign, or null for a job sign
     * @param emblems     gives the model of an emblem id
     * @param lantern     the lantern model of the large signs
     */
    public SignEmblemModel(BlockStateModel frame, @Nullable Identifier fixedEmblem,
            Function<Identifier, Optional<QuadCollection>> emblems, Optional<QuadCollection> lantern) {
        super(frame);
        this.fixedEmblem = fixedEmblem;
        this.emblems = emblems;
        this.lantern = lantern;
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
            List<BlockStateModelPart> parts) {
        if (!state.hasProperty(BuildingSignBlock.FORM)) {
            super.collectParts(level, pos, state, random, parts);
            return;
        }
        SignSize size = state.getValue(BuildingSignBlock.SIZE);
        Material.Baked particle = delegate.particleMaterial(level, pos, state);
        if (size == SignSize.SMALL) {
            super.collectParts(level, pos, state, random, parts);
        } else {
            parts.add(scaledFrames.computeIfAbsent(state, key -> scaleFrame(level, pos, key, particle)));
        }
        Identifier emblem = fixedEmblem != null ? fixedEmblem : level.getModelData(pos).get(JobSignBlockEntity.EMBLEM);
        placed.computeIfAbsent(new Key(emblem == null ? SignEmblems.GENERIC : emblem,
                state.getValue(BuildingSignBlock.FORM), state.getValue(BuildingSignBlock.FACING), size),
                key -> place(key, particle))
                .ifPresent(parts::add);
    }

    /** The model of an emblem id: the emblem, else the generic emblem, else none. */
    Optional<QuadCollection> emblem(Identifier id) {
        return emblems.apply(id).or(() -> emblems.apply(SignEmblems.GENERIC));
    }

    /**
     * The frame of a sign larger than {@link SignSize#SMALL}: the quads of the frame model of one block, scaled around
     * the pivot of the form. The frame model already has the turn of the facing.
     */
    private BlockStateModelPart scaleFrame(BlockAndTintGetter level, BlockPos pos, BlockState state,
            Material.Baked particle) {
        SignForm form = state.getValue(BuildingSignBlock.FORM);
        Direction facing = state.getValue(BuildingSignBlock.FACING);
        Matrix4f matrix = SignGeometry.frame(form, facing, state.getValue(BuildingSignBlock.SIZE))
                .mul(SignGeometry.frame(form, facing, SignSize.SMALL).invert());
        List<BlockStateModelPart> frameParts = new ArrayList<>();
        delegate.collectParts(level, pos, state, RandomSource.create(0), frameParts);
        List<BakedQuad> quads = new ArrayList<>();
        for (BlockStateModelPart part : frameParts) {
            quads.addAll(part.getQuads(null));
            for (Direction side : Direction.values()) {
                quads.addAll(part.getQuads(side));
            }
        }
        return part(transform(quads, matrix, -1), particle);
    }

    private Optional<BlockStateModelPart> place(Key key, Material.Baked particle) {
        List<BakedQuad> result = new ArrayList<>();
        emblem(key.emblem()).ifPresent(model -> {
            float[] bounds = SignEmblems.bounds(model);
            Matrix4f matrix = SignEmblems.placement(bounds, key.form(), key.facing(), key.size());
            result.addAll(transform(model.getAll(), matrix, EMBLEM_LIGHT));
            if (fixedEmblem == null && key.form() == SignForm.WALL && key.size() != SignSize.LARGE) {
                result.addAll(transform(model.getAll(), SignEmblems.endMark(bounds, key.facing(), key.size()),
                        EMBLEM_LIGHT));
            }
        });
        if (key.size() == SignSize.LARGE) {
            lantern.ifPresent(model -> result.addAll(transform(model.getAll(),
                    SignEmblems.lantern(key.form(), key.facing()), -1)));
        }
        return result.isEmpty() ? Optional.empty() : Optional.of(part(result, particle));
    }

    /** A model part with the quads, with no cull face: a sign can go out of its block. */
    private static BlockStateModelPart part(List<BakedQuad> quads, Material.Baked particle) {
        QuadCollection.Builder builder = new QuadCollection.Builder();
        quads.forEach(builder::addUnculledFace);
        return new SimpleModelWrapper(builder.build(), true, particle);
    }

    /**
     * The quads moved by a matrix in blocks, with their faces turned.
     *
     * @param light the light emission of the quads, or -1 to keep the light emission of each quad
     */
    private static List<BakedQuad> transform(List<BakedQuad> quads, Matrix4f matrix, int light) {
        Transformation transformation = new Transformation(matrix);
        List<BakedQuad> result = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            BakedQuad moved = QuadTransforms.applyTransformation(quad, transformation);
            BakedQuad.MaterialInfo material = moved.materialInfo();
            if (light >= 0) {
                material = new BakedQuad.MaterialInfo(material.sprite(), material.layer(), material.itemRenderType(),
                        material.tintIndex(), material.shade(), light, material.ambientOcclusion());
            }
            result.add(new BakedQuad(moved.position0(), moved.position1(), moved.position2(), moved.position3(),
                    moved.packedUV0(), moved.packedUV1(), moved.packedUV2(), moved.packedUV3(),
                    Direction.rotate(matrix, moved.direction()), material, moved.bakedNormals(),
                    moved.bakedColors()));
        }
        return result;
    }

    private record Key(Identifier emblem, SignForm form, Direction facing, SignSize size) {
    }
}
