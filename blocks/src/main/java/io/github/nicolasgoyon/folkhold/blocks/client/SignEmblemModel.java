package io.github.nicolasgoyon.folkhold.blocks.client;

import com.mojang.math.Transformation;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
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
 * The model of a sign: the frame model of the block state, with the quads of the emblem on the plaque. The quads go into
 * the chunk mesh: the sign costs nothing at each frame.
 *
 * <p>The emblem of a building sign is the emblem of its kind. The emblem of a job sign comes from the model data of
 * its block entity ({@link JobSignBlockEntity#EMBLEM}). A job sign with no emblem model shows the
 * {@link SignEmblems#GENERIC} emblem. {@link JobSignRenderer} shows the icon item on it.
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
    private final Map<Key, Optional<BlockStateModelPart>> placed = new ConcurrentHashMap<>();

    /**
     * @param frame       the frame model of the block state
     * @param fixedEmblem the emblem of a building sign, or null for a job sign
     * @param emblems     gives the model of an emblem id
     */
    public SignEmblemModel(BlockStateModel frame, @Nullable Identifier fixedEmblem,
            Function<Identifier, Optional<QuadCollection>> emblems) {
        super(frame);
        this.fixedEmblem = fixedEmblem;
        this.emblems = emblems;
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
            List<BlockStateModelPart> parts) {
        super.collectParts(level, pos, state, random, parts);
        if (!state.hasProperty(BuildingSignBlock.FORM)) {
            return;
        }
        Material.Baked particle = delegate.particleMaterial(level, pos, state);
        Identifier emblem = fixedEmblem != null ? fixedEmblem : level.getModelData(pos).get(JobSignBlockEntity.EMBLEM);
        placed.computeIfAbsent(new Key(emblem == null ? SignEmblems.GENERIC : emblem,
                state.getValue(BuildingSignBlock.FORM), state.getValue(BuildingSignBlock.FACING)),
                key -> place(key, particle))
                .ifPresent(parts::add);
    }

    /** The model of an emblem id: the emblem, else the generic emblem, else none. */
    Optional<QuadCollection> emblem(Identifier id) {
        return emblems.apply(id).or(() -> emblems.apply(SignEmblems.GENERIC));
    }

    /** The emblem of a sign, with no cull face: the emblem is on the plaque, not on a side of the block. */
    private Optional<BlockStateModelPart> place(Key key, Material.Baked particle) {
        return emblem(key.emblem()).map(model -> {
            QuadCollection.Builder builder = new QuadCollection.Builder();
            transform(model.getAll(), SignEmblems.placement(SignEmblems.bounds(model), key.form(), key.facing()))
                    .forEach(builder::addUnculledFace);
            return new SimpleModelWrapper(builder.build(), true, particle);
        });
    }

    /** The quads moved by a matrix in blocks, with their faces turned and with the light {@link #EMBLEM_LIGHT}. */
    private static List<BakedQuad> transform(List<BakedQuad> quads, Matrix4f matrix) {
        Transformation transformation = new Transformation(matrix);
        List<BakedQuad> result = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            BakedQuad moved = QuadTransforms.applyTransformation(quad, transformation);
            BakedQuad.MaterialInfo info = moved.materialInfo();
            BakedQuad.MaterialInfo material = new BakedQuad.MaterialInfo(info.sprite(), info.layer(),
                    info.itemRenderType(), info.tintIndex(), info.shade(), EMBLEM_LIGHT, info.ambientOcclusion());
            result.add(new BakedQuad(moved.position0(), moved.position1(), moved.position2(), moved.position3(),
                    moved.packedUV0(), moved.packedUV1(), moved.packedUV2(), moved.packedUV3(),
                    Direction.rotate(matrix, moved.direction()), material, moved.bakedNormals(),
                    moved.bakedColors()));
        }
        return result;
    }

    private record Key(Identifier emblem, SignForm form, Direction facing) {
    }
}
